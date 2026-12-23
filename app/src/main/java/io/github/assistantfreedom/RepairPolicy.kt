package io.github.assistantfreedom

/** Retain null and empty separately for restoring the original SettingsProvider state. */
data class Entries(val shortcut: String?, val assistant: String?, val service: String?)

object RepairPolicy {
    const val ACTION = "launch_google_search"
    enum class Decision { IDLE, READY, RESTORE, USER_CHANGED, NEED_PERMISSION, UNAVAILABLE }

    fun decide(enabled: Boolean, granted: Boolean, expected: String?, stored: Entries,
               baseline: Entries, atBoot: Boolean): Decision {
        if (!enabled) return Decision.IDLE
        if (!granted) return Decision.NEED_PERMISSION
        if (expected.isNullOrBlank()) return Decision.UNAVAILABLE
        if (stored.shortcut != ACTION) return Decision.USER_CHANGED
        val reset = stored.assistant == baseline.assistant && stored.service == baseline.service
        val same = stored.assistant == expected
        if (same && stored.service == expected) return Decision.READY
        if (same && stored.service.isNullOrEmpty()) return Decision.RESTORE
        // Android can rebuild the settings pair from the unchanged role on startup.
        if (atBoot && reset && !baseline.assistant.isNullOrEmpty()) return Decision.RESTORE
        return Decision.USER_CHANGED
    }

    fun validShortcut(value: String) = value.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,95}"))
}

/** Commit only changed keys. Undo a partial write without trampling a concurrent edit. */
class SettingsTransaction(private val read: () -> Entries, private val put: (String, String?) -> Boolean) {
    private val fields = listOf("assistant" to Entries::assistant,
        "voice_interaction_service" to Entries::service)

    fun apply(before: Entries, target: Entries) {
        require(before.shortcut == target.shortcut)
        val attempted = mutableListOf<Pair<String, (Entries) -> String?>>()
        try {
            for ((key, get) in fields) {
                if (get(before) == get(target)) continue
                check(get(read()) == get(before)) { "系统配置已变化，请重试" }
                attempted += key to get
                check(put(key, get(target))) { "系统拒绝写入 $key" }
            }
            check(read() == target) { "系统未保留设置，请检查授权" }
        } catch (e: Exception) {
            for ((key, get) in attempted.asReversed()) {
                runCatching { if (get(read()) == get(target)) put(key, get(before)) }
            }
            throw e
        }
    }
}
