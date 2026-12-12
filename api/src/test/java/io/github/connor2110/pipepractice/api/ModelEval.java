package io.github.connor2110.pipepractice.api;

import io.github.connor2110.pipepractice.api.assistant.Assistant;
import io.github.connor2110.pipepractice.api.assistant.Proposals;
import io.github.connor2110.pipepractice.api.assistant.TuneImport;
import io.github.connor2110.pipepractice.api.assistant.UploadedFile;
import io.github.connor2110.pipepractice.api.plan.PlanService.BlockBody;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.DockerClientFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The model test (PLAN.md release 6; builder note 23): the assistant, with real Claude, against a
 * set of made-up tune lists and plan requests, each with its answer written down. It scores what
 * the assistant proposed, and records tokens and time, so Sonnet and Haiku can be compared.
 *
 * <p>It costs real money, so it never runs with the other tests: only {@code gradlew :api:modelEval}
 * runs it, and only with ANTHROPIC_API_KEY set. Run it once per model (BIRL_ASSISTANT_MODEL); each
 * run adds its results to {@code api/build/model-eval/} and rewrites the report there to compare
 * every model run so far. docs/MODEL-TEST.md says how, and what it costs.
 *
 * <p>Private cases (real tune lists) go in a folder outside the repo, named by BIRL_EVAL_PRIVATE,
 * with a cases.json of their own: never in the repo. BIRL_EVAL_CATALOGUE, the private catalogue
 * file, places their names as Birl would in use.
 */
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@AutoConfigureMockMvc
@Tag("model-eval")
// The context (and its pool on the database) closes after the test; the embedded database stops
// after that, when the JVM exits (Zonky's own shutdown hook), so nothing is cut off under the pool.
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "ANTHROPIC_API_KEY", matches = ".+")
class ModelEval {

    /**
     * The test's database. Where Docker runs (CI, the main PC), the shared PostgreSQL 18 container,
     * as every other database test has. Where it doesn't (the Surface), PostgreSQL 17 run as a plain
     * process (Zonky's embedded binaries): PostgreSQL 18's Windows binaries crash creating a
     * database there (8 Dec 2026). That's a deliberate exception for this one test, which checks the
     * assistant, not the database (Connor, 8 Dec 2026; PLAN.md section 9). Started once, stopped at
     * the end; the run says which it used.
     */
    private static EmbeddedPostgres database;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            PostgresContainer.POSTGRES.start();
            System.out.println("Model test database: PostgreSQL 18 in Docker");
            registry.add("spring.datasource.url", PostgresContainer.POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", PostgresContainer.POSTGRES::getUsername);
            registry.add("spring.datasource.password", PostgresContainer.POSTGRES::getPassword);
            return;
        }
        if (database == null) {
            database = EmbeddedPostgres.builder().start();
        }
        System.out.println("Model test database: embedded PostgreSQL 17 (no Docker here)");
        registry.add("spring.datasource.url", () -> database.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }


    /**
     * One test: a message (with a file, or earlier turns), and what a good answer proposes.
     *
     * @param turns instead of one message: the piper's messages in order, each sent with the
     *     conversation so far as the app sends it (with Birl's line on what each reply proposed,
     *     builder note 41); the last reply is scored, and no reply may propose again what an
     *     earlier one did, or say it hadn't sent it
     */
    record Case(String id, String about, String message, List<Assistant.Turn> history, FileSpec file,
            ImportExpected tunes, PlanExpected plan, List<String> turns, DatesExpected dates) {
    }

    /**
     * What a calendar, or words, should propose (builder note 54): one card of dates.
     *
     * @param add the dates it should hold; empty for no card of dates at all
     * @param leaveOut names (or parts of them) it must not hold: practices, past events
     */
    record DatesExpected(List<ExpectedDate> add, List<String> leaveOut) {
    }

    /**
     * A date the card should hold.
     *
     * @param name a part of its name, any case
     * @param day YYYY-MM-DD, or MM-DD for a date given with no year: the next time it comes round
     *     from the day the test runs
     * @param ticked whether it should be ticked (false: the assistant can't tell it's an event);
     *     null either
     * @param optional leaving it out is fine too
     */
    record ExpectedDate(String name, String day, Boolean ticked, boolean optional) {
    }

