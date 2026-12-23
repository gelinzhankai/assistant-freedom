package io.github.assistantfreedom

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import io.github.assistantfreedom.RepairPolicy.Decision
import java.util.concurrent.Executors

/** Serialized with boot repair so a foreground selection always wins. */
class Rootless(private val ctx: Context) {
    companion object {
        private const val POWER = "long_press_power_key"
        private const val ASSISTANT = "assistant"
        private const val VOICE = "voice_interaction_service"
        private const val MODE = "provisioned"
        private const val LAST = "last_service"
        private const val REPAIRED = "checked_at_boot"
        const val GRANT = "adb shell pm grant --user 0 io.github.assistantfreedom android.permission.WRITE_SECURE_SETTINGS"
        const val SET_POWER = "adb shell settings --user 0 put system long_press_power_key "
        val worker = Executors.newSingleThreadExecutor()
    }

    private val prefs = ctx.getSharedPreferences("rootless_settings", Context.MODE_PRIVATE)
    private val resolver = ctx.contentResolver
    val enabled get() = prefs.getBoolean(MODE, false)
    val power get() = Settings.System.getString(resolver, POWER)
    val prepared get() = granted && power == RepairPolicy.ACTION
    val restoreKey get() = prefs.getString(POWER, null)?.takeIf {
        power == RepairPolicy.ACTION && it != RepairPolicy.ACTION && RepairPolicy.validShortcut(it)
    }

    // The OEM System key requires shell privileges even with WRITE_SECURE_SETTINGS.
    // Save its value before showing the commands or calling Shizuku.
    fun rememberKey() {
        val old = power ?: error("未检测到 HyperOS 电源键设置")
        check(RepairPolicy.validShortcut(old)) { "无法安全备份当前快捷键" }
        if (!enabled && old != RepairPolicy.ACTION) {
            check(prefs.edit().putString(POWER, old).commit()) { "保存原快捷键失败" }
        }
    }
    val granted get() = ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED

    private val baseline get() = Entries(
        prefs.getString(POWER, null), prefs.getString(ASSISTANT, null), prefs.getString(VOICE, null)
    )
    private fun read() = Entries(
        Settings.System.getString(resolver, POWER),
        Settings.Secure.getString(resolver, ASSISTANT),
        Settings.Secure.getString(resolver, VOICE)
    )

    private val transaction = SettingsTransaction(::read) { key, value ->
        Settings.Secure.putString(resolver, key, value)
    }

    private fun requireAccess() {
        check(ctx.getSystemService(UserManager::class.java).isSystemUser) { "仅支持手机主用户" }
        check(granted) { "请先完成 ADB 或 Shizuku 授权" }
    }

    fun activate(target: ComponentName) {
        requireAccess()
        val service = RoutePolicy.service(ctx, target)?.flattenToString()
            ?: error("此应用未提供可用的语音服务")
        val before = read()
        check(before.shortcut == RepairPolicy.ACTION) { "请先用 ADB 或 Shizuku 配置电源键" }
        if (!enabled) {
            check(prefs.edit().putString(ASSISTANT, before.assistant)
                .putString(VOICE, before.service).commit()) { "无法保存原设置" }
        }
        val requested = before.copy(assistant = service, service = service)
        transaction.apply(before, requested)
        try {
            check(prefs.edit().putBoolean(MODE, true).putString(LAST, service)
                .putInt(REPAIRED, ConfigStore.boot(ctx)).commit())
            check(ConfigStore.prefs(ctx).edit().putString(ConfigStore.TARGET, target.flattenToString())
                .putBoolean(ConfigStore.INTERCEPT, false).commit())
        } catch (e: Exception) {
            transaction.apply(requested, before)
            throw e
        }
    }

    fun leave(intercept: Boolean) {
        if (enabled) {
            requireAccess()
            val now = read()
            val ours = prefs.getString(LAST, null)
            val restoreVoice = now.assistant == ours && (now.service.isNullOrEmpty() || now.service == ours)
            val old = baseline
            check(restoreKey == null) { "请先还原电源键" }
            transaction.apply(now, Entries(
                now.shortcut,
                if (restoreVoice) old.assistant else now.assistant,
                if (restoreVoice) old.service else now.service
            ))
            check(prefs.edit().clear().commit())
        }
        ConfigStore.prefs(ctx).edit().putBoolean(ConfigStore.INTERCEPT, intercept).apply()
    }

    fun checkAndRepair(): Decision {
        if (!enabled) return Decision.IDLE
        if (!granted) return Decision.NEED_PERMISSION
        requireAccess()
        val selected = ConfigStore.read(ctx).component ?: return Decision.UNAVAILABLE
        val expected = RoutePolicy.service(ctx, selected)?.flattenToString() ?: return Decision.UNAVAILABLE
        if (expected != prefs.getString(LAST, null)) return Decision.UNAVAILABLE
        val boot = ConfigStore.boot(ctx)
        val newBoot = prefs.getInt(REPAIRED, -1) != boot
        val now = read()
        val decision = RepairPolicy.decide(true, true, expected, now, baseline, newBoot)
        if (decision == Decision.RESTORE) transaction.apply(now, now.copy(assistant = expected, service = expected))
        if (newBoot) prefs.edit().putInt(REPAIRED, boot).apply()
        return decision
    }
}

class RepairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val ctx = context.applicationContext
        if (!ctx.getSystemService(UserManager::class.java).isUserUnlocked) return
        val pending = goAsync()
        Rootless.worker.execute {
            try {
                Log.i("AFRepair", "${intent.action} ${Rootless(ctx).checkAndRepair()}")
            } catch (e: Exception) {
                Log.w("AFRepair", "Repair failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
