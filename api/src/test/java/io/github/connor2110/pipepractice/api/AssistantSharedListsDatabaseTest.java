package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Sharing a tune list to help improve Birl (Connor, 8 Dec 2026): kept only when the piper ticks
 * the box, theirs in the data download, and deleted from Settings. Claude is stood in for; all
 * data is made up.
 */
@DatabaseTest
class AssistantSharedListsDatabaseTest {

    /** A tune proposed from a list. */
    static final String TUNES = """
            {"type": "tool_use", "id": "toolu_1", "name": "propose_tunes", "input": {"tunes": [
              {"name": "Made-up Reel", "type": "REEL", "typeFromList": true}]}}""";
    /** A date proposed from a calendar: for a day still to come, whenever the test runs. */
    static final String DATES = """
            {"type": "tool_use", "id": "toolu_2", "name": "propose_dates", "input": {"dates": [
              {"name": "Made-up Games", "day": "%s", "sure": true}]}}""".formatted(java.time.LocalDate.now().plusDays(40));

    /** What the stand-in proposes from the next file, before it answers in words: tool uses, comma-separated. */
    static volatile String proposing = TUNES;

    @TestConfiguration
    static class StandIn {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                // A message's first call proposes; the next (after the tool results) answers.
                boolean first = params.messages().size() == 1;
                String content = first ? "[" + proposing + "]" : "[{\"type\": \"text\", \"text\": \"I found 1 tune.\"}]";
                boolean tools = content.contains("tool_use");
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-haiku-5-5",
                             "content": %s, "stop_reason": "%s",
                             "stop_sequence": null, "usage": {"input_tokens": 100, "output_tokens": 10}}
                            """.formatted(content, tools ? "tool_use" : "end_turn"), Message.class);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
        proposing = TUNES;
    }

    private MvcTestResult send(String fileName, String content, Boolean share) {
        String data = Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8));
        return mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON).content("""
                {"history": [], "message": "Add these", "file": {"name": "%s", "data": "%s"}%s}
                """.formatted(fileName, data, share == null ? "" : ", \"share\": " + share)).exchange();
    }

    private int kept() {
        return jdbc.queryForObject("SELECT count(*) FROM shared_tune_list", Integer.class);
    }

    @Test
    void aListIsKeptOnlyWhenThePiperTicksTheBox() {
        assertThat(send("tunes.txt", "Made-up Reel", null)).hasStatusOk();
        assertThat(send("tunes.txt", "Made-up Reel", false)).hasStatusOk();
        assertThat(kept()).isZero();
        // No file, nothing to keep, whatever the box says.
        assertThat(mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"history\": [], \"message\": \"Hello\", \"share\": true}").exchange()).hasStatusOk();
        assertThat(kept()).isZero();

        assertThat(send("My tunes.txt", "Made-up Reel\nMade-up Jig", true)).hasStatusOk();

        assertThat(jdbc.queryForList("SELECT file_name || ' | ' || text || ' | ' || reply FROM shared_tune_list", String.class))
                .containsExactly("My tunes.txt | Made-up Reel\nMade-up Jig | I found 1 tune.");
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.sharedLists").isEqualTo(1);
    }

    @Test
    void aSharedFileFullOfNulCharactersIsStillAnsweredAndKeptWithoutThem() {
        // A UTF-16 text file (Notepad's "Unicode"), which Birl reads as UTF-8: a NUL after each letter.
        String data = Base64.getEncoder().encodeToString("Made-up Reel".getBytes(StandardCharsets.UTF_16LE));
        var reply = mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON).content("""
                {"history": [], "message": "Add these", "file": {"name": "unicode.txt", "data": "%s"}, "share": true}
                """.formatted(data)).exchange();

        assertThat(reply).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("I found 1 tune.");
        assertThat(jdbc.queryForList("SELECT text FROM shared_tune_list", String.class)).containsExactly("Made-up Reel");
    }

    // Builder note 54: kept only when the answer proposed tunes; a calendar, never.
    @Test
    void aCalendarIsNeverKeptAndNorIsAFileNothingWasProposedFrom() {
        proposing = DATES;
        assertThat(send("Season.txt", "Made-up Games, 21 January", true)).hasStatusOk();
        // Tunes and dates from one file: it holds dates, so it may hold other people's names.
        proposing = TUNES + ", " + DATES.replace("toolu_2", "toolu_3");
        assertThat(send("Season and tunes.csv", "Made-up Reel\nMade-up Games, 21 January", true)).hasStatusOk();
        // A calendar file, even if only tunes came of it.
        proposing = TUNES;
        assertThat(send("Season.ics", "BEGIN:VCALENDAR\nEND:VCALENDAR", true)).hasStatusOk();
        // Nothing proposed at all.
        proposing = "{\"type\": \"text\", \"text\": \"Nothing here.\"}";
        assertThat(send("Notes.txt", "Nothing to add", true)).hasStatusOk();
        assertThat(kept()).isZero();
    }

    @Test
    void aSharedListIsInTheDownloadAndSettingsDeletesThem() {
        send("tunes.csv", "Name,Type\nMade-up Reel,Reel", true);

        assertThat(mvc.get().uri("/account/data").exchange()).bodyJson()
                .extractingPath("$.sharedTuneLists[0].file_name").isEqualTo("tunes.csv");

        assertThat(mvc.delete().uri("/assistant/shared-lists").exchange()).hasStatusOk().bodyJson()
                .extractingPath("$.deleted").isEqualTo(1);
        assertThat(kept()).isZero();
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.sharedLists").isEqualTo(0);
    }
}