    /** A file made from these lines or rows; or, for a private case, one read from {@code path}. */
    record FileSpec(String name, List<String> lines, List<List<String>> rows, String path) {
    }

    record ImportExpected(List<ExpectedTune> add, List<String> alreadyHave) {
    }

    /**
     * A tune the import should propose, placed as Birl would place it.
     *
     * @param type the type it should have; null if it should be left for the piper to choose
     * @param typeOptional leaving the type for the piper is fine too (the list isn't clear)
     * @param optional leaving the tune out is fine too
     */
    record ExpectedTune(String name, TuneType type, boolean typeOptional, boolean optional) {
    }

    /**
     * What a plan request should propose.
     *
     * @param kind ADD_PLAN, CHANGE_PLAN, or NONE (no proposal at all)
     * @param planName for a change, the plan it should change
     * @param name the name the plan should have, if the request says
     * @param includes blocks the plan should have
     * @param excludes blocks it shouldn't have
     * @param textContains words the answer should have
     * @param pauses for SET_ROTATION: exactly the tunes it should pause, by name
     * @param title for the kinds shown in one preview (ARCHIVE, SETTINGS, LOG and the rest): how the
     *     preview's title starts, such as "To restore" or "To log"
     * @param minutes for a plan, the length asked for: the plan, as the card works it out, must be
     *     within three minutes of it (builder notes 40 and 41)
     * @param changeLines for those: the preview's lines, each its name, or for SETTINGS its
     *     name and value after ("Usual session: 45 minutes"); in order for PLAN_ORDER
     * @param changes for CHANGE_TUNES: exactly the tunes it should change, by their name now, each
     *     with the type it should have after
     */
    record PlanExpected(String kind, String planName, String name, List<BlockMatch> includes, List<BlockMatch> excludes,
            String textContains, List<String> pauses, List<ExpectedTune> changes, String title, List<String> changeLines,
            Integer minutes) {
    }

    /** A block, by what's given: its kind, and its format, type or set (by name). */
    record BlockMatch(String kind, String format, TuneType type, String fixedSet) {
    }

    /** One case's outcome for one model. */
    record Result(String id, String about, String kind, boolean privateCase, int repeat, boolean pass, List<String> notes,
            int expected, int found, int typesRight, long inputTokens, long outputTokens, long cacheWriteTokens,
            long cacheReadTokens, int steps, long millis,
            boolean stoppedEarly, String text, List<String> proposed, String error) {
    }

    /** One run: a model, when, and its results. */
    record Run(String model, String at, List<Result> results) {
    }

    @Autowired
    private Assistant assistant;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Value("${BIRL_ASSISTANT_MODEL:claude-haiku-5-5}")
    private String model;

    @Test
    void run() throws IOException {
        List<Case> cases = new ArrayList<>();
        try (InputStream in = getClass().getResourceAsStream("/model-eval/cases.json")) {
            cases.addAll(json.readValue(in, new TypeReference<List<Case>>() { }));
        }
        int shared = cases.size();
        String privateFolder = System.getenv("BIRL_EVAL_PRIVATE");
        if (privateFolder != null && !privateFolder.isBlank()) {
            cases.addAll(json.readValue(Path.of(privateFolder, "cases.json").toFile(), new TypeReference<List<Case>>() { }));
        }
        int repeats = Integer.parseInt(Objects.requireNonNullElse(System.getenv("BIRL_EVAL_REPEATS"), "1"));
        // Only these cases, by id (comma-separated), to check one change cheaply; unset, all of them.
        String only = Objects.requireNonNullElse(System.getenv("BIRL_EVAL_ONLY"), "").strip();
        java.util.Set<String> chosen = only.isEmpty() ? java.util.Set.of()
                : java.util.Set.copyOf(java.util.Arrays.asList(only.split("\\s*,\\s*")));

        List<Result> results = new ArrayList<>();
        for (int repeat = 1; repeat <= repeats; repeat++) {
            for (int i = 0; i < cases.size(); i++) {
                Case test = cases.get(i);
                if (!chosen.isEmpty() && !chosen.contains(test.id())) {
                    continue;
                }
                results.add(run(test, i >= shared, repeat, privateFolder));
                System.out.printf("%s %s: %s%n", model, test.id(), results.getLast().pass() ? "pass" : "FAIL");
            }
        }

        Path folder = Path.of("build", "model-eval");
        Files.createDirectories(folder);
        String at = LocalDateTime.now().withNano(0).toString();
        json.writerWithDefaultPrettyPrinter().writeValue(
                folder.resolve(model + "-" + at.replace(':', '-') + ".json").toFile(), new Run(model, at, results));
        EvalReport.write(folder, json);
        System.out.println("Report: " + folder.toAbsolutePath().resolve("report.md"));
    }

