package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.models.messages.Tool;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The API compiles every strict tool's schema into one grammar, and refused every request once
 * builder note 33's tools were strict too ("The compiled grammar is too large", 8 Dec 2026). So
 * those are loose, and Birl's own code checks their input.
 */
class LooseToolsTest {

    @Test
    void theNote33ToolsAreNotStrict() {
        MoreTools tools = new MoreTools();
        List<Tool> loose = List.of(tools.proposeArchive(null).definition(), tools.proposePlanOrder(null).definition(),
                tools.proposeSettings(null).definition(), tools.proposeFixedSets(null).definition(),
                tools.proposeFormats(null).definition());
        assertThat(loose).allSatisfy(tool -> assertThat(tool.strict()).hasValue(false));
        // Still a schema with every property required, for Claude to follow.
        assertThat(loose.get(2).inputSchema().required()).hasValueSatisfying(required ->
                assertThat(required).contains("usualMinutes", "restSeconds"));
    }
}
