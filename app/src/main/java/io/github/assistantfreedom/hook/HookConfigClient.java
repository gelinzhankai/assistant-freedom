package io.github.assistantfreedom.hook;

import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;

import java.util.Map;

import de.robv.android.xposed.XSharedPreferences;
import io.github.assistantfreedom.ConfigProvider;
import io.github.assistantfreedom.ConfigStore;

/** Provider-backed cache: every hook invocation refreshes it, with last known-good fallback. */
final class HookConfigClient {
    private static volatile Snapshot cached = new Snapshot(null, false, false);

    private HookConfigClient() { }

    static Snapshot read(Context context) {
        if (context == null) return safe();
        try {
            Bundle result = context.getContentResolver().call(
                    ConfigProvider.URI, ConfigProvider.METHOD_GET_CONFIG, null, null);
            if (result != null) {
                cached = new Snapshot(
                        result.getString(ConfigStore.KEY_TARGET),
                        result.getBoolean(ConfigStore.KEY_INTERCEPT_ENABLED, false),
                        result.getBoolean(ConfigStore.KEY_BLOCK_XIAOAI_POWER, false));
            }
            return cached;
        } catch (RuntimeException ignored) {
            // Xiaomi package visibility can prevent resolving our provider. Try XSharedPreferences.
            return readSharedPrefsFallback();
        }
    }

    private static Snapshot readSharedPrefsFallback() {
        try {
            XSharedPreferences prefs = new XSharedPreferences("io.github.assistantfreedom", ConfigStore.PREFS);
            prefs.reload();
            Map<String, ?> all = prefs.getAll();
            if (all.isEmpty()) return safe();
            cached = new Snapshot(
                    prefs.getString(ConfigStore.KEY_TARGET, null),
                    prefs.getBoolean(ConfigStore.KEY_INTERCEPT_ENABLED, false),
                    prefs.getBoolean(ConfigStore.KEY_BLOCK_XIAOAI_POWER, false));
            return cached;
        } catch (RuntimeException ignored) {
            return safe();
        }
    }

    private static Snapshot safe() {
        cached = new Snapshot(null, false, false);
        return cached;
    }

    static final class Snapshot {
        final String target;
        final boolean enabled;
        final boolean blockXiaoaiPower;

        Snapshot(String target, boolean enabled, boolean blockXiaoaiPower) {
            this.target = target;
            this.enabled = enabled;
            this.blockXiaoaiPower = blockXiaoaiPower;
        }

        ComponentName component() {
            return target == null ? null : ComponentName.unflattenFromString(target);
        }
    }
}
