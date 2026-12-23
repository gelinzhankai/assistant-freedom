package io.github.assistantfreedom;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;

/**
 * Root-only package state manager for Xiaomi's user-facing voice assistant packages.
 *
 * <p>The command surface is deliberately closed: callers cannot provide package names or shell
 * fragments. Disabling is reversible and never clears application data or uninstalls a package.
 */
public final class XiaoAiRootManager {
    private static final long COMMAND_TIMEOUT_SECONDS = 10L;
    private static final String ROOT_CHECK = "id -u";

    private static final List<Target> TARGETS = Collections.unmodifiableList(Arrays.asList(
            new Target("com.miui.voiceassist"),
            new Target("com.miui.voiceassistProxy"),
            new Target("com.miui.voiceassistoverlay")
    ));

    private static final List<String> TARGET_PACKAGE_NAMES;

    static {
        List<String> names = new ArrayList<>(TARGETS.size());
        for (Target target : TARGETS) {
            names.add(target.packageName);
        }
        TARGET_PACKAGE_NAMES = Collections.unmodifiableList(names);
    }

    private final CommandRunner commandRunner;
    private final Executor executor;

    /** Creates a manager backed by {@code su} and the process-wide asynchronous executor. */
    public XiaoAiRootManager() {
        this(new SuCommandRunner(), ForkJoinPool.commonPool());
    }

    XiaoAiRootManager(CommandRunner commandRunner, Executor executor) {
        if (commandRunner == null || executor == null) {
            throw new IllegalArgumentException("commandRunner and executor are required");
        }
        this.commandRunner = commandRunner;
        this.executor = executor;
    }

    /** Returns the immutable allowlist operated on by this manager. */
    public static List<String> targetPackages() {
        return TARGET_PACKAGE_NAMES;
    }

    public CompletableFuture<OperationResult> readStatusAsync() {
        return CompletableFuture.supplyAsync(this::readStatus, executor);
    }

    public CompletableFuture<OperationResult> disableAsync() {
        return CompletableFuture.supplyAsync(this::disable, executor);
    }

    /** Semantic UI alias for {@link #disableAsync()}. */
    public CompletableFuture<OperationResult> blockAsync() {
        return disableAsync();
    }

    public CompletableFuture<OperationResult> restoreAsync() {
        return CompletableFuture.supplyAsync(this::restore, executor);
    }

    /** Reads installed/enabled state for every allowlisted package without changing it. */
    public OperationResult readStatus() {
        RootCheck root = checkRoot();
        if (!root.available) {
            return rootFailure(Operation.READ_STATUS, root.detail);
        }

        List<PackageResult> results = new ArrayList<>(TARGETS.size());
        for (Target target : TARGETS) {
            StateRead read = readState(target);
            results.add(new PackageResult(
                    target.packageName,
                    read.state,
                    read.state,
                    false,
                    read.success,
                    -1,
                    read.detail));
        }
        return finish(Operation.READ_STATUS, results, true);
    }

    /** Disables the allowlisted packages for Android user 0. Package data is retained. */
    public OperationResult disable() {
        return changeState(Operation.DISABLE, PackageState.DISABLED);
    }

    /** Semantic UI alias for {@link #disable()}. */
    public OperationResult block() {
        return disable();
    }

    /** Re-enables the allowlisted packages for Android user 0. */
    public OperationResult restore() {
        return changeState(Operation.RESTORE, PackageState.ENABLED);
    }

