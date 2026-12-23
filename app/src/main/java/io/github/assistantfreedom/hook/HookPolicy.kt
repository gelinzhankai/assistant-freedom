package io.github.assistantfreedom.hook

import java.lang.reflect.Method
import java.lang.reflect.Modifier

object HookPolicy {
    private val names = setOf(
        "launchAssistAction", "launchAssistantAction", "launchVoiceAssist", "launchVoiceAssistant",
        "launchVoiceAssistWithWakeLock", "launchSuperXiaoAi", "launchXiaoAiOnPowerLong",
        "launchXiaoAiByLongPressPower", "launchAiKey"
    )

    @JvmStatic fun isAllowedName(name: String?) = name in names
    @JvmStatic fun isXiaomiLongPressPowerShortcut(shortcut: Any?) = shortcut == "long_press_power_key"

    fun accepts(method: Method) = !Modifier.isStatic(method.modifiers) && isAllowedName(method.name) &&
        (method.returnType == Void.TYPE || method.returnType == Boolean::class.javaPrimitiveType)
}
