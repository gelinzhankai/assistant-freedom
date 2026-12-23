package io.github.assistantfreedom

import java.util.Collections
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.TimeUnit

/** No caller-supplied package names or command fragments. */
class XiaoAiRootManager(
    private val runner: CommandRunner = SuRunner,
    private val executor: Executor = ForkJoinPool.commonPool()
) {
    companion object {
        private val packages = Collections.unmodifiableList(listOf(
            "com.miui.voiceassist", "com.miui.voiceassistProxy", "com.miui.voiceassistoverlay"
        ))
        @JvmStatic fun targetPackages(): List<String> = packages
    }

    enum class Operation { READ_STATUS, DISABLE, RESTORE }
    enum class PackageState { ENABLED, DISABLED, NOT_INSTALLED, UNKNOWN }

    data class PackageResult(val pkg: String, val state: PackageState, val ok: Boolean)
    data class OperationResult(
        @JvmField val operation: Operation,
        @JvmField val rootAvailable: Boolean,
        @JvmField val packageResults: List<PackageResult>
    ) {
        @JvmField val success = rootAvailable && packageResults.all { it.ok }
        fun states() = packageResults.associate { it.pkg to it.state }
    }

    fun readStatusAsync() = CompletableFuture.supplyAsync(::readStatus, executor)
    fun disableAsync() = CompletableFuture.supplyAsync(::disable, executor)
    fun blockAsync() = disableAsync()
    fun restoreAsync() = CompletableFuture.supplyAsync(::restore, executor)
    fun readStatus() = execute(Operation.READ_STATUS)
    fun disable() = execute(Operation.DISABLE)
    fun restore() = execute(Operation.RESTORE)

    private fun execute(op: Operation): OperationResult {
        val root = command("id -u").let { it.code == 0 && it.lines("0") }
        val desired = when (op) {
            Operation.DISABLE -> PackageState.DISABLED
            Operation.RESTORE -> PackageState.ENABLED
            Operation.READ_STATUS -> null
        }
        val results = packages.map { pkg ->
            val before = if (root) state(pkg) else PackageState.UNKNOWN
            when {
                before == PackageState.UNKNOWN -> PackageResult(pkg, before, false)
                desired == null || before == desired || before == PackageState.NOT_INSTALLED ->
                    PackageResult(pkg, before, true)
                else -> {
                    val action = if (op == Operation.DISABLE) "disable-user" else "enable"
                    val result = command("pm $action --user 0 $pkg")
                    val after = state(pkg)
                    PackageResult(pkg, after, result.code == 0 && after == desired)
                }
            }
        }
        return OperationResult(op, root, results)
    }

    private fun state(pkg: String): PackageState {
        val installed = command("pm list packages --user 0 $pkg")
        if (installed.code != 0) return PackageState.UNKNOWN
        if (!installed.lines("package:$pkg")) return PackageState.NOT_INSTALLED
        val disabled = command("pm list packages --user 0 -d $pkg")
        return when {
            disabled.code != 0 -> PackageState.UNKNOWN
            disabled.lines("package:$pkg") -> PackageState.DISABLED
            else -> PackageState.ENABLED
        }
    }

    private fun command(line: String) = try {
        runner.run(line)
    } catch (e: Exception) {
        if (e is InterruptedException) Thread.currentThread().interrupt()
        CommandResult(-1, e.message.orEmpty())
    }

    fun interface CommandRunner { fun run(command: String): CommandResult }
    data class CommandResult(val code: Int, val output: String) {
        fun lines(expected: String) = output.lineSequence().any { it.trim() == expected }
        companion object {
            @JvmStatic fun success(output: String) = CommandResult(0, output)
            @JvmStatic fun failure(code: Int, output: String) = CommandResult(code, output)
        }
    }

    private object SuRunner : CommandRunner {
        override fun run(command: String): CommandResult {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS)) return CommandResult(-1, "Timeout")
                return CommandResult(process.exitValue(), process.inputStream.bufferedReader().use { it.readText() })
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        }
    }
}