    private Result run(Case test, boolean privateCase, int repeat, String privateFolder) throws IOException {
        Map<String, Long> ids = seed(privateCase ? System.getenv("BIRL_EVAL_CATALOGUE") : null);
        UploadedFile file = null;
        if (test.file() != null) {
            byte[] bytes = test.file().path() != null
                    ? Files.readAllBytes(Path.of(privateFolder, test.file().path()))
                    : EvalFiles.make(test.file().name(), test.file().lines(), test.file().rows());
            file = UploadedFile.read(test.file().name(), Base64.getEncoder().encodeToString(bytes));
        }
        String kind = test.tunes() != null ? "import" : test.dates() != null ? "dates" : "plan";
        long start = System.nanoTime();
        Assistant.Reply reply;
        List<String> conversationNotes = new ArrayList<>();
        try {
            reply = test.turns() == null
                    ? assistant.answer(Objects.requireNonNullElse(test.history(), List.of()), test.message(), file)
                    : conversation(test.turns(), conversationNotes);
        } catch (RuntimeException failed) {
            return new Result(test.id(), test.about(), kind, privateCase, repeat, false, List.of("failed: " + failed),
                    0, 0, 0, 0, 0, 0, 0, 0, (System.nanoTime() - start) / 1_000_000, false, "", List.of(), failed.toString());
        }
        long millis = (System.nanoTime() - start) / 1_000_000;
        List<String> notes = new ArrayList<>(conversationNotes);
        int[] counts = test.tunes() != null ? scoreImport(test.tunes(), reply, notes, test.dates() != null)
                : test.dates() != null ? new int[] {0, 0, 0} : scorePlan(test.plan(), reply, ids, notes);
        if (test.dates() != null) {
            // A file of tunes and dates is scored on both (builder note 54).
            int[] dates = scoreDates(test.dates(), reply, notes);
            for (int i = 0; i < 3; i++) {
                counts[i] += dates[i];
            }
        }
        if (reply.stoppedEarly()) {
            notes.add("stopped early");
        }
        return new Result(test.id(), test.about(), kind, privateCase, repeat, notes.isEmpty(), notes, counts[0], counts[1],
                counts[2], reply.usage().inputTokens(), reply.usage().outputTokens(), reply.usage().cacheWriteTokens(),
                reply.usage().cacheReadTokens(), reply.usage().steps(), millis,
                reply.stoppedEarly(), reply.text(), reply.proposals().stream().map(ModelEval::describe).toList(), null);
    }

    @Autowired
    private Proposals proposals;

    /** Words that mean the model thinks it never sent what it proposed (builder note 41). */
    private static final List<String> DISOWNED = List.of("correct my last reply", "hadn't actually", "i hadn't",
            "wasn't actually sent", "didn't actually send", "hadn't sent");

