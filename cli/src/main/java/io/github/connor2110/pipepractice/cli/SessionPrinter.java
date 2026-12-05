package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.engine.DateReport;
import io.github.connor2110.pipepractice.engine.LengthSuggestion;
import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.Session;
import io.github.connor2110.pipepractice.engine.Streaks;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Turns a recommendation into plain text for the terminal. */
final class SessionPrinter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK);

    private final StringBuilder text = new StringBuilder();
    private final Repertoire repertoire;

    private SessionPrinter(Repertoire repertoire) {
        this.repertoire = repertoire;
    }

    static String print(Recommendation recommendation, Optional<Session> edited, Streaks streaks, Repertoire repertoire,
            LocalDate date, Duration length) {
        SessionPrinter printer = new SessionPrinter(repertoire);
        printer.line("%s for %s, %s available".formatted(
                recommendation.plan().name(), DAY.format(date), Lengths.format(length)));
        printer.line(streakLine(streaks));
        printer.line("");
        printer.session(recommendation.session());
        recommendation.lengthSuggestion().ifPresent(printer::lengthSuggestion);
        for (PracticeItem item : recommendation.longerThanSession()) {
            printer.line("On its own, %s (%s) is longer than the whole %s session.".formatted(
                    describe(item), Lengths.format(item.length()), Lengths.format(length)));
        }
        recommendation.dateReport().ifPresent(printer::dateReport);
        edited.ifPresent(session -> printer.edited(session, length));
        return printer.text.toString();
    }

    /** "12 nights in a row (longest 20)." */
    static String streakLine(Streaks streaks) {
        if (streaks.longest() == 0) {
            return "No nights played yet.";
        }
        String current = streaks.current() == 0 ? "No nights in a row just now"
                : streaks.current() == 1 ? "1 night in a row" : streaks.current() + " nights in a row";
        return "%s (longest %d).".formatted(current, streaks.longest());
    }

    private void edited(Session session, Duration length) {
        line("With your edits:");
        session(session);
        Duration over = session.total().minus(length);
        if (over.isPositive()) {
            line("That is %s over tonight's %s.".formatted(Lengths.format(over), Lengths.format(length)));
        }
    }

    private void session(Session session) {
        List<PracticeItem> items = session.items();
        for (int i = 0; i < items.size(); i++) {
            PracticeItem item = items.get(i);
            line("%3d. %-22s %6s  %s".formatted(i + 1, label(item), Lengths.format(item.length()), tuneNames(item)));
        }
        if (!session.rest().isZero() && items.size() > 1) {
            String rests = "%d rests of %s".formatted(items.size() - 1, Lengths.format(session.rest()));
            line("     %-22s %6s".formatted(rests, Lengths.format(session.rest().multipliedBy(items.size() - 1))));
        }
        line("     %-22s %6s".formatted("Total", Lengths.format(session.total())));
        line("");
        for (String notice : session.notices()) {
            line(notice);
        }
    }

    private void lengthSuggestion(LengthSuggestion suggestion) {
        boolean adding = suggestion.changes().stream().allMatch(change -> change.difference() > 0);
        line(adding ? "Tonight is longer than usual. Suggested:" : "The plan is longer than tonight. Suggested:");
        for (LengthSuggestion.Change change : suggestion.changes()) {
            line("  %s: %d -> %d".formatted(describe(change.block().kind()), change.block().count(), change.suggestedCount()));
        }
        line("That makes:");
        session(suggestion.session());
        line("To log that version, add --accept-length-change.");
        line("");
    }

    private void dateReport(DateReport report) {
        line("Target date %s: %d day(s) after tonight.".formatted(DAY.format(report.targetDate()), report.daysLeft()));
        if (!report.offeredAdditions().isEmpty()) {
            line("Still to play before then, and not in tonight's session (add --with-date-additions to log them):");
            for (PracticeItem item : report.offeredAdditions()) {
                line("   + %-22s %6s  %s".formatted(label(item), Lengths.format(item.length()), tuneNames(item)));
            }
        }
        String stillToPlay = Stream.concat(
                        report.tunesStillToPlay().stream().map(Tune::name),
                        report.setsStillToPlay().stream().map(FixedSet::name))
                .collect(Collectors.joining(", "));
        if (report.allCovered() && report.offeredAdditions().isEmpty()) {
            line("Everything in rotation has had a play in the final fortnight, or will tonight.");
        } else if (!report.allCovered()) {
            if (report.fitsInTimeLeft()) {
                line("Still to play in later sessions: " + stillToPlay + ".");
            } else if (report.daysLeft() == 0) {
                line("These won't get a play before the date: " + stillToPlay + ".");
            } else {
                line("These may not all fit in the time left before the date: " + stillToPlay + ".");
            }
        }
    }

    private static String label(PracticeItem item) {
        return switch (item) {
            case PracticeItem.Combination combination -> combination.format().name();
            case PracticeItem.Group group -> groupName(group.type(), group.tunes().size());
            case PracticeItem.FixedSetItem _ -> "Fixed set";
            case PracticeItem.Timed timed -> timed.label();
        };
    }

    private static String tuneNames(PracticeItem item) {
        String names = item.tunes().stream().map(Tune::name).collect(Collectors.joining(", "));
        return item instanceof PracticeItem.FixedSetItem set ? set.fixedSet().name() + ": " + names : names;
    }

    private static String describe(PracticeItem item) {
        return item instanceof PracticeItem.FixedSetItem set ? set.fixedSet().name() : tuneNames(item);
    }

    private String describe(ItemKind kind) {
        return switch (kind) {
            case ItemKind.OfFormat(String formatId) -> repertoire.format(formatId).orElseThrow().name();
            case ItemKind.OfType(TuneType type, int size) -> groupName(type, size);
            case ItemKind.AnyFixedSet() -> "Fixed set";
            case ItemKind.NamedFixedSet(String id) -> "Fixed set " + repertoire.fixedSet(id).orElseThrow().name();
            case ItemKind.Timed(String label, java.time.Duration length) -> label + " (" + length.toMinutes() + " min)";
        };
    }

    /** "piobaireachd" for one tune, "3/4 marches (3)" for a group. */
    private static String groupName(TuneType type, int size) {
        return size == 1 ? type.displayName() : "%s (%d)".formatted(type.pluralName(), size);
    }

    private void line(String line) {
        text.append(line).append(System.lineSeparator());
    }
}
