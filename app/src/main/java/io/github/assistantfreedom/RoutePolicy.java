package io.github.assistantfreedom;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Conservative routing policy: this app and Xiaomi assistant apps are never targets. */
public final class RoutePolicy {
    public static final String GEMINI_PACKAGE = "com.google.android.apps.bard";
    public static final String GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox";
    public static final Set<String> XIAOAI_PACKAGES = new HashSet<>(Arrays.asList(
            "com.miui.voiceassist",
            "com.xiaomi.voiceassistant",
            "com.miui.personalassistant"));

    private RoutePolicy() { }

    public static boolean isAllowedComponent(ComponentName component) {
        return component != null && isAllowedPackage(component.getPackageName());
    }

    /** Pure helper retained separately so local JVM tests do not touch Android framework stubs. */
    public static boolean isAllowedPackage(String packageName) {
        return packageName != null
                && !"io.github.assistantfreedom".equals(packageName)
                && !XIAOAI_PACKAGES.contains(packageName);
    }

    public static boolean targetExists(Context context, ComponentName component) {
        if (!isAllowedComponent(component)) return false;
        try {
            return context.getPackageManager().getActivityInfo(component, 0).enabled;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        }
    }

    public static Intent targetIntent(Context context, ComponentName component) {
        if (!targetExists(context, component)) return null;
        PackageManager pm = context.getPackageManager();
        Intent assist = new Intent(Intent.ACTION_ASSIST).setPackage(component.getPackageName());
        ResolveInfo assistHandler = pm.resolveActivity(assist, PackageManager.MATCH_DEFAULT_ONLY);
        if (assistHandler != null && assistHandler.activityInfo != null) {
            ComponentName resolved = new ComponentName(
                    assistHandler.activityInfo.packageName, assistHandler.activityInfo.name);
            if (isAllowedComponent(resolved)) return assist.setComponent(resolved);
        }

        Intent launcher = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component);
        if (pm.resolveActivity(launcher, PackageManager.MATCH_DEFAULT_ONLY) == null) {
            launcher = pm.getLaunchIntentForPackage(component.getPackageName());
        }
        if (launcher == null) return null;
        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return launcher;
    }
}