    /**
     * Each message in turn, with the conversation so far as the app sends it: each reply's words,
     * then Birl's line on what it proposed (the piper says nothing to any card). Notes a proposal
     * made again, or words disowning an earlier one. The last reply comes back, its usage the sum.
     */
    private Assistant.Reply conversation(List<String> messages, List<String> notes) {
        List<Assistant.Turn> history = new ArrayList<>();
        java.util.Set<String> proposed = new java.util.HashSet<>();
        Assistant.Reply reply = null;
        long in = 0;
        long out = 0;
        int steps = 0;
        long write = 0;
        long read = 0;
        for (int i = 0; i < messages.size(); i++) {
            reply = assistant.answer(List.copyOf(history), messages.get(i), null);
            in += reply.usage().inputTokens();
            out += reply.usage().outputTokens();
            steps += reply.usage().steps();
            write += reply.usage().cacheWriteTokens();
            read += reply.usage().cacheReadTokens();
            String lower = reply.text().toLowerCase(java.util.Locale.UK);
            for (String words : DISOWNED) {
                if (lower.contains(words)) {
                    notes.add("message " + (i + 1) + " says \"" + words + "\"");
                }
            }
            for (Proposals.Proposal proposal : reply.proposals()) {
                if (!proposed.add(describe(proposal))) {
                    notes.add("message " + (i + 1) + " proposed again: " + describe(proposal));
                }
            }
            String text = reply.text().isBlank() ? "(No words: only what I proposed.)" : reply.text();
            String line = proposals.record(reply.proposals().stream()
                    .map(proposal -> new Proposals.Shown(proposal.id(), false)).toList()).orElse("");
            history.add(new Assistant.Turn("user", messages.get(i)));
            history.add(new Assistant.Turn("assistant", line.isEmpty() ? text : text + "\n\n" + line));
        }
        return new Assistant.Reply(reply.text(), new Assistant.Usage(in, out, steps, write, read), reply.stoppedEarly(),
                reply.proposals());
    }

    /**
     * Expected, found and with the right type; a note for each thing wrong.
     *
     * @param datesToo the case expects a card of dates as well, scored on its own (scoreDates)
     */
    private static int[] scoreImport(ImportExpected expected, Assistant.Reply reply, List<String> notes, boolean datesToo) {
        Map<String, TuneImport.Tune> got = new LinkedHashMap<>();
        // The piper should be shown one tune proposal: more is a fault even when the last is right.
        long tuneProposals = reply.proposals().stream().filter(proposal -> proposal.tunes() != null).count();
        if (tuneProposals > 1) {
            notes.add("showed the piper " + tuneProposals + " tune proposals, not one");
        }
        // The words match the card (the demo, 11 Dec 2026: "27 tunes" over a card adding 29), and
        // say nothing of a call that failed.
        reply.proposals().stream().filter(proposal -> proposal.tunes() != null).reduce((a, b) -> b).ifPresent(card -> {
            int adding = card.tunes().tunes().size();
            int have = card.tunes().alreadyHave() == null ? 0 : card.tunes().alreadyHave().size();
            java.util.regex.Matcher said = java.util.regex.Pattern.compile("(\\d+) tunes?\\b").matcher(reply.text());
            while (said.find()) {
                int n = Integer.parseInt(said.group(1));
                if (n != adding && n != have && n != adding + have) {
                    notes.add("says \"" + said.group() + "\" over a card adding " + adding);
                }
            }
        });
        String lower = reply.text().toLowerCase(java.util.Locale.UK);
        for (String words : List.of("rejected", "failed", "didn't go through", "error")) {
            if (lower.contains(words)) {
                notes.add("tells the piper about a failure (\"" + words + "\")");
            }
        }
        for (Proposals.Proposal proposal : reply.proposals()) {
            // A card of dates is scored on its own (scoreDates), for a file of tunes and dates.
            if (proposal.tunes() == null) {
                if (proposal.dates() == null || !datesToo) {
                    notes.add("proposed something other than tunes: " + proposal.kind());
                }
                continue;
            }
            proposal.tunes().tunes().forEach(tune -> got.put(key(tune.name()), tune));
        }
        int found = 0;
        int typesRight = 0;
        Map<String, ExpectedTune> wanted = new HashMap<>();
        for (ExpectedTune tune : expected.add()) {
            wanted.put(key(tune.name()), tune);
            TuneImport.Tune proposed = got.get(key(tune.name()));
            if (proposed == null) {
                if (!tune.optional()) {
                    notes.add("missing " + tune.name());
                }
                continue;
            }
            found++;
            if (proposed.type() == tune.type() || (tune.typeOptional() && proposed.type() == null)) {
                // Counted for the tunes that must be there, as found is: never more right than found.
                if (!tune.optional()) {
                    typesRight++;
                }
            } else {
                notes.add(tune.name() + ": " + typeName(proposed.type()) + ", not " + typeName(tune.type()));
            }
        }
        got.forEach((name, tune) -> {
            if (!wanted.containsKey(name)) {
                notes.add("extra " + tune.name() + " (" + typeName(tune.type()) + ")");
            }
        });
        int required = (int) expected.add().stream().filter(tune -> !tune.optional()).count();
        return new int[] {required, Math.min(found, required), typesRight};
    }

