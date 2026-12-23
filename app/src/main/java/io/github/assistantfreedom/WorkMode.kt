package io.github.assistantfreedom

import android.content.ComponentName
import android.content.Context

enum class WorkMode(val title: String, val detail: String, val icon: Int) {
    ADB("ADB", "在电脑上执行一次命令，激活后即可断开连接。", R.drawable.ic_terminal),
    SHIZUKU("Shizuku", "在手机上授权，激活后无需保持 Shizuku 运行。", R.drawable.ic_power),
    LSPOSED("LSPosed", "通过模块转发长按电源键操作，需启用模块并重启。", R.drawable.ic_layers)
}

/** ADB and Shizuku provision the same service. Only the preferred setup path is UI state. */
class ModeState(chosen: Boolean, enabled: Boolean, val intercept: Boolean, channel: WorkMode?) {
    val firstRun = !chosen && !enabled && !intercept
    val configuring = !enabled && channel != null
    val selected = channel ?: WorkMode.LSPOSED.takeIf { !enabled && intercept }
    // v0.3 did not record which tool granted access.
    val currentTitle = when {
        enabled -> channel?.title ?: "免 Root"
        intercept -> WorkMode.LSPOSED.title
        else -> "未接管"
    }
}

class ModeSelection(context: Context, private val rootless: Rootless) {
    private val prefs = context.getSharedPreferences("mode_selection", Context.MODE_PRIVATE)
    private val config = ConfigStore.prefs(context)
    val state get() = ModeState(prefs.getBoolean("chosen", false), rootless.enabled,
        ConfigStore.read(config).intercept, prefs.getString("channel", null)?.let(WorkMode::valueOf))
    val target: ComponentName? get() {
        if (state.configuring) {
            prefs.getString("draft", null)?.let(ComponentName::unflattenFromString)?.let { return it }
        }
        return ConfigStore.read(config).component
    }

    fun chooseChannel(next: WorkMode) {
        require(next != WorkMode.LSPOSED)
        prefs.edit().putBoolean("chosen", true).putString("channel", next.name).apply()
    }

    // Never change the target used by a running hook while preparing a new service.
    fun stage(target: ComponentName) {
        prefs.edit().putString("draft", target.flattenToString()).apply()
    }

    fun complete() {
        val edit = prefs.edit().putBoolean("chosen", true).remove("draft")
        if (!rootless.enabled) edit.remove("channel")
        edit.apply()
    }
}
