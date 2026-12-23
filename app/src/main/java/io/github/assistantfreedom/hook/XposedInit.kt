package io.github.assistantfreedom.hook

import android.app.AndroidAppHelper
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.assistantfreedom.RoutePolicy
import java.lang.reflect.Method

class XposedInit : IXposedHookLoadPackage {
    @Volatile private var lastRoute = -1000L

    override fun handleLoadPackage(param: XC_LoadPackage.LoadPackageParam) {
        runCatching {
            when (param.packageName) {
                "android" -> installPowerHook(param.classLoader)
                "com.miui.voiceassist" -> installWakePreferenceHook(param.classLoader)
                else -> Unit
            }
        }.onFailure { log("Hook unavailable, keeping original behavior: ${it.javaClass.simpleName}") }
    }

    private fun installPowerHook(loader: ClassLoader) {
        val installed = runCatching {
            val utils = XposedHelpers.findClass("com.miui.server.input.util.ShortCutActionsUtils", loader)
            val entry = utils.getDeclaredMethod("launchVoiceAssistant", String::class.java, Bundle::class.java)
            check(entry.returnType == Boolean::class.javaPrimitiveType)
            hookRoute(entry, true)
        }
        if (installed.isSuccess) {
            log("Xiaomi ShortCutActionsUtils hook installed: launchVoiceAssistant")
            return
        }
        val policy = XposedHelpers.findClass("com.android.server.policy.PhoneWindowManager", loader)
        policy.declaredMethods.filter(HookPolicy::accepts).forEach {
            runCatching { hookRoute(it, false) }.onFailure { error -> log(error.toString()) }
        }
    }

    private fun hookRoute(method: Method, filterKey: Boolean) {
        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (filterKey && !HookPolicy.isXiaomiLongPressPowerShortcut(param.args.firstOrNull())) return
                runCatching {
                    val ctx = XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context ?: return
                    val config = HookConfigClient.read(ctx) ?: return
                    if (!config.intercept) return
                    val target = config.component ?: return
                    if (SystemClock.elapsedRealtime() - lastRoute >= 1000) {
                        if (!showVoice(ctx, target)) {
                            val intent = RoutePolicy.targetIntent(ctx, target) ?: return
                            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        lastRoute = SystemClock.elapsedRealtime()
                    }
                    param.result = if (method.returnType == Void.TYPE) null else true
                }.onFailure { log("Route failed: ${it.javaClass.simpleName}") }
            }
        })
    }

    private fun showVoice(ctx: Context, target: ComponentName): Boolean {
        val desired = RoutePolicy.service(ctx, target) ?: return false
        val resolver = ctx.contentResolver
        val active = Settings.Secure.getString(resolver, "voice_interaction_service")
        if (active?.let(ComponentName::unflattenFromString) == desired) return invokeSession(ctx)
        val value = desired.flattenToString()
        val previous = Settings.Secure.getString(resolver, "assistant")
        if (!Settings.Secure.putString(resolver, "assistant", value)) return false
        if (!runCatching { Settings.Secure.putString(resolver, "voice_interaction_service", value) }
                .getOrDefault(false)) {
            Settings.Secure.putString(resolver, "assistant", previous)
            return false
        }
        return Handler(ctx.mainLooper).postDelayed({
            runCatching {
                if (Settings.Secure.getString(resolver, "voice_interaction_service") == value &&
                    HookConfigClient.read(ctx)?.intercept == true) invokeSession(ctx)
            }
        }, 500L)
    }

    private fun invokeSession(ctx: Context): Boolean = runCatching {
        val utils = XposedHelpers.findClass("com.android.internal.app.AssistUtils", null)
        val callback = XposedHelpers.findClass(
            "com.android.internal.app.IVoiceInteractionSessionShowCallback", null
        )
        val instance = XposedHelpers.newInstance(utils, arrayOf<Class<*>>(Context::class.java), ctx)
        XposedHelpers.callMethod(
            instance, "showSessionForActiveService",
            arrayOf<Class<*>>(Bundle::class.java, Integer.TYPE, callback, IBinder::class.java),
            Bundle(), 0, null, null
        ) == true
    }.getOrElse { log("Session unavailable: ${it.javaClass.simpleName}"); false }

    private fun installWakePreferenceHook(loader: ClassLoader) {
        for (write in listOf(false, true)) {
            val suffix = if (write) "\$EditorImpl" else ""
            val owner = XposedHelpers.findClass("android.app.SharedPreferencesImpl$suffix", loader)
            val method = owner.getDeclaredMethod(if (write) "putBoolean" else "getBoolean",
                String::class.java, java.lang.Boolean.TYPE)
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (param.args[0] == "power_wakeup" &&
                        HookConfigClient.read(AndroidAppHelper.currentApplication())?.block == true) {
                        param.result = if (write) param.thisObject else false
                    }
                }
            })
        }
    }

    private fun log(message: String) = XposedBridge.log("AssistantFreedom: $message")
}