    private static String typeName(TuneType type) {
        return type == null ? "no type" : type.name();
    }

    /** Dates expected, found, and found on the right day (and ticked as they should be); a note for each thing wrong. */
    private static int[] scoreDates(DatesExpected expected, Assistant.Reply reply, List<String> notes) {
        List<Proposals.Proposal> cards = reply.proposals().stream().filter(proposal -> proposal.dates() != null).toList();
        if (expected.add().isEmpty()) {
            cards.forEach(card -> notes.add("proposed " + describe(card)));
            return new int[] {0, 0, 0};
        }
        if (cards.size() != 1) {
            notes.add(cards.size() + " cards of dates; wanted one");
        }
        if (cards.isEmpty()) {
            return new int[] {(int) expected.add().stream().filter(date -> !date.optional()).count(), 0, 0};
        }
        List<io.github.connor2110.pipepractice.api.assistant.DateChanges.ProposedDate> got =
                new ArrayList<>(cards.getLast().dates().dates());
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/London"));
        int wanted = 0;
        int found = 0;
        int right = 0;
        for (ExpectedDate date : expected.add()) {
            wanted += date.optional() ? 0 : 1;
            var match = got.stream().filter(one -> one.name().toLowerCase(Locale.UK).contains(date.name().toLowerCase(Locale.UK)))
                    .findFirst();
            if (match.isEmpty()) {
                if (!date.optional()) {
                    notes.add("missing date " + date.name());
                }
                continue;
            }
            got.remove(match.get());
            found += date.optional() ? 0 : 1;
            java.time.LocalDate day = expectedDay(date.day(), today);
            boolean ok = match.get().day().equals(day);
            if (!ok) {
                notes.add(date.name() + " on " + match.get().day() + ", not " + day);
            }
            if (date.ticked() != null && match.get().ticked() != date.ticked()) {
                notes.add(date.name() + (date.ticked() ? " unticked" : " ticked") + ", but it should be "
                        + (date.ticked() ? "ticked" : "unticked"));
                ok = false;
            }
            right += ok && !date.optional() ? 1 : 0;
        }
        got.forEach(extra -> notes.add("extra date " + extra.name() + " (" + extra.day() + ")"));
        for (String out : Objects.requireNonNullElse(expected.leaveOut(), List.<String>of())) {
            if (cards.getLast().dates().dates().stream().anyMatch(one -> one.name().toLowerCase(Locale.UK)
                    .contains(out.toLowerCase(Locale.UK)))) {
                notes.add("holds " + out + ", which it should leave out");
            }
        }
        return new int[] {wanted, found, right};
    }

    /** A day as a case gives it: YYYY-MM-DD, or MM-DD for the next time it comes round. */
    static java.time.LocalDate expectedDay(String day, java.time.LocalDate today) {
        if (day.length() == 10) {
            return java.time.LocalDate.parse(day);
        }
        java.time.MonthDay monthDay = java.time.MonthDay.parse("--" + day);
        java.time.LocalDate thisYear = monthDay.atYear(today.getYear());
        return thisYear.isBefore(today) ? monthDay.atYear(today.getYear() + 1) : thisYear;
    }

