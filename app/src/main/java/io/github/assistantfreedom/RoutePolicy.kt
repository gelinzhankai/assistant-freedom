package io.github.assistantfreedom

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.voice.VoiceInteractionService

object RoutePolicy {
    const val GEMINI = "com.google.android.apps.bard"
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    private val excluded = setOf("io.github.assistantfreedom", "com.miui.voiceassist",
        "com.xiaomi.voiceassistant", "com.miui.personalassistant")

    @JvmStatic fun isAllowedPackage(pkg: String?) = !pkg.isNullOrBlank() && pkg !in excluded

    fun voiceHost(pkg: String) = if (pkg == GEMINI) GOOGLE else pkg

    fun valid(context: Context, selected: ComponentName): Boolean {
        if (!isAllowedPackage(selected.packageName)) return false
        return try {
            val info = context.packageManager.getActivityInfo(selected, 0)
            info.enabled && info.exported && info.applicationInfo.enabled
        } catch (_: PackageManager.NameNotFoundException) { false }
    }

    fun service(context: Context, selected: ComponentName): ComponentName? {
        if (!valid(context, selected)) return null
        val host = voiceHost(selected.packageName)
        val query = Intent(VoiceInteractionService.SERVICE_INTERFACE).setPackage(host)
        val info = context.packageManager.queryIntentServices(query, 0)
            .mapNotNull { it.serviceInfo }.firstOrNull {
                it.packageName == host && it.enabled && it.exported && it.applicationInfo.enabled &&
                    it.permission == "android.permission.BIND_VOICE_INTERACTION"
            } ?: return null
        return ComponentName(host, info.name)
    }

    fun targetIntent(context: Context, selected: ComponentName): Intent? {
        if (!valid(context, selected)) return null
        val pm = context.packageManager
        val assist = Intent(Intent.ACTION_ASSIST).setPackage(selected.packageName)
        val activity = pm.resolveActivity(assist, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        if (activity?.packageName == selected.packageName && activity.exported) {
            return assist.setClassName(activity.packageName, activity.name)
        }
        return pm.getLaunchIntentForPackage(selected.packageName)
    }
}