    private OperationResult changeState(Operation operation, PackageState desiredState) {
        RootCheck root = checkRoot();
        if (!root.available) {
            return rootFailure(operation, root.detail);
        }

        List<PackageResult> results = new ArrayList<>(TARGETS.size());
        for (Target target : TARGETS) {
            StateRead before = readState(target);
            if (!before.success) {
                results.add(new PackageResult(
                        target.packageName,
                        before.state,
                        PackageState.UNKNOWN,
                        false,
                        false,
                        -1,
                        before.detail));
                continue;
            }

            if (before.state == PackageState.NOT_INSTALLED || before.state == desiredState) {
                results.add(new PackageResult(
                        target.packageName,
                        before.state,
                        before.state,
                        false,
                        true,
                        -1,
                        before.state == PackageState.NOT_INSTALLED
                                ? "Package is not installed; no change was needed"
                                : "Package was already in the requested state"));
                continue;
            }

            CommandResult command = run(operation == Operation.DISABLE
                    ? target.disableCommand
                    : target.enableCommand);
            StateRead after = readState(target);
            boolean success = command.success()
                    && after.success
                    && after.state == desiredState;
            String detail;
            if (!command.success()) {
                detail = "Package command failed: " + command.summary();
            } else if (!after.success) {
                detail = "Package command completed, but verification failed: " + after.detail;
            } else if (after.state != desiredState) {
                detail = "Package command completed, but the requested state was not observed";
            } else {
                detail = operation == Operation.DISABLE
                        ? "Package disabled for user 0"
                        : "Package enabled for user 0";
            }
            results.add(new PackageResult(
                    target.packageName,
                    before.state,
                    after.state,
                    true,
                    success,
                    command.exitCode,
                    detail));
        }
        return finish(operation, results, true);
    }

    private RootCheck checkRoot() {
        CommandResult result = run(ROOT_CHECK);
        if (!result.success()) {
            return new RootCheck(false, "Root access failed: " + result.summary());
        }
        for (String line : result.output.split("\\R")) {
            if ("0".equals(line.trim())) {
                return new RootCheck(true, "Root access is available");
            }
        }
        return new RootCheck(false, "su did not return uid 0");
    }

    private StateRead readState(Target target) {
        CommandResult installed = run(target.installedQuery);
        if (!installed.success()) {
            return new StateRead(
                    PackageState.UNKNOWN,
                    false,
                    "Installed-state query failed: " + installed.summary());
        }
        if (!containsExactPackage(installed.output, target.packageName)) {
            return new StateRead(PackageState.NOT_INSTALLED, true, "Package is not installed");
        }

        CommandResult disabled = run(target.disabledQuery);
        if (!disabled.success()) {
            return new StateRead(
                    PackageState.UNKNOWN,
                    false,
                    "Enabled-state query failed: " + disabled.summary());
        }
        PackageState state = containsExactPackage(disabled.output, target.packageName)
                ? PackageState.DISABLED
                : PackageState.ENABLED;
        return new StateRead(state, true, "Package state read successfully");
    }

    private static boolean containsExactPackage(String output, String packageName) {
        String expected = "package:" + packageName;
        for (String line : output.split("\\R")) {
            if (expected.equals(line.trim())) {
                return true;
            }
        }
        return false;
    }

