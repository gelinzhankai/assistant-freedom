package io.github.assistantfreedom

import io.github.assistantfreedom.RepairPolicy.Decision
import org.junit.Assert.*
import org.junit.Test

class RepairPolicyTest {
    private val before = Entries("launch_voice_assistant", "router/.Assist", "")
    private val expected = "chat/.Voice"
    private val ready = Entries(RepairPolicy.ACTION, expected, expected)

    private fun decide(current: Entries, boot: Boolean = true) =
        RepairPolicy.decide(true, true, expected, current, before, boot)

    @Test fun skipsDisabledOrMissingGrantOrService() {
        assertEquals(Decision.IDLE, RepairPolicy.decide(false, true, expected, ready, before, true))
        assertEquals(Decision.NEED_PERMISSION, RepairPolicy.decide(true, false, expected, ready, before, true))
        assertEquals(Decision.UNAVAILABLE, RepairPolicy.decide(true, true, null, ready, before, true))
    }

    @Test fun handlesBothObservedBootStates() {
        assertEquals(Decision.RESTORE, decide(ready.copy(service = "")))
        assertEquals(Decision.RESTORE, decide(ready.copy(service = null)))
        assertEquals(Decision.RESTORE, decide(before.copy(shortcut = RepairPolicy.ACTION)))
        assertEquals(Decision.READY, decide(ready))
    }

    @Test fun preservesExternalChanges() {
        assertEquals(Decision.USER_CHANGED, decide(ready.copy(service = "other/Voice")))
        assertEquals(Decision.USER_CHANGED, decide(ready.copy(assistant = null, service = "")))
        assertEquals(Decision.USER_CHANGED, decide(ready.copy(shortcut = "none")))
        assertEquals(Decision.USER_CHANGED, decide(before.copy(shortcut = RepairPolicy.ACTION), false))
    }

    @Test fun rollbackRestoresNullAndEmptyExactly() {
        val initial = before.copy(assistant = null, shortcut = RepairPolicy.ACTION)
        var actual = initial
        val transaction = SettingsTransaction({ actual }) { key, value ->
            when (key) {
                "assistant" -> actual = actual.copy(assistant = value)
                "voice_interaction_service" -> {
                    actual = actual.copy(service = value)
                    if (value == expected) throw SecurityException()
                }
                else -> throw SecurityException()
            }
            true
        }
        assertThrows(SecurityException::class.java) { transaction.apply(initial, ready) }
        assertEquals(initial, actual)
    }

    @Test fun shortcutArgumentsAreSingleTokens() {
        assertTrue(RepairPolicy.validShortcut("launch_voice_assistant"))
        for (bad in listOf("", "key extra", "--user", "key;cmd", "a\nb", "a|b", "a".repeat(97))) {
            assertFalse(RepairPolicy.validShortcut(bad))
        }
    }

    @Test fun serviceOnlyRepairDoesNotWriteOtherKeys() {
        var now = ready.copy(service = "")
        val tx = SettingsTransaction({ now }) { key, value ->
            assertEquals("voice_interaction_service", key)
            now = now.copy(service = value)
            true
        }
        tx.apply(now, ready)
        assertEquals(ready, now)
    }

    @Test fun googleIsOnlyUsedForGemini() {
        assertEquals(RoutePolicy.GOOGLE, RoutePolicy.voiceHost(RoutePolicy.GEMINI))
        assertEquals("com.openai.chatgpt", RoutePolicy.voiceHost("com.openai.chatgpt"))
    }
}
