package io.github.assistantfreedom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class XiaoAiRootManagerTest {
    private static final List<String> EXPECTED_PACKAGES = Arrays.asList(
            "com.miui.voiceassist",
            "com.miui.voiceassistProxy",
            "com.miui.voiceassistoverlay");

    @Test public void allowlistContainsOnlyUserFacingXiaoAiPackages() {
        assertEquals(EXPECTED_PACKAGES, XiaoAiRootManager.targetPackages());
        assertFalse(XiaoAiRootManager.targetPackages().contains("com.xiaomi.mibrain.speech"));
    }

    @Test public void readsEnabledDisabledAndMissingStates() {
        FakeRunner runner = new FakeRunner();
        runner.addInstalled("com.miui.voiceassist", false);
        runner.addInstalled("com.miui.voiceassistProxy", true);
        XiaoAiRootManager manager = manager(runner);

        XiaoAiRootManager.OperationResult result = manager.readStatus();

        assertTrue(result.rootAvailable);
        assertTrue(result.success);
        assertEquals(XiaoAiRootManager.PackageState.ENABLED,
                result.states().get("com.miui.voiceassist"));
        assertEquals(XiaoAiRootManager.PackageState.DISABLED,
                result.states().get("com.miui.voiceassistProxy"));
        assertEquals(XiaoAiRootManager.PackageState.NOT_INSTALLED,
                result.states().get("com.miui.voiceassistoverlay"));
    }

    @Test public void disableUsesOnlyExactDisableUserCommandsAndVerifiesState() {
        FakeRunner runner = allInstalled(false);
        XiaoAiRootManager.OperationResult result = manager(runner).disable();

        assertTrue(result.success);
        for (String packageName : EXPECTED_PACKAGES) {
            assertTrue(runner.commands.contains(
                    "pm disable-user --user 0 " + packageName));
            assertEquals(XiaoAiRootManager.PackageState.DISABLED,
                    result.states().get(packageName));
        }
        assertSafeCommands(runner.commands);
    }

    @Test public void restoreUsesOnlyExactEnableCommandsAndVerifiesState() {
        FakeRunner runner = allInstalled(true);
        XiaoAiRootManager.OperationResult result = manager(runner).restore();

        assertTrue(result.success);
        for (String packageName : EXPECTED_PACKAGES) {
            assertTrue(runner.commands.contains("pm enable --user 0 " + packageName));
            assertEquals(XiaoAiRootManager.PackageState.ENABLED,
                    result.states().get(packageName));
        }
        assertSafeCommands(runner.commands);
    }

    @Test public void skipsMutationForMissingOrAlreadyRequestedPackages() {
        FakeRunner runner = new FakeRunner();
        runner.addInstalled("com.miui.voiceassist", true);
        runner.addInstalled("com.miui.voiceassistProxy", false);

        XiaoAiRootManager.OperationResult result = manager(runner).disable();

        assertTrue(result.success);
        assertFalse(runner.commands.contains(
                "pm disable-user --user 0 com.miui.voiceassist"));
        assertTrue(runner.commands.contains(
                "pm disable-user --user 0 com.miui.voiceassistProxy"));
        assertFalse(runner.commands.contains(
                "pm disable-user --user 0 com.miui.voiceassistoverlay"));
    }

    @Test public void deniedRootReturnsStructuredFailureWithoutRunningPm() {
        FakeRunner runner = allInstalled(false);
        runner.rootGranted = false;

        XiaoAiRootManager.OperationResult result = manager(runner).disable();

        assertFalse(result.rootAvailable);
        assertFalse(result.success);
        assertEquals(3, result.packageResults.size());
        assertEquals(Arrays.asList("id -u"), runner.commands);
    }

    @Test public void asyncApiReturnsTheSameStructuredResult() {
        FakeRunner runner = allInstalled(false);

        XiaoAiRootManager.OperationResult result = manager(runner).readStatusAsync().join();

        assertTrue(result.success);
        assertEquals(XiaoAiRootManager.Operation.READ_STATUS, result.operation);
        assertEquals(3, result.states().size());
    }

    @Test public void blockAliasUsesTheSameReversibleDisableOperation() {
        FakeRunner runner = allInstalled(false);

        XiaoAiRootManager.OperationResult result = manager(runner).blockAsync().join();

        assertTrue(result.success);
        assertEquals(XiaoAiRootManager.Operation.DISABLE, result.operation);
        for (String packageName : EXPECTED_PACKAGES) {
            assertEquals(XiaoAiRootManager.PackageState.DISABLED,
                    result.states().get(packageName));
        }
    }

    private static XiaoAiRootManager manager(FakeRunner runner) {
        return new XiaoAiRootManager(runner, Runnable::run);
    }

    private static FakeRunner allInstalled(boolean disabled) {
        FakeRunner runner = new FakeRunner();
        for (String packageName : EXPECTED_PACKAGES) {
            runner.addInstalled(packageName, disabled);
        }
        return runner;
    }

    private static void assertSafeCommands(List<String> commands) {
        for (String command : commands) {
            assertFalse(command.contains("mibrain"));
            assertFalse(command.contains("uninstall"));
            assertFalse(command.contains("clear"));
            assertFalse(command.contains("&&"));
            assertFalse(command.contains(";"));
            assertFalse(command.contains("|"));
        }
    }

    private static final class FakeRunner implements XiaoAiRootManager.CommandRunner {
        final List<String> commands = new ArrayList<>();
        final Map<String, Boolean> packages = new LinkedHashMap<>();
        boolean rootGranted = true;

        void addInstalled(String packageName, boolean disabled) {
            packages.put(packageName, disabled);
        }

        @Override
        public XiaoAiRootManager.CommandResult run(String command) {
            commands.add(command);
            if ("id -u".equals(command)) {
                return rootGranted
                        ? XiaoAiRootManager.CommandResult.success("0\n")
                        : XiaoAiRootManager.CommandResult.failure(1, "permission denied");
            }

            for (String packageName : EXPECTED_PACKAGES) {
                if (("pm list packages --user 0 " + packageName).equals(command)) {
                    return XiaoAiRootManager.CommandResult.success(packages.containsKey(packageName)
                            ? "package:" + packageName + "\n"
                            : "");
                }
                if (("pm list packages --user 0 -d " + packageName).equals(command)) {
                    return XiaoAiRootManager.CommandResult.success(
                            Boolean.TRUE.equals(packages.get(packageName))
                                    ? "package:" + packageName + "\n"
                                    : "");
                }
                if (("pm disable-user --user 0 " + packageName).equals(command)) {
                    if (!packages.containsKey(packageName)) {
                        return XiaoAiRootManager.CommandResult.failure(1, "Unknown package");
                    }
                    packages.put(packageName, true);
                    return XiaoAiRootManager.CommandResult.success("Package disabled-user");
                }
                if (("pm enable --user 0 " + packageName).equals(command)) {
                    if (!packages.containsKey(packageName)) {
                        return XiaoAiRootManager.CommandResult.failure(1, "Unknown package");
                    }
                    packages.put(packageName, false);
                    return XiaoAiRootManager.CommandResult.success("Package enabled");
                }
            }
            return XiaoAiRootManager.CommandResult.failure(127, "Unexpected command");
        }
    }
}
