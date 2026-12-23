package io.github.assistantfreedom

import org.junit.Assert.*
import org.junit.Test

class ModeStateTest {
    @Test fun onlyThreeChoicesAndFirstRunIsNotRepeatedAfterExit() {
        assertEquals(listOf("ADB", "Shizuku", "LSPosed"), WorkMode.entries.map { it.title })
        assertTrue(ModeState(false, false, false, null).firstRun)
        val stopped = ModeState(true, false, false, null)
        assertFalse(stopped.firstRun)
        assertNull(stopped.selected)
    }

    @Test fun upgradesKeepTheirCurrentModeWithoutGuessingTheGrantTool() {
        val legacy = ModeState(false, true, false, null)
        assertFalse(legacy.firstRun)
        assertNull(legacy.selected)
        assertEquals("免 Root", legacy.currentTitle)
        val hook = ModeState(false, false, true, null)
        assertFalse(hook.firstRun)
        assertEquals(WorkMode.LSPOSED, hook.selected)
    }

    @Test fun draftDoesNotReplaceActiveHookUntilActivation() {
        for (channel in listOf(WorkMode.ADB, WorkMode.SHIZUKU)) {
            val draft = ModeState(true, false, true, channel)
            assertTrue(draft.configuring)
            assertEquals(channel, draft.selected)
            assertEquals("LSPosed", draft.currentTitle)
            val active = ModeState(true, true, false, channel)
            assertFalse(active.configuring)
            assertEquals(channel.title, active.currentTitle)
        }
    }
}
