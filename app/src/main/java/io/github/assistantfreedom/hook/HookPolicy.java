package io.github.assistantfreedom.hook;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Exact, testable allowlist for framework methods this module may intercept. */
public final class HookPolicy {
    private static final String XIAOMI_LONG_PRESS_POWER_KEY = "long_press_power_key";
    private static final Set<String> ALLOWED_NAMES = new HashSet<>(Arrays.asList(
            "launchAssistAction",
            "launchAssistantAction",
            "launchVoiceAssist",
            "launchVoiceAssistant",
            "launchVoiceAssistWithWakeLock",
            "launchSuperXiaoAi",
            "launchXiaoAiOnPowerLong",
            "launchXiaoAiByLongPressPower",
            "launchAiKey"));

    private HookPolicy() { }

    public static boolean shouldHookPowerAssistantMethod(Method method) {
        if (method == null || Modifier.isStatic(method.getModifiers())) return false;
        Class<?> returnType = method.getReturnType();
        return ALLOWED_NAMES.contains(method.getName())
                && (returnType == Void.TYPE || returnType == Boolean.TYPE);
    }

    public static boolean isAllowedName(String name) {
        return ALLOWED_NAMES.contains(name);
    }

    public static boolean isXiaomiLongPressPowerShortcut(Object shortcut) {
        return XIAOMI_LONG_PRESS_POWER_KEY.equals(shortcut);
    }
}
