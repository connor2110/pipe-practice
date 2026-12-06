package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.models.messages.Tool;
import java.util.Map;

/**
 * One of Birl's own operations, offered to Claude as a tool (DESIGN.md, "Locking it down": tools
 * are the only doors). It runs as the signed-in piper, through the same services and checks as the
 * screens, so it can reach only their data. A tool either looks something up or proposes a
 * change; none saves anything (the piper confirms a proposal, then Birl's own code makes it).
 */
public interface AssistantTool {

    /** The definition Claude sees: name, description and input schema. */
    Tool definition();

    /**
     * Runs it with Claude's input (already parsed from JSON). What it returns is written back to
     * Claude as JSON. A problem with the input is an IllegalArgumentException, whose message Claude
     * reads and can act on.
     */
    Object run(Map<String, Object> input);
}
