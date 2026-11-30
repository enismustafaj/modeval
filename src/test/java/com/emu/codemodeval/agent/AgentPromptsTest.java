package com.emu.codemodeval.agent;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.emu.codemodeval.agent.codemod.CodemodAgent;
import com.emu.codemodeval.agent.setup.SetupAgent;
import org.junit.jupiter.api.Test;

class AgentPromptsTest {

    /** The system prompts are formatted when the class loads; a bad placeholder fails here instead of in a job. */
    @Test
    void systemPromptsFormat() {
        assertDoesNotThrow(() -> new SetupAgent(null));
        assertDoesNotThrow(() -> new CodemodAgent(null));
    }
}
