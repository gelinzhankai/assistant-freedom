package io.github.assistantfreedom.hook;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.pm.ResolveInfo;
import android.app.AndroidAppHelper;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.assistantfreedom.RoutePolicy;

/** Legacy Xposed API entry point. Hooks are intentionally constrained to exact names/signatures. */
public final class XposedInit implements IXposedHookLoadPackage {
    private static final String TAG = "AssistantFreedom";
    private static final String ANDROID_PACKAGE = "android";
    private static final String XIAOAI_PACKAGE = "com.miui.voiceassist";
    private static final String POWER_WAKEUP_KEY = "power_wakeup";
    private static final long DUPLICATE_ROUTE_WINDOW_MS = 1_000L;
    private static long lastSuccessfulRouteAt;
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (ANDROID_PACKAGE.equals(lpparam.packageName)) {
            installSystemServerHooks(lpparam.classLoader);
        } else if (XIAOAI_PACKAGE.equals(lpparam.packageName)) {
            installXiaoaiSettingsHooks(lpparam.classLoader);
        }
    }

    private void installSystemServerHooks(ClassLoader loader) {
        // Prefer Xiaomi's exact, argument-filtered shortcut entry. The broader AOSP launcher
        // methods can also be reached from Home/back/stem gestures on vendor builds.
        if (!installXiaomiPowerAssistantHook(loader)) {
            installPhoneWindowManagerHooks(loader);
        }
    }

    private void installPhoneWindowManagerHooks(ClassLoader loader) {
        try {
            Class<?> pwm = XposedHelpers.findClassIfExists(
                    "com.android.server.policy.PhoneWindowManager", loader);
            if (pwm == null) {
                log("PhoneWindowManager not found; no system_server hook installed");
                return;
            }
            int count = 0;
            for (Method method : pwm.getDeclaredMethods()) {
                if (!HookPolicy.shouldHookPowerAssistantMethod(method)) continue;
                try {
                    XposedBridge.hookMethod(method, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            if (routeTarget(getPolicyContext(param.thisObject), method.getName())) {
                                param.setResult(method.getReturnType() == Boolean.TYPE
                                        ? Boolean.TRUE : null);
                            }
                        }
                    });
                    count++;
                } catch (Throwable error) {
                    log("Unable to hook " + method.getName() + ": "
                            + error.getClass().getSimpleName());
                }
            }
            log("PhoneWindowManager hooks installed: " + count);
        } catch (Throwable error) {
            log("system_server hook setup failed; original logic allowed: "
                    + error.getClass().getSimpleName());
        }
    }

    private boolean installXiaomiPowerAssistantHook(ClassLoader loader) {
        try {
            Class<?> shortcutActions = XposedHelpers.findClassIfExists(
                    "com.miui.server.input.util.ShortCutActionsUtils", loader);
            if (shortcutActions == null) {
                log("Xiaomi ShortCutActionsUtils not found; hook skipped");
                return false;
            }
            Method launchVoiceAssistant = shortcutActions.getDeclaredMethod(
                    "launchVoiceAssistant", String.class, Bundle.class);
            if (launchVoiceAssistant.getReturnType() != Boolean.TYPE) {
                log("Xiaomi launchVoiceAssistant signature mismatch; hook skipped");
                return false;
            }
            XposedBridge.hookMethod(launchVoiceAssistant, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length < 1
                            || !HookPolicy.isXiaomiLongPressPowerShortcut(param.args[0])) return;
                    if (routeTarget(getPolicyContext(param.thisObject),
                            "Xiaomi launchVoiceAssistant")) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
            log("Xiaomi ShortCutActionsUtils hook installed: launchVoiceAssistant");
            return true;
        } catch (Throwable error) {
            log("Xiaomi launchVoiceAssistant hook unavailable; skipped: "
                    + error.getClass().getSimpleName());
            return false;
        }
    }

    private Context getPolicyContext(Object phoneWindowManager) {
        try {
            Object context = XposedHelpers.getObjectField(phoneWindowManager, "mContext");
            return context instanceof Context ? (Context) context : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean routeTarget(Context context, String source) {
        try {
            if (context == null) return false;
            HookConfigClient.Snapshot config = HookConfigClient.read(context);
            if (!config.enabled) return false;
            if (wasRecentlyRouted()) {
                log(source + " duplicate trigger suppressed");
                return true;
            }
            ComponentName selected = config.component();
            if (showActiveVoiceInteractionSession(context, selected)) {
                markRouteSuccessful();
                log(source + " routed through system voice interaction service: "
                        + selected.getPackageName());
                return true;
            }
            Intent intent = RoutePolicy.targetIntent(context, selected);
            if (intent == null) return false;
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!openTargetActivity(context, intent)) return false;
            markRouteSuccessful();
            ComponentName component = intent.getComponent();
            log(source + " routed to " + (component == null
                    ? intent.toString() : component.flattenToShortString()));
            return true;
        } catch (Throwable error) {
            log(source + " callback failed; original logic allowed: "
                    + error.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Starts a real VoiceInteractionSession when the selected application owns the active
     * VoiceInteractionService. Starting an ACTION_ASSIST proxy activity is not equivalent: on
     * HyperOS it can be a no-display trampoline that immediately finishes without a session.
     */
    private boolean showActiveVoiceInteractionSession(Context context, ComponentName selected) {
        if (selected == null) return false;
        ComponentName desired = findVoiceInteractionService(context, selected);
        ComponentName active = readSecureComponent(context, "voice_interaction_service");
        if (desired != null && desired.equals(active)) {
            return invokeVoiceInteractionSession(context);
        }

        if (desired == null) return false;
        try {
            String flattened = desired.flattenToString();
            if (!Settings.Secure.putString(
                    context.getContentResolver(), "assistant", flattened)) return false;
            if (!Settings.Secure.putString(
                    context.getContentResolver(), "voice_interaction_service", flattened)) {
                return false;
            }
            Handler handler = new Handler(context.getMainLooper());
            boolean scheduled = handler.postDelayed(() -> {
                boolean shown = invokeVoiceInteractionSession(context);
                log("Activated voice interaction service " + desired.flattenToShortString()
                        + "; delayed session " + (shown ? "shown" : "failed"));
            }, 500L);
            if (scheduled) {
                log("Switching voice interaction service: "
                        + desired.flattenToShortString());
            }
            return scheduled;
        } catch (Throwable error) {
            log("Unable to switch voice interaction service: "
                    + error.getClass().getSimpleName());
            return false;
        }
    }

    private ComponentName findVoiceInteractionService(
            Context context, ComponentName selected) {
        String servicePackage = RoutePolicy.GEMINI_PACKAGE.equals(selected.getPackageName())
                ? RoutePolicy.GOOGLE_APP_PACKAGE
                : selected.getPackageName();
        try {
            Intent query = new Intent("android.service.voice.VoiceInteractionService")
                    .setPackage(servicePackage);
            List<ResolveInfo> services = context.getPackageManager().queryIntentServices(
                    query, PackageManager.MATCH_DISABLED_COMPONENTS);
            for (ResolveInfo info : services) {
                if (info.serviceInfo == null || !info.serviceInfo.enabled) continue;
                ComponentName component = new ComponentName(
                        info.serviceInfo.packageName, info.serviceInfo.name);
                if (isVoiceInteractionService(context, component)) return component;
            }
        } catch (Throwable error) {
            log("Unable to resolve voice interaction service for " + servicePackage + ": "
                    + error.getClass().getSimpleName());
        }
        return null;
    }

    private ComponentName readSecureComponent(Context context, String key) {
        String value = Settings.Secure.getString(context.getContentResolver(), key);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    private boolean isVoiceInteractionService(Context context, ComponentName component) {
        try {
            ServiceInfo service = context.getPackageManager().getServiceInfo(component, 0);
            return "android.permission.BIND_VOICE_INTERACTION".equals(service.permission);
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    private boolean invokeVoiceInteractionSession(Context context) {
        try {
            Class<?> assistUtilsClass = XposedHelpers.findClass(
                    "com.android.internal.app.AssistUtils", null);
            Class<?> showCallbackClass = XposedHelpers.findClass(
                    "com.android.internal.app.IVoiceInteractionSessionShowCallback", null);
            Object assistUtils = XposedHelpers.newInstance(
                    assistUtilsClass,
                    new Class<?>[]{Context.class},
                    context);
            Object shown = XposedHelpers.callMethod(
                    assistUtils,
                    "showSessionForActiveService",
                    new Class<?>[]{Bundle.class, int.class, showCallbackClass, IBinder.class},
                    new Bundle(),
                    0,
                    null,
                    null);
            return Boolean.TRUE.equals(shown);
        } catch (Throwable error) {
            log("Unable to show active voice interaction session: "
                    + error.getClass().getSimpleName());
            return false;
        }
    }

    private static synchronized boolean wasRecentlyRouted() {
        return SystemClock.elapsedRealtime() - lastSuccessfulRouteAt
                < DUPLICATE_ROUTE_WINDOW_MS;
    }

    private static synchronized void markRouteSuccessful() {
        lastSuccessfulRouteAt = SystemClock.elapsedRealtime();
    }

    private boolean openTargetActivity(Context context, Intent intent) {
        try {
            context.startActivity(intent);
            return true;
        } catch (Throwable error) {
            log("Unable to open target assistant: " + error.getClass().getSimpleName());
            return false;
        }
    }

    private void installXiaoaiSettingsHooks(ClassLoader loader) {
        try {
            Class<?> prefs = XposedHelpers.findClass("android.app.SharedPreferencesImpl", loader);
            Method getBoolean = prefs.getDeclaredMethod("getBoolean", String.class, boolean.class);
            XposedBridge.hookMethod(getBoolean, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (POWER_WAKEUP_KEY.equals(param.args[0])
                            && HookConfigClient.read(AndroidAppHelper.currentApplication()).blockXiaoaiPower) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
            Class<?> editor = XposedHelpers.findClass("android.app.SharedPreferencesImpl$EditorImpl", loader);
            Method putBoolean = editor.getDeclaredMethod("putBoolean", String.class, boolean.class);
            XposedBridge.hookMethod(putBoolean, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (POWER_WAKEUP_KEY.equals(param.args[0])
                            && HookConfigClient.read(AndroidAppHelper.currentApplication()).blockXiaoaiPower) {
                        // Returning this editor preserves fluent callers while dropping the specific write.
                        param.setResult(param.thisObject);
                    }
                }
            });
        } catch (Throwable ignored) {
            log("SharedPreferencesImpl power_wakeup hooks unavailable; skipped");
        }
    }

    private static void log(String message) {
        XposedBridge.log(TAG + ": " + message);
    }
}
