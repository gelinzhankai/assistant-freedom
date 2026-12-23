package io.github.assistantfreedom;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/** Device-protected configuration shared by the UI, provider, and hook clients. */
public final class ConfigStore {
    public static final String PREFS = "assistant_freedom";
    public static final String KEY_TARGET = "target_component";
    public static final String KEY_INTERCEPT_ENABLED = "intercept_enabled";
    public static final String KEY_BLOCK_XIAOAI_POWER = "block_xiaoai_power";
    public static final int RESTART_REASON_WAKE_METHOD = 1;
    public static final int RESTART_REASON_XIAOAI = 1 << 1;
    private static final int RESTART_REASON_LEGACY = 1 << 2;
    private static final String KEY_RESTART_REQUIRED_BOOT_COUNT = "restart_required_boot_count";
    private static final String KEY_RESTART_REQUIRED_REASONS = "restart_required_reasons";

    private ConfigStore() { }

    @SuppressLint("WorldReadableFiles")
    public static SharedPreferences prefs(Context context) {
        Context deviceContext = context.createDeviceProtectedStorageContext();
        try {
            return deviceContext.getSharedPreferences(PREFS, Context.MODE_WORLD_READABLE);
        } catch (SecurityException ignored) {
            return deviceContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
    }

    public static Config read(Context context) {
        SharedPreferences prefs = prefs(context);
        return new Config(
                prefs.getString(KEY_TARGET, null),
                prefs.getBoolean(KEY_INTERCEPT_ENABLED, false),
                prefs.getBoolean(KEY_BLOCK_XIAOAI_POWER, false));
    }

    public static void saveTarget(Context context, ComponentName component) {
        prefs(context).edit().putString(KEY_TARGET, component.flattenToString()).apply();
    }

    public static void clearTarget(Context context) {
        prefs(context).edit().remove(KEY_TARGET).apply();
    }

    /** Keeps the restart notice and its reason across app restarts until the device reboots. */
    public static void markRestartRequired(Context context, int reason) {
        SharedPreferences prefs = prefs(context);
        int currentBoot = currentBootCount(context);
        int markedAtBoot = prefs.getInt(
                KEY_RESTART_REQUIRED_BOOT_COUNT, Integer.MIN_VALUE);
        int reasons = markedAtBoot == currentBoot
                ? prefs.getInt(KEY_RESTART_REQUIRED_REASONS, 0)
                : 0;
        prefs.edit()
                .putInt(KEY_RESTART_REQUIRED_BOOT_COUNT, currentBoot)
                .putInt(KEY_RESTART_REQUIRED_REASONS, reasons | reason)
                .apply();
    }

    public static boolean isRestartRequired(Context context) {
        SharedPreferences prefs = prefs(context);
        if (!prefs.contains(KEY_RESTART_REQUIRED_BOOT_COUNT)) return false;
        int markedAtBoot = prefs.getInt(KEY_RESTART_REQUIRED_BOOT_COUNT, Integer.MIN_VALUE);
        int currentBoot = currentBootCount(context);
        if (markedAtBoot == currentBoot) return true;
        prefs.edit()
                .remove(KEY_RESTART_REQUIRED_BOOT_COUNT)
                .remove(KEY_RESTART_REQUIRED_REASONS)
                .apply();
        return false;
    }

    public static int restartReasons(Context context) {
        if (!isRestartRequired(context)) return 0;
        return prefs(context).getInt(
                KEY_RESTART_REQUIRED_REASONS, RESTART_REASON_LEGACY);
    }

    private static int currentBootCount(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT);
        } catch (Settings.SettingNotFoundException ignored) {
            // The key is present on supported Android versions; this conservative fallback keeps
            // the notice until the next successful read instead of incorrectly hiding it.
            return Integer.MIN_VALUE;
        }
    }

    public static final class Config {
        public final String targetComponent;
        public final boolean interceptEnabled;
        public final boolean blockXiaoaiPower;

        Config(String targetComponent, boolean interceptEnabled, boolean blockXiaoaiPower) {
            this.targetComponent = targetComponent;
            this.interceptEnabled = interceptEnabled;
            this.blockXiaoaiPower = blockXiaoaiPower;
        }

        public ComponentName component() {
            return targetComponent == null ? null : ComponentName.unflattenFromString(targetComponent);
        }
    }
}
