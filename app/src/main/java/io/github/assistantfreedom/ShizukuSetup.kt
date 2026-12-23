package io.github.assistantfreedom

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/** Loaded by Shizuku in its own process, never registered as an exported Android service. */
class SetupService : ISetup.Stub() {
    override fun configure(shortcut: String, grant: Boolean): String {
        if (!RepairPolicy.validShortcut(shortcut)) return "无效的快捷键"
        if (grant) {
            val message = runFixed("/system/bin/pm", "grant", "--user", "0",
                "io.github.assistantfreedom", "android.permission.WRITE_SECURE_SETTINGS")
            if (message.isNotEmpty()) return message
        }
        return runFixed("/system/bin/settings", "--user", "0", "put", "system",
            "long_press_power_key", shortcut)
    }

    private fun runFixed(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        return try {
            if (!process.waitFor(8, TimeUnit.SECONDS)) "授权超时"
            else if (process.exitValue() == 0) ""
            else "系统拒绝了授权，请检查 USB 调试（安全设置）"
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    override fun destroy(): Unit = exitProcess(0)
}

class ShizukuSetup(context: Context, val result: (String) -> Unit) : ServiceConnection {
    private val main = Handler(Looper.getMainLooper())
    private val args = Shizuku.UserServiceArgs(ComponentName(context, SetupService::class.java))
        .daemon(false).processNameSuffix("setup").version(11)
    private var shortcut = RepairPolicy.ACTION
    private var waiting = false
    private var bound = false
    private val timeout = Runnable { finish("Shizuku 连接超时，请检查服务") }
    private val callback = Shizuku.OnRequestPermissionResultListener { request, grant ->
        if (request == 203 && waiting) {
            if (grant == PackageManager.PERMISSION_GRANTED) bind() else finish("未获得 Shizuku 授权")
        }
    }

    fun start(key: String) {
        if (waiting) return
        shortcut = key
        waiting = true
        runCatching {
            if (!Shizuku.pingBinder()) return finish("请先安装并启动 Shizuku，再点此授权")
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) bind()
            else {
                Shizuku.addRequestPermissionResultListener(callback)
                Shizuku.requestPermission(203)
            }
        }.onFailure { finish("无法请求 Shizuku 授权") }
    }

    private fun bind() {
        runCatching {
            main.postDelayed(timeout, 22000)
            bound = true
            Shizuku.bindUserService(args, this)
        }.onFailure { finish("无法连接 Shizuku 服务") }
    }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        if (!waiting) return
        val key = shortcut
        CompletableFuture.supplyAsync { ISetup.Stub.asInterface(binder).configure(key, key == RepairPolicy.ACTION) }
            .whenComplete { message, error ->
                main.post { finish(if (error == null) message else "Shizuku 授权失败") }
            }
    }

    override fun onServiceDisconnected(name: ComponentName) = finish("Shizuku 已断开")

    private fun finish(message: String) {
        if (!waiting) return
        close()
        result(message)
    }

    fun close() {
        waiting = false
        main.removeCallbacks(timeout)
        runCatching { Shizuku.removeRequestPermissionResultListener(callback) }
        if (bound) {
            bound = false
            runCatching { Shizuku.unbindUserService(args, this, true) }
        }
    }
}