    private CommandResult run(String command) {
        try {
            return commandRunner.run(command);
        } catch (IOException e) {
            return CommandResult.failure(-1, "Unable to start su: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CommandResult.failure(-1, "Interrupted while waiting for su");
        } catch (RuntimeException e) {
            return CommandResult.failure(-1, "Unexpected command failure: " + e.getMessage());
        }
    }

    private static OperationResult finish(
            Operation operation,
            List<PackageResult> packageResults,
            boolean rootAvailable) {
        boolean success = rootAvailable;
        for (PackageResult result : packageResults) {
            success &= result.success;
        }
        return new OperationResult(operation, rootAvailable, success, packageResults,
                success ? "Operation completed" : "One or more package operations failed");
    }

    private static OperationResult rootFailure(Operation operation, String detail) {
        List<PackageResult> packageResults = new ArrayList<>(TARGETS.size());
        for (Target target : TARGETS) {
            packageResults.add(new PackageResult(
                    target.packageName,
                    PackageState.UNKNOWN,
                    PackageState.UNKNOWN,
                    false,
                    false,
                    -1,
                    detail));
        }
        return new OperationResult(operation, false, false, packageResults, detail);
    }

    public enum Operation {
        READ_STATUS,
        DISABLE,
        RESTORE
    }

    public enum PackageState {
        ENABLED,
        DISABLED,
        NOT_INSTALLED,
        UNKNOWN
    }

    /** Result for one allowlisted Xiaomi package. */
    public static final class PackageResult {
        public final String packageName;
        public final PackageState beforeState;
        public final PackageState afterState;
        public final boolean commandAttempted;
        public final boolean success;
        public final int commandExitCode;
        public final String detail;

        PackageResult(
                String packageName,
                PackageState beforeState,
                PackageState afterState,
                boolean commandAttempted,
                boolean success,
                int commandExitCode,
                String detail) {
            this.packageName = packageName;
            this.beforeState = beforeState;
            this.afterState = afterState;
            this.commandAttempted = commandAttempted;
            this.success = success;
            this.commandExitCode = commandExitCode;
            this.detail = detail;
        }
    }

    /** Aggregate immutable result suitable for rendering directly in the UI. */
    public static final class OperationResult {
        public final Operation operation;
        public final boolean rootAvailable;
        public final boolean success;
        public final List<PackageResult> packageResults;
        public final String detail;

        OperationResult(
                Operation operation,
                boolean rootAvailable,
                boolean success,
                List<PackageResult> packageResults,
                String detail) {
            this.operation = operation;
            this.rootAvailable = rootAvailable;
            this.success = success;
            this.packageResults = Collections.unmodifiableList(new ArrayList<>(packageResults));
            this.detail = detail;
        }

        public Map<String, PackageState> states() {
            Map<String, PackageState> states = new LinkedHashMap<>();
            for (PackageResult result : packageResults) {
                states.put(result.packageName, result.afterState);
            }
            return Collections.unmodifiableMap(states);
        }
    }

    interface CommandRunner {
        CommandResult run(String command) throws IOException, InterruptedException;
    }

    static final class CommandResult {
        final int exitCode;
        final String output;

        CommandResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output == null ? "" : output;
        }

        static CommandResult success(String output) {
            return new CommandResult(0, output);
        }

        static CommandResult failure(int exitCode, String output) {
            return new CommandResult(exitCode, output);
        }

        boolean success() {
            return exitCode == 0;
        }

        String summary() {
            String trimmed = output.trim();
            if (trimmed.length() > 240) {
                trimmed = trimmed.substring(0, 240) + "...";
            }
            return "exit=" + exitCode + (trimmed.isEmpty() ? "" : ", output=" + trimmed);
        }
    }

    private static final class Target {
        final String packageName;
        final String installedQuery;
        final String disabledQuery;
        final String disableCommand;
        final String enableCommand;

        Target(String packageName) {
            this.packageName = packageName;
            this.installedQuery = "pm list packages --user 0 " + packageName;
            this.disabledQuery = "pm list packages --user 0 -d " + packageName;
            this.disableCommand = "pm disable-user --user 0 " + packageName;
            this.enableCommand = "pm enable --user 0 " + packageName;
        }
    }

    private static final class StateRead {
        final PackageState state;
        final boolean success;
        final String detail;

        StateRead(PackageState state, boolean success, String detail) {
            this.state = state;
            this.success = success;
            this.detail = detail;
        }
    }

    private static final class RootCheck {
        final boolean available;
        final String detail;

        RootCheck(boolean available, String detail) {
            this.available = available;
            this.detail = detail;
        }
    }

    private static final class SuCommandRunner implements CommandRunner {
        @Override
        public CommandResult run(String command) throws IOException, InterruptedException {
            Process process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start();
            boolean completed = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!completed) {
                process.destroy();
                if (!process.waitFor(1, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
                return CommandResult.failure(-1, "Command timed out");
            }

            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (output.length() > 0) {
                        output.append('\n');
                    }
                    output.append(line);
                }
            }
            return new CommandResult(process.exitValue(), output.toString());
        }
    }
}
