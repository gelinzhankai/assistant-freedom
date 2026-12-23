package io.github.assistantfreedom.hook

import android.content.Context
import de.robv.android.xposed.XSharedPreferences
import io.github.assistantfreedom.ConfigProvider
import io.github.assistantfreedom.ConfigStore

internal object HookConfigClient {
    fun read(context: Context?): ConfigStore.Config? {
        context ?: return null
        val bundle = runCatching {
            context.contentResolver.call(ConfigProvider.URI, ConfigProvider.GET, null, null)
        }.getOrNull()
        if (bundle != null) return ConfigStore.Config(
            bundle.getString(ConfigStore.TARGET), bundle.getBoolean(ConfigStore.INTERCEPT),
            bundle.getBoolean(ConfigStore.BLOCK)
        )
        return runCatching {
            val prefs = XSharedPreferences("io.github.assistantfreedom", ConfigStore.PREFS)
            prefs.reload()
            ConfigStore.read(prefs)
        }.getOrNull()
    }
}