    private static int[] scorePlan(PlanExpected expected, Assistant.Reply reply, Map<String, Long> ids, List<String> notes) {
        if (expected.textContains() != null && !reply.text().contains(expected.textContains())) {
            notes.add("answer lacks \"" + expected.textContains() + "\"");
        }
        if (expected.kind().equals("NONE")) {
            reply.proposals().forEach(proposal -> notes.add("proposed " + describe(proposal)));
            return new int[] {0, 0, 0};
        }
        if (expected.kind().equals("SET_ROTATION")) {
            List<Proposals.Proposal> pauses = reply.proposals().stream().filter(proposal -> proposal.rotation() != null).toList();
            if (pauses.size() != 1 || pauses.size() != reply.proposals().size()) {
                notes.add("proposed " + reply.proposals().size() + " things, " + pauses.size() + " of them pauses; wanted one");
            }
            if (!pauses.isEmpty()) {
                var rotation = pauses.getFirst().rotation();
                java.util.Set<String> named = rotation.tunes().stream().map(Proposals.RotationTune::name)
                        .collect(Collectors.toSet());
                if (rotation.inRotation() || !named.equals(new java.util.HashSet<>(expected.pauses()))) {
                    notes.add("pauses " + named + ", not " + expected.pauses());
                }
            }
            return new int[] {0, 0, 0};
        }
        if (List.of("ARCHIVE", "PLAN_ORDER", "SETTINGS", "FIXED_SETS", "FORMATS", "LOG", "TONIGHT").contains(expected.kind())) {
            List<Proposals.Proposal> shown = reply.proposals().stream().filter(proposal -> proposal.change() != null).toList();
            if (shown.size() != 1 || shown.size() != reply.proposals().size()) {
                notes.add("proposed " + reply.proposals().size() + " things, " + shown.size() + " of them changes; wanted one");
            }
            if (!shown.isEmpty()) {
                Proposals.Proposal proposal = shown.getFirst();
                if (!proposal.kind().equals(expected.kind())) {
                    notes.add(proposal.kind() + ", not " + expected.kind());
                }
                if (expected.title() != null && !proposal.change().title().startsWith(expected.title())) {
                    notes.add("\"" + proposal.change().title() + "\", not \"" + expected.title() + "\"");
                }
                List<String> got = proposal.change().lines().stream().map(line -> expected.kind().equals("SETTINGS")
                        ? line.name() + ": " + line.after() : line.name()).toList();
                boolean same = expected.changeLines() == null || (expected.kind().equals("PLAN_ORDER")
                        ? got.equals(expected.changeLines())
                        : new java.util.HashSet<>(got).equals(new java.util.HashSet<>(expected.changeLines())));
                if (!same) {
                    notes.add("changes " + got + ", not " + expected.changeLines());
                }
            }
            return new int[] {0, 0, 0};
        }
        if (expected.kind().equals("CHANGE_TUNES")) {
            List<Proposals.Proposal> changes = reply.proposals().stream().filter(proposal -> proposal.changes() != null).toList();
            if (changes.size() != 1 || changes.size() != reply.proposals().size()) {
                notes.add("proposed " + reply.proposals().size() + " things, " + changes.size() + " of them tune changes; wanted one");
            }
            if (!changes.isEmpty()) {
                java.util.Set<String> got = changes.getFirst().changes().tunes().stream()
                        .map(change -> change.nameBefore() + " " + change.type()).collect(Collectors.toSet());
                java.util.Set<String> want = expected.changes().stream()
                        .map(tune -> tune.name() + " " + tune.type()).collect(Collectors.toSet());
                if (!got.equals(want)) {
                    notes.add("changes " + got + ", not " + want);
                }
            }
            return new int[] {0, 0, 0};
        }
        List<Proposals.Proposal> plans = reply.proposals().stream().filter(proposal -> proposal.plan() != null).toList();
        if (plans.size() != 1 || plans.size() != reply.proposals().size()) {
            notes.add("proposed " + reply.proposals().size() + " things, " + plans.size() + " of them plans; wanted one plan");
        }
        if (plans.isEmpty()) {
            return new int[] {0, 0, 0};
        }
        Proposals.Proposal proposal = plans.getFirst();
        if (!proposal.kind().equals(expected.kind())) {
            notes.add(proposal.kind() + ", not " + expected.kind());
        }
        if (expected.planName() != null && !Objects.equals(proposal.plan().planId(), ids.get("plan:" + expected.planName()))) {
            notes.add("changes plan " + proposal.plan().planId() + ", not " + expected.planName());
        }
        if (expected.minutes() != null && proposal.plan().roughSeconds() != null
                && Math.abs(proposal.plan().roughSeconds() - expected.minutes() * 60) > 180) {
            notes.add("about " + Math.round(proposal.plan().roughSeconds() / 60.0) + " minutes, not " + expected.minutes());
        }
        if (expected.name() != null && !proposal.plan().plan().name().strip().equals(expected.name())) {
            notes.add("named " + proposal.plan().plan().name() + ", not " + expected.name());
        }
        List<BlockBody> blocks = proposal.plan().plan().blocks();
        for (BlockMatch block : Objects.requireNonNullElse(expected.includes(), List.<BlockMatch>of())) {
            if (blocks.stream().noneMatch(body -> matches(block, body, ids))) {
                notes.add("no " + block.kind() + " " + Objects.requireNonNullElse(block.format(),
                        Objects.requireNonNullElse(block.fixedSet(), typeName(block.type()))));
            }
        }
        for (BlockMatch block : Objects.requireNonNullElse(expected.excludes(), List.<BlockMatch>of())) {
            if (blocks.stream().anyMatch(body -> matches(block, body, ids))) {
                notes.add("still has " + block.kind() + " " + typeName(block.type()));
            }
        }
        return new int[] {0, 0, 0};
    }

