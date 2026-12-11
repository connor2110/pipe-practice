package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.assistant.AssistantTool;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.ObjectMapper;

/**
 * The assistant's read tools, called as Claude would call them but without Claude, for a piper
 * with a fixed set and a format of their own. They run outside any transaction, and once failed
 * on the set's and the format's lazily loaded lists (the model test, 6 Dec 2026). All data is
 * made up.
 */
@DatabaseTest
class AssistantReadToolsDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private List<AssistantTool> tools;

    @Autowired
    private ObjectMapper json;

    private long reel;
    private long jig;

    @BeforeEach
    void aPiperWithASetAndAFormat() {
        Tables.empty(jdbc);
        reel = id(post("/tunes", "{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}"));
        jig = id(post("/tunes", "{\"name\": \"Made-up Jig\", \"type\": \"JIG_6_8\"}"));
        post("/fixed-sets", "{\"name\": \"Made-up Set\", \"tuneIds\": [" + reel + ", " + jig + "], \"inRotation\": true}");
        post("/formats", "{\"name\": \"Reel and Jig\", \"slots\": [\"REEL\", \"JIG_6_8\"]}");
    }

    private String post(String path, String body) {
        var result = mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
        assertThat(result.getResponse().getStatus()).as(path).isBetween(200, 299);
        return result.getResponse().getHeader("Location");
    }

    private static long id(String location) {
        return Long.parseLong(location.replaceAll(".*/", ""));
    }

    private String run(String name) {
        AssistantTool tool = tools.stream().filter(t -> t.definition().name().equals(name)).findFirst().orElseThrow();
        return json.writeValueAsString(tool.run(Map.of()));
    }

    @Test
    void listFixedSetsGivesEachSetWithItsTunesInOrder() {
        assertThat(run("list_fixed_sets")).contains("\"name\":\"Made-up Set\"", "\"tuneIds\":[" + reel + "," + jig + "]");
    }

    @Test
    void listFormatsGivesTheBuiltInOnesAndThePipersOwnWithTheirSlots() {
        assertThat(run("list_formats")).contains("\"id\":\"msr\"", "\"name\":\"Reel and Jig\"", "\"slots\":[\"REEL\",\"JIG_6_8\"]");
    }
}
