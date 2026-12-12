package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.account.Accounts;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Builder note 50, point 2: pipers are kept apart by Hibernate's @TenantId filter (AccountScope)
 * and, in plain SQL, by the account added by hand. This proves it across the whole API: piper A
 * has one of everything, then piper B tries every endpoint with A's ids, signed in as on the
 * server (a made-up Google client, and nobody an admin). Each answers as if A's
 * record didn't exist, nothing B gets back holds A's data, and A's rows are byte for byte as they
 * were. An endpoint added to the API but not to {@link #ENDPOINTS} fails the test, so a new one
 * can't be forgotten. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "BIRL_FEEDBACK=true"})
class AccountSeparationDatabaseTest {

    /** In every name of A's, so anything of A's that reaches B is seen. */
    private static final String MARK = "Alpha";
    private static final String DATE = "2026-12-05";

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    /** Whose request it is: the Google subject of the piper signed in. */
    private String signedIn;

    /** What the stand-in Claude was sent, to check none of A's proposals went to it. */
    static final List<MessageCreateParams> SENT = new ArrayList<>();

    @TestConfiguration
    static class StandIns {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                SENT.add(params);
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                             "content": [{"type": "text", "text": "Noted."}], "stop_reason": "end_turn",
                             "stop_sequence": null, "usage": {"input_tokens": 10, "output_tokens": 2}}""", Message.class);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    /**
     * Every endpoint, as Spring maps it, and what this test does with it. Add a new endpoint here
     * (and a check below) or the test fails.
     */
    static final Set<String> ENDPOINTS = Set.of(
            "GET /health",
            "GET /account", "GET /account/data", "DELETE /account",
            "GET /archive", "POST /archive/{kind}/{id}", "POST /archive/{kind}/{id}/restore",
            "GET /assistant", "POST /assistant/messages", "POST /assistant/proposals/{id}/apply",
            "POST /assistant/proposals/{id}/undo", "DELETE /assistant/shared-lists",
            "GET /admin/shared-lists", "GET /admin/shared-lists/{id}/file", "GET /admin/pipers",
            "GET /fixed-sets", "GET /fixed-sets/{id}", "POST /fixed-sets", "PUT /fixed-sets/{id}",
            "GET /formats", "POST /formats", "PUT /formats/{id}",
            "GET /tune-names", "POST /tune-names", "GET /tune-names/unlisted", "DELETE /tune-names/unlisted",
            "GET /tune-names/reviewed.csv",
            "GET /session-plans", "GET /session-plans/{id}", "POST /session-plans", "PUT /session-plans/{id}",
            "PUT /session-plans/order",
            "GET /progress", "GET /progress/calendar",
            "POST /sessions/recommend", "POST /sessions/recommend/fill", "POST /sessions/recommend/replace",
            "POST /sessions", "GET /sessions", "GET /sessions/{id}", "PUT /sessions/{id}/items",
            "PATCH /sessions/{id}/items/{item}/tunes/{tune}", "DELETE /sessions/{id}",
            "GET /settings", "PUT /settings",
            "GET /dates", "POST /dates", "PUT /dates/{id}", "DELETE /dates/{id}",
            "POST /feedback", "GET /admin/feedback", "POST /admin/feedback/{id}/done",
            "GET /tunes", "GET /tunes/{id}", "POST /tunes", "PUT /tunes/{id}",
            "GET /tune-types");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RequestMappingHandlerMapping mappings;

    @Autowired
    private Accounts accounts;

    /** What went wrong, all of it, so one run shows every gap. */
    private final List<String> faults = new ArrayList<>();

    @Test
    void everyEndpointIsOnTheList() {
        Set<String> mapped = new TreeSet<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mappings.getHandlerMethods().entrySet()) {
            if (!entry.getValue().getBeanType().getPackageName().startsWith("io.github.connor2110.pipepractice")) {
                continue;
            }
            RequestMappingInfo info = entry.getKey();
            for (var method : info.getMethodsCondition().getMethods()) {
                for (String path : info.getPatternValues()) {
                    mapped.add(method + " " + path);
                }
            }
        }
        assertThat(mapped).as("endpoints, against AccountSeparationDatabaseTest.ENDPOINTS")
                .containsExactlyInAnyOrderElementsOf(ENDPOINTS);
    }

    @Test
    void anotherPipersRecordsAreOutOfReachFromEveryEndpoint() {
        Tables.empty(jdbc);
        SENT.clear();
        accounts.signIn("GOOGLE", "made-up-a", "a@example.com", "Made-up A");
        accounts.signIn("GOOGLE", "made-up-b", "b@example.com", "Made-up B");
        long first = jdbc.queryForObject("SELECT id FROM account WHERE subject = 'made-up-a'", Long.class);

        // A: one of everything.
        signedIn = "made-up-a";
        long aTune = id(send("POST", "/tunes", "{\"name\": \"Alpha Reel\", \"type\": \"REEL\"}"));
        long aArchivedTune = id(send("POST", "/tunes", "{\"name\": \"Alpha Old Reel\", \"type\": \"REEL\"}"));
        send("POST", "/archive/tunes/" + aArchivedTune, "");
        long aSet = id(send("POST", "/fixed-sets", "{\"name\": \"Alpha Set\", \"tuneIds\": [" + aTune + "]}"));
        String aFormat = body(send("POST", "/formats", "{\"name\": \"Alpha Format\", \"slots\": [\"REEL\"]}"))
                .replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        long aPlan = id(send("POST", "/session-plans", """
                {"name": "Alpha Plan", "blocks": [{"kind": "FIXED_SET", "fixedSetId": %d}, {"kind": "FORMAT", "format": "%s"}]}"""
                .formatted(aSet, aFormat)));
        send("PUT", "/settings", "{\"usualMinutes\": 45}");
        long aDate = id(send("POST", "/dates", "{\"name\": \"Alpha Competition\", \"day\": \"2027-03-14\"}"));
        long aFeedback = id(send("POST", "/feedback", "{\"words\": \"Alpha feedback\"}"));
        long aSession = id(send("POST", "/sessions", """
                {"date": "%s", "lengthMinutes": 45, "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}"""
                .formatted(DATE, aTune)));
        UUID aProposal = UUID.randomUUID();
        UUID aApplied = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO assistant_proposal (id, account_id, kind, payload, summary) VALUES
                (?, ?, 'ADD_TUNES', '{"tunes": [{"name": "Alpha Jig", "type": "JIG_6_8", "source": "LIST"}], "alreadyHave": []}',
                 'Alpha proposal: add Alpha Jig')""", aProposal, first);
        jdbc.update("""
                INSERT INTO assistant_proposal (id, account_id, kind, payload, made, summary, applied_at) VALUES
                (?, ?, 'ADD_TUNES', '{"tunes": [], "alreadyHave": []}', '{}', 'Alpha applied proposal', now())""",
                aApplied, first);
        jdbc.update("INSERT INTO assistant_month (account_id, month, messages) VALUES (?, DATE '2026-12-01', 39)",
                first);
        long aShared = jdbc.queryForObject("""
                INSERT INTO shared_tune_list (account_id, file_name, text, reply, proposals)
                VALUES (?, 'Alpha list.txt', 'Alpha Reel', 'Alpha reply', '[]')
                RETURNING id""", Long.class, first);
        String before = everythingOf(first);
        assertThat(before).contains(MARK);

        // B: a tune of its own, for bodies that need one, then every endpoint with A's ids.
        signedIn = "made-up-b";
        long bTune = id(send("POST", "/tunes", "{\"name\": \"Bravo Reel\", \"type\": \"REEL\"}"));

        open("GET", "/health", "");
        open("GET", "/account", "");
        open("GET", "/account/data", "");
        open("GET", "/archive", "");
        for (String[] kind : new String[][] {{"tunes", String.valueOf(aArchivedTune)}, {"tunes", String.valueOf(aTune)},
                {"fixed-sets", String.valueOf(aSet)}, {"formats", aFormat}, {"plans", String.valueOf(aPlan)}}) {
            notFound("POST", "/archive/" + kind[0] + "/" + kind[1], "");
            notFound("POST", "/archive/" + kind[0] + "/" + kind[1] + "/restore", "");
        }

        open("GET", "/assistant", "");
        open("POST", "/assistant/messages", """
                {"history": [{"role": "user", "text": "Add a jig"},
                  {"role": "assistant", "text": "Here it is.", "proposals": [{"id": "%s", "declined": false}]}],
                 "message": "Thanks"}""".formatted(aProposal));
        if (SENT.stream().anyMatch(params -> params.toString().contains(MARK))) {
            faults.add("POST /assistant/messages: A's proposal reached the model through B's history");
        }
        notFound("POST", "/assistant/proposals/" + aProposal + "/apply", "{}");
        notFound("POST", "/assistant/proposals/" + aApplied + "/undo", "");
        open("DELETE", "/assistant/shared-lists", "");
        refused("GET", "/admin/shared-lists", "");
        refused("GET", "/admin/shared-lists/" + aShared + "/file", "");
        refused("GET", "/admin/pipers", "");

        open("GET", "/fixed-sets", "");
        notFound("GET", "/fixed-sets/" + aSet, "");
        refused("POST", "/fixed-sets", "{\"name\": \"Taken\", \"tuneIds\": [" + aTune + "]}");
        notFound("PUT", "/fixed-sets/" + aSet, "{\"name\": \"Taken\", \"tuneIds\": [" + bTune + "]}");

        open("GET", "/formats", "");
        open("POST", "/formats", "{\"name\": \"Bravo Format\", \"slots\": [\"REEL\"]}");
        notFound("PUT", "/formats/" + aFormat, "{\"name\": \"Taken\", \"slots\": [\"REEL\"]}");

        // The catalogue of tune names is everyone's, not a piper's; its review is for admins only.
        open("GET", "/tune-names?q=alp", "");
        refused("POST", "/tune-names", "{\"name\": \"Bravo Name\", \"type\": \"REEL\"}");
        refused("GET", "/tune-names/unlisted", "");
        refused("DELETE", "/tune-names/unlisted?name=Alpha%20Reel&type=REEL", "");
        refused("GET", "/tune-names/reviewed.csv", "");

        open("GET", "/session-plans", "");
        notFound("GET", "/session-plans/" + aPlan, "");
        refused("POST", "/session-plans", "{\"name\": \"Taken\", \"blocks\": [{\"kind\": \"FIXED_SET\", \"fixedSetId\": "
                + aSet + "}]}");
        refused("POST", "/session-plans", "{\"name\": \"Taken\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \""
                + aFormat + "\"}]}");
        notFound("PUT", "/session-plans/" + aPlan, "{\"name\": \"Taken\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}");
        refused("PUT", "/session-plans/order", "{\"planIds\": [" + aPlan + "]}");

        open("GET", "/progress?date=" + DATE, "");
        open("GET", "/progress/calendar?date=" + DATE + "&month=2026-12", "");
        refused("POST", "/sessions/recommend", "{\"date\": \"" + DATE + "\", \"sessionPlanId\": " + aPlan + "}");
        open("POST", "/sessions/recommend/fill", "{\"date\": \"" + DATE + "\", \"items\": [], \"kind\": \"FIXED_SET\", "
                + "\"fixedSetId\": " + aSet + "}");
        open("POST", "/sessions/recommend/replace", "{\"date\": \"" + DATE + "\", \"items\": [{\"kind\": \"TYPE\", "
                + "\"type\": \"REEL\", \"tunes\": [{\"id\": " + aTune + "}]}], \"index\": 0}");
        refused("POST", "/sessions", "{\"date\": \"" + DATE + "\", \"items\": [{\"tunes\": [{\"tuneId\": " + aTune
                + ", \"played\": true}]}]}");
        refused("POST", "/sessions", "{\"date\": \"" + DATE + "\", \"items\": [{\"fixedSetId\": " + aSet
                + ", \"tunes\": [{\"tuneId\": " + bTune + ", \"played\": true}]}]}");
        open("GET", "/sessions?from=2026-12-01&to=2026-12-31", "");
        notFound("GET", "/sessions/" + aSession, "");
        notFound("PUT", "/sessions/" + aSession + "/items", "[{\"tunes\": [{\"tuneId\": " + bTune + ", \"played\": true}]}]");
        notFound("PATCH", "/sessions/" + aSession + "/items/0/tunes/0", "{\"played\": false}");
        notFound("DELETE", "/sessions/" + aSession, "");

        open("GET", "/settings", "");
        open("PUT", "/settings", "{\"usualMinutes\": 20}");
        open("GET", "/dates", "");
        open("POST", "/dates", "{\"name\": \"Bravo Competition\", \"day\": \"2027-03-14\"}");
        notFound("PUT", "/dates/" + aDate, "{\"name\": \"Taken\", \"day\": \"2027-04-01\"}");
        notFound("DELETE", "/dates/" + aDate, "");
        open("POST", "/feedback", "{\"words\": \"Bravo feedback\"}");
        refused("GET", "/admin/feedback", "");
        refused("POST", "/admin/feedback/" + aFeedback + "/done", "");
        open("GET", "/tunes", "");
        notFound("GET", "/tunes/" + aTune, "");
        open("POST", "/tunes", "{\"name\": \"Bravo Jig\", \"type\": \"JIG_6_8\"}");
        notFound("PUT", "/tunes/" + aTune, "{\"name\": \"Taken\", \"type\": \"REEL\"}");
        open("GET", "/tune-types", "");

        // Last: B leaves Birl, and takes nothing of A's.
        open("DELETE", "/account", "");

        assertThat(faults).as("what B could reach of A's").isEmpty();
        assertThat(everythingOf(first)).as("A's records afterwards").isEqualTo(before);
    }

    /** An endpoint for B's own records: any answer, but nothing of A's in it. */
    private MvcTestResult open(String method, String path, String json) {
        MvcTestResult result = send(method, path, json);
        if (body(result).contains(MARK)) {
            faults.add(method + " " + path + ": answered with A's data: " + body(result));
        }
        if (result.getResponse().getStatus() >= 500) {
            faults.add(method + " " + path + ": " + result.getResponse().getStatus());
        }
        return result;
    }

    /** A's record by id: as if it didn't exist. */
    private void notFound(String method, String path, String json) {
        MvcTestResult result = open(method, path, json);
        if (result.getResponse().getStatus() != 404) {
            faults.add(method + " " + path + ": " + result.getResponse().getStatus() + ", not 404");
        }
    }

    /** A request using A's ids, or one for admins: turned down (4xx), never done. */
    private void refused(String method, String path, String json) {
        MvcTestResult result = open(method, path, json);
        int status = result.getResponse().getStatus();
        if (status < 400 || status >= 500) {
            faults.add(method + " " + path + ": " + status + ", not refused");
        }
    }

    private MvcTestResult send(String method, String path, String json) {
        var request = switch (method) {
            case "GET" -> mvc.get();
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            case "PATCH" -> mvc.patch();
            case "DELETE" -> mvc.delete();
            default -> throw new IllegalArgumentException(method);
        };
        request.uri(path).with(oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(signedIn)))
                .with(csrf());
        return json.isEmpty() ? request.exchange() : request.contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static long id(MvcTestResult created) {
        assertThat(created.getResponse().getStatus()).as(body(created)).isEqualTo(201);
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    /**
     * Every row of an account's, in every table that has an account, and the rows hanging off them
     * (a format's slots, a set's tunes, a plan's blocks, a night's items and their tunes), as text.
     */
    private String everythingOf(long account) {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = current_schema() AND column_name = 'account_id' ORDER BY table_name""", String.class);
        List<String> rows = new ArrayList<>();
        for (String table : tables) {
            rows.addAll(jdbc.queryForList("SELECT row_to_json(t)::text FROM " + table + " t WHERE account_id = ? "
                    + "ORDER BY row_to_json(t)::text", String.class, account));
        }
        String[][] children = {
            {"format_slot", "format_id", "format"}, {"fixed_set_tune", "fixed_set_id", "fixed_set"},
            {"plan_block", "session_plan_id", "session_plan"}, {"played_item", "practice_session_id", "practice_session"},
        };
        for (String[] child : children) {
            rows.addAll(jdbc.queryForList("SELECT row_to_json(c)::text FROM " + child[0] + " c JOIN " + child[2]
                    + " p ON p.id = c." + child[1] + " WHERE p.account_id = ? ORDER BY row_to_json(c)::text",
                    String.class, account));
        }
        rows.addAll(jdbc.queryForList("""
                SELECT row_to_json(t)::text FROM played_tune t JOIN played_item i ON i.id = t.played_item_id
                JOIN practice_session s ON s.id = i.practice_session_id WHERE s.account_id = ?
                ORDER BY row_to_json(t)::text""", String.class, account));
        return rows.stream().collect(Collectors.joining("\n"));
    }
}
