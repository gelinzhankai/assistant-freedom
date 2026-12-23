package io.github.assistantfreedom

import android.app.Instrumentation
import android.os.Bundle
import android.provider.Settings

/** Installed separately for developer tests. Never included in the distributed APK. */
class DeviceChecks : Instrumentation() {
    private lateinit var args: Bundle

    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        args = arguments
        start()
    }

    override fun onStart() {
        val result = Bundle()
        val ctx = targetContext
        val r = ctx.contentResolver
        runCatching {
            val c = ConfigStore.read(ctx)
            result.putString("selection", c.toString())
            result.putString("service", c.component?.let { RoutePolicy.service(ctx, it) }.toString())
            fun probe(key: String, get: () -> String?, put: (String) -> Boolean) {
                result.putString(key, runCatching {
                    val old = get()
                    "read=$old write=" + (old != null && put(old))
                }.getOrElse { it.toString() })
            }
            if (args.getString("action") == "probe") {
                probe("power", { Settings.System.getString(r, "long_press_power_key") },
                    { Settings.System.putString(r, "long_press_power_key", it) })
                for (key in listOf("assistant", "voice_interaction_service")) {
                    probe(key, { Settings.Secure.getString(r, key) }, { Settings.Secure.putString(r, key, it) })
                }
            }
        }.onFailure { result.putString("failure", it.stackTraceToString().take(1300)) }
        finish(if (result.containsKey("failure")) 1 else -1, result)
    }
}
