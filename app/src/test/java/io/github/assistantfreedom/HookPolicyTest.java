package io.github.assistantfreedom;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.assistantfreedom.hook.HookPolicy;

public class HookPolicyTest {
    @Test public void rejectsOwnActivity() {
        assertFalse(RoutePolicy.isAllowedPackage("io.github.assistantfreedom"));
    }

    @Test public void rejectsXiaoaiPackages() {
        assertFalse(RoutePolicy.isAllowedPackage("com.miui.voiceassist"));
        assertFalse(RoutePolicy.isAllowedPackage("com.xiaomi.voiceassistant"));
    }

    @Test public void acceptsThirdPartyAssistant() {
        assertTrue(RoutePolicy.isAllowedPackage("com.openai.chatgpt"));
    }

    @Test public void frameworkHookAllowlistIsExact() {
        assertTrue(HookPolicy.isAllowedName("launchAssistAction"));
        assertTrue(HookPolicy.isAllowedName("launchSuperXiaoAi"));
        assertFalse(HookPolicy.isAllowedName("powerLongPress"));
        assertFalse(HookPolicy.isAllowedName("interceptPowerKeyDown"));
        assertFalse(HookPolicy.isAllowedName("unrelatedAssistMethod"));
    }

    @Test public void xiaomiShortcutMatchIsExact() {
        assertTrue(HookPolicy.isXiaomiLongPressPowerShortcut("long_press_power_key"));
        assertFalse(HookPolicy.isXiaomiLongPressPowerShortcut("double_click_power_key"));
        assertFalse(HookPolicy.isXiaomiLongPressPowerShortcut(null));
    }
}