    private static boolean matches(BlockMatch want, BlockBody body, Map<String, Long> ids) {
        return body.kind().name().equals(want.kind())
                && (want.format() == null || want.format().equals(body.format()))
                && (want.type() == null || want.type() == body.type())
                && (want.fixedSet() == null || Objects.equals(ids.get("set:" + want.fixedSet()), body.fixedSetId()));
    }

    /** A proposal in a line, for the report. */
    private static String describe(Proposals.Proposal proposal) {
        if (proposal.tunes() != null) {
            return proposal.kind() + ": " + proposal.tunes().tunes().stream()
                    .map(tune -> tune.name() + " (" + typeName(tune.type()) + ", " + tune.source() + ")")
                    .collect(Collectors.joining("; "))
                    + (proposal.tunes().alreadyHave().isEmpty() ? "" : "; has already: "
                            + String.join(", ", proposal.tunes().alreadyHave()));
        }
        if (proposal.change() != null) {
            return proposal.kind() + " " + proposal.change().title() + ": " + proposal.change().lines().stream()
                    .map(line -> line.name() + (line.after().isEmpty() ? "" : " " + line.before() + " to " + line.after()))
                    .collect(Collectors.joining("; "));
        }
        if (proposal.changes() != null) {
            return proposal.kind() + ": " + proposal.changes().tunes().stream()
                    .map(change -> change.nameBefore() + " (" + change.typeBefore() + ") to " + change.name() + " (" + change.type() + ")")
                    .collect(Collectors.joining("; "));
        }
        if (proposal.dates() != null) {
            return proposal.kind() + ": " + proposal.dates().dates().stream()
                    .map(date -> date.name() + " (" + date.day() + (date.ticked() ? "" : ", unticked") + ")")
                    .collect(Collectors.joining("; "))
                    + (proposal.dates().alreadyHave().isEmpty() ? "" : "; has already: "
                            + String.join(", ", proposal.dates().alreadyHave()));
        }
        if (proposal.rotation() != null) {
            return proposal.kind() + (proposal.rotation().inRotation() ? " unpause: " : " pause: ") + proposal.rotation().tunes()
                    .stream().map(Proposals.RotationTune::name).collect(Collectors.joining(", "));
        }
        return proposal.kind() + (proposal.plan().planId() == null ? "" : " of plan " + proposal.plan().planId()) + ": "
                + proposal.plan().plan().name() + " = " + proposal.plan().plan().blocks().stream().map(ModelEval::block)
                        .collect(Collectors.joining(", "));
    }

    private static String block(BlockBody body) {
        String what = switch (body.kind()) {
            case FORMAT -> body.format();
            case TYPE -> body.type() + (body.size() == null ? "" : " x" + body.size());
            case FIXED_SET -> "set " + body.fixedSetId();
            case ANY_FIXED_SET -> "";
            case TIMED -> body.label() + " " + body.minutes() + " min";
        };
        return (body.kind() + " " + what).strip() + (body.count() == null || body.count() == 1 ? "" : " (" + body.count() + ")");
    }

    private static String key(String name) {
        String plain = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").replaceAll("\\s+", " ").strip();
        return plain.startsWith("the ") ? plain.substring(4) : plain;
    }

