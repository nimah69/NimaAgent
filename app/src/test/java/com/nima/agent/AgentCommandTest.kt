package com.nima.agent

import org.junit.Assert.*
import org.junit.Test

class AgentCommandTest {
    @Test fun parsesOnlyValidCommandJson() {
        val command = AgentCommand.parse("""{"action":"click","target":"e4"}""")
        assertNotNull(command)
        assertEquals("click", command?.action)
        assertEquals("e4", command?.get("target"))
    }

    @Test fun rejectsTextAroundJsonAndUnknownActions() {
        assertNull(AgentCommand.parse("""Here: {"action":"done","message":"ok"}"""))
        assertNull(AgentCommand.parse("""{"action":"shell","command":"id"}"""))
        assertNull(AgentCommand.parse("""{"action":"click","target":"e1"} trailing"""))
    }

    @Test fun rejectsDuplicateAndUnexpectedKeys() {
        assertNull(AgentCommand.parse("""{"action":"done","action":"click","message":"x"}"""))
        assertNull(AgentCommand.parse("""{"action":"done","message":"x","extra":"y"}"""))
    }

    @Test fun recognizesSensitiveActions() {
        assertTrue(AgentSafety.requiresConfirmation(AgentCommand.parse("""{"action":"click","target":"ارسال پیام"}""")!!))
        assertTrue(AgentSafety.requiresConfirmation(AgentCommand.parse("""{"action":"click","target":"Pay now"}""")!!))
        assertTrue(AgentSafety.requiresConfirmation(AgentCommand.parse("""{"action":"click","target":"Turn Wi-Fi off"}""")!!))
        assertFalse(AgentSafety.requiresConfirmation(AgentCommand.parse("""{"action":"click","target":"e12"}""")!!))
    }
}
