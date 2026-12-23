package io.github.assistantfreedom

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings

object ConfigStore {
    const val PREFS = "assistant_freedom"
    const val TARGET = "target_component"
    const val INTERCEPT = "intercept_enabled"
    const val BLOCK = "block_xiaoai_power"
    const val WAKE = 1
    const val XIAOAI = 2
    private const val BOOT = "restart_required_boot_count"
    private const val REASONS = "restart_required_reasons"

    // Keep the legacy LSPosed preferences separate from the private settings backup.
    @Suppress("DEPRECATION")
    @SuppressLint("WorldReadableFiles")
    fun prefs(context: Context): SharedPreferences {
        val device = context.createDeviceProtectedStorageContext()
        return try {
            device.getSharedPreferences(PREFS, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            device.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
    }

    data class Config(val target: String?, val intercept: Boolean, val block: Boolean) {
        val component get() = target?.let(ComponentName::unflattenFromString)
    }

    fun read(p: SharedPreferences) = Config(
        p.getString(TARGET, null), p.getBoolean(INTERCEPT, false), p.getBoolean(BLOCK, false)
    )

    fun read(context: Context) = read(prefs(context))

    fun boot(context: Context) = Settings.Global.getInt(
        context.contentResolver, Settings.Global.BOOT_COUNT, Int.MIN_VALUE
    )

    fun reasons(context: Context): Int = with(prefs(context)) {
        if (!contains(BOOT) || getInt(BOOT, 0) != boot(context)) 0 else getInt(REASONS, 4)
    }

    fun mark(context: Context, reason: Int) {
        prefs(context).edit().putInt(BOOT, boot(context))
            .putInt(REASONS, reasons(context) or reason).apply()
    }
}
