package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Two devices editing one thing (builder note 50, point 3): each tune, set, format, plan and the
 * settings has a version; a change made from an older one (If-Match) is refused with Connor's
 * wording and nothing is saved; a change made from the latest, or with no version at all, goes
 * through. Moving a plan in the rotation isn't a change to it. And an assistant's proposal
 * confirmed after its record changed is refused whole. All data is made up.
 */
@DatabaseTest
class VersionsDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void empty() {
        Tables.empty(jdbc);
    }

    private MvcTestResult send(String method, String path, String body, Long version) {
        var request = switch (method) {
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            default -> throw new IllegalArgumentException(method);
        };
        request.uri(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (version != null) {
            request.header("If-Match", "\"" + version + "\"");
        }
        return request.exchange();
    }

    private JsonNode body(MvcTestResult result) {
        try {
            return json.readTree(result.getResponse().getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static long id(MvcTestResult created) {
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    /** The same change from the latest version goes through; from an older one, refused. */
    private void staleIsRefused(String path, String first, String second, String field, String kept) {
        MvcTestResult fresh = send("PUT", path, first, 0L);
        assertThat(fresh).hasStatusOk();
        long now = body(fresh).get("version").asLong();
        assertThat(now).as(path + " after one change").isEqualTo(1);

        // The other device, still on version 0.
        MvcTestResult stale = send("PUT", path, second, 0L);
        assertThat(stale).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(stale).get("detail").asText()).isEqualTo(Versions.CHANGED);
        assertThat(body(mvc.get().uri(path).exchange()).get(field).asText()).as(path + ", nothing saved").isEqualTo(kept);

        // From the latest it goes through, and so does a change with no version (an older app).
        assertThat(send("PUT", path, second, now)).hasStatusOk();
        assertThat(send("PUT", path, first, null)).hasStatusOk();
    }

    @Test
    void aChangeFromAnOlderVersionOfATuneSetFormatOrPlanIsRefused() {
        long tune = id(send("POST", "/tunes", "{\"name\": \"Reel A\", \"type\": \"REEL\"}", null));
        assertThat(body(mvc.get().uri("/tunes/" + tune).exchange()).get("version").asLong()).isZero();
        staleIsRefused("/tunes/" + tune, "{\"name\": \"Reel B\", \"type\": \"REEL\"}",
                "{\"name\": \"Reel C\", \"type\": \"REEL\"}", "name", "Reel B");

        long set = id(send("POST", "/fixed-sets", "{\"name\": \"Set A\", \"tuneIds\": [" + tune + "]}", null));
        staleIsRefused("/fixed-sets/" + set, "{\"name\": \"Set B\", \"tuneIds\": [" + tune + "]}",
                "{\"name\": \"Set C\", \"tuneIds\": [" + tune + "]}", "name", "Set B");

        long format = Long.parseLong(body(send("POST", "/formats", "{\"name\": \"Format A\", \"slots\": [\"REEL\"]}", null))
                .get("id").asText());
        // Formats have no GET of one: the list has it.
        MvcTestResult fresh = send("PUT", "/formats/" + format, "{\"name\": \"Format B\", \"slots\": [\"REEL\"]}", 0L);
        assertThat(body(fresh).get("version").asLong()).isEqualTo(1);
        MvcTestResult stale = send("PUT", "/formats/" + format, "{\"name\": \"Format C\", \"slots\": [\"REEL\"]}", 0L);
        assertThat(stale).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(stale).get("detail").asText()).isEqualTo(Versions.CHANGED);
        assertThat(body(mvc.get().uri("/formats").exchange()).toString()).contains("Format B").doesNotContain("Format C");

        long plan = id(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}",
                null));
        staleIsRefused("/session-plans/" + plan, "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}",
                "{\"name\": \"Plan C\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}", "name", "Plan B");
    }

    @Test
    void movingPlansInTheRotationDoesntChangeThem() {
        String block = "{\"name\": \"%s\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}";
        long first = id(send("POST", "/session-plans", block.formatted("Plan A"), null));
        long second = id(send("POST", "/session-plans", block.formatted("Plan B"), null));

        assertThat(send("PUT", "/session-plans/order", "{\"planIds\": [" + second + ", " + first + "]}", null)).hasStatusOk();

        // A plan opened before the reorder still saves from the version it was opened at.
        assertThat(body(mvc.get().uri("/session-plans/" + first).exchange()).get("version").asLong()).isZero();
        assertThat(send("PUT", "/session-plans/" + first, block.formatted("Plan A, changed"), 0L)).hasStatusOk();
    }

    @Test
    void everySaveOfTheSettingsIsANewVersionAndAnOlderOneIsRefused() {
        long start = body(mvc.get().uri("/settings").exchange()).get("version").asLong();
        // Only a usual length: in its own table, but still a new version of the settings.
        MvcTestResult saved = send("PUT", "/settings", "{\"usualMinutes\": 30, \"usualLengths\": {\"REEL\": 55}}", start);
        assertThat(saved).hasStatusOk();
        long now = body(saved).get("version").asLong();
        assertThat(now).isGreaterThan(start);

        MvcTestResult stale = send("PUT", "/settings", "{\"usualMinutes\": 45}", start);
        assertThat(stale).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(stale).get("detail").asText()).isEqualTo(Versions.CHANGED);
        assertThat(body(mvc.get().uri("/settings").exchange()).get("usualMinutes").asInt()).isEqualTo(30);

        // One device saving twice: the second from the version the first gave back.
        assertThat(send("PUT", "/settings", "{\"usualMinutes\": 45}", now)).hasStatusOk();
    }

    @Test
    void anAssistantProposalConfirmedAfterItsTunesChangedIsRefusedWhole() {
        long reel = id(send("POST", "/tunes", "{\"name\": \"Reel A\", \"type\": \"REEL\"}", null));
        long jig = id(send("POST", "/tunes", "{\"name\": \"Jig A\", \"type\": \"JIG_6_8\"}", null));
        UUID proposal = UUID.randomUUID();
        jdbc.update("INSERT INTO assistant_proposal (id, account_id, kind, payload) VALUES (?, ?, 'CHANGE_TUNES', ?)",
                proposal, CurrentAccount.FIRST, """
                {"tunes": [{"id": %d, "nameBefore": "Reel A", "typeBefore": "REEL", "name": "Reel A", "type": "JIG_6_8", "version": 0},
                           {"id": %d, "nameBefore": "Jig A", "typeBefore": "JIG_6_8", "name": "Jig A", "type": "REEL", "version": 0}]}"""
                        .formatted(reel, jig));
        // The jig changed on another device after the assistant proposed this.
        assertThat(send("PUT", "/tunes/" + jig, "{\"name\": \"Jig A\", \"type\": \"JIG_6_8\", \"notes\": \"Made-up note\"}",
                0L)).hasStatusOk();

        MvcTestResult applied = send("POST", "/assistant/proposals/" + proposal + "/apply", "{}", null);
        assertThat(applied).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(applied).get("detail").asText()).isEqualTo(Versions.CHANGED);
        // Nothing of it was done, the reel included, and it's still there to look at.
        assertThat(body(mvc.get().uri("/tunes/" + reel).exchange()).get("type").asText()).isEqualTo("REEL");
        assertThat(jdbc.queryForObject("SELECT applied_at IS NULL FROM assistant_proposal WHERE id = ?", Boolean.class, proposal))
                .isTrue();
    }

    @Test
    void anAssistantPlanChangeConfirmedAfterThePlanChangedIsRefused() throws Exception {
        long plan = id(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}",
                null));
        String before = mvc.get().uri("/session-plans/" + plan).exchange().getResponse().getContentAsString();
        UUID proposal = UUID.randomUUID();
        jdbc.update("INSERT INTO assistant_proposal (id, account_id, kind, payload) VALUES (?, ?, 'CHANGE_PLAN', ?)",
                proposal, CurrentAccount.FIRST, """
                {"planId": %d, "plan": {"name": "Plan A", "blocks": [{"kind": "TYPE", "type": "REEL", "size": 2}]},
                 "before": %s}""".formatted(plan, before));
        assertThat(send("PUT", "/session-plans/" + plan, "{\"name\": \"Plan A, mine\", \"blocks\": [{\"kind\": \"TYPE\", "
                + "\"type\": \"REEL\"}]}", 0L)).hasStatusOk();

        MvcTestResult applied = send("POST", "/assistant/proposals/" + proposal + "/apply", "{}", null);
        assertThat(applied).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(applied).get("detail").asText()).isEqualTo(Versions.CHANGED);
        assertThat(body(mvc.get().uri("/session-plans/" + plan).exchange()).get("name").asText()).isEqualTo("Plan A, mine");
    }
}