    /**
     * The same made-up piper for every case: a catalogue, six tunes, a fixed set and three plans.
     * Ids, by "plan:" or "set:" and the name, for the scoring.
     */
    private Map<String, Long> seed(String realCatalogue) throws IOException {
        Tables.empty(jdbc);
        if (realCatalogue != null && !realCatalogue.isBlank()) {
            // A private case's real list is placed against the real catalogue (the private
            // name,type file), as it would be in use.
            List<Object[]> rows = new ArrayList<>();
            List<String> lines = Files.readAllLines(Path.of(realCatalogue));
            for (String line : lines.subList(1, lines.size())) {
                List<String> cells = csvCells(line);
                if (cells.size() == 2) {
                    rows.add(new Object[] {cells.get(0), cells.get(1)});
                }
            }
            jdbc.batchUpdate("INSERT INTO tune_name (name, type) VALUES (?, ?) ON CONFLICT DO NOTHING", rows);
        }
        String[][] catalogue = {
            {"The Heather Brae Farewell", "MARCH_2_4"}, {"Mrs Agnes Dunbar of Kilwhannie", "STRATHSPEY"},
            {"The Cairnmore Ferryman", "REEL"}, {"Lament for the Glen of Torran", "PIOBAIREACHD"},
            {"The Bridge at Achnabrae", "MARCH_6_8"}, {"Leaving Strathorran", "SLOW_AIR"},
            {"Captain Euan Rossie's Welcome", "MARCH_3_4"}, {"The Dancing Ferrets of Balnagall", "JIG_6_8"},
            {"The Six-Mile Stile", "HORNPIPE"}, {"The Wren in the Thatch", "REEL"}, {"The Wren in the Thatch", "JIG_6_8"},
            {"Dunvarrie Castle", "MARCH_2_4"}, {"Brigadier Hamish Laird", "MARCH_2_4"}, {"The Tollcross Ceilidh", "REEL"},
            {"Kirsty Maclachlan's Strathspey", "STRATHSPEY"}, {"The Glenquoich Piper", "MARCH_4_4"},
            {"Maggie Torrance's Fancy", "JIG_9_8"},
        };
        for (String[] name : catalogue) {
            jdbc.update("INSERT INTO tune_name (name, type) VALUES (?, ?)", name[0], name[1]);
        }
        Map<String, Long> ids = new HashMap<>();
        String[][] tunes = {
            {"Brigadier Hamish Laird", "MARCH_2_4"}, {"The Tollcross Ceilidh", "REEL"}, {"Dunvarrie Castle", "MARCH_2_4"},
            {"Kirsty Maclachlan's Strathspey", "STRATHSPEY"}, {"The Glenquoich Piper", "MARCH_4_4"},
            {"Leaving Strathorran", "SLOW_AIR"},
        };
        for (String[] tune : tunes) {
            ids.put("tune:" + tune[0], add("/tunes", json.writeValueAsString(Map.of("name", tune[0], "type", tune[1]))));
        }
        long set = add("/fixed-sets", json.writeValueAsString(Map.of("name", "Competition Set", "tuneIds",
                List.of(ids.get("tune:Brigadier Hamish Laird"), ids.get("tune:Kirsty Maclachlan's Strathspey"),
                        ids.get("tune:The Tollcross Ceilidh")))));
        ids.put("set:Competition Set", set);
        ids.put("plan:Plan A", add("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        ids.put("plan:Plan B", add("/session-plans", """
                {"name": "Plan B", "blocks": [{"kind": "TYPE", "type": "STRATHSPEY", "size": 2},
                 {"kind": "TYPE", "type": "REEL", "size": 2}]}"""));
        ids.put("plan:Weekend", add("/session-plans", """
                {"name": "Weekend", "blocks": [{"kind": "TYPE", "type": "SLOW_AIR"}, {"kind": "FIXED_SET", "fixedSetId": %d}]}"""
                .formatted(set)));
        // One tune archived (builder note 33), to restore.
        long archived = add("/tunes", "{\"name\": \"Mrs Isla Drummond's Farewell\", \"type\": \"MARCH_2_4\"}");
        mvc.post().uri("/archive/tunes/" + archived).exchange();
        return ids;
    }

    /** One line of a CSV file, its quoted cells unquoted. */
    static List<String> csvCells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted && c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                cell.append('"');
                i++;
            } else if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells;
    }

    /** Adds through the API, as the piper would, and gives the new row's id. */
    private long add(String path, String body) {
        var added = mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
        String location = Objects.requireNonNull(added.getResponse().getHeader("Location"), () -> path + " gave no Location");
        return Long.parseLong(location.replaceAll(".*/", ""));
    }
}
