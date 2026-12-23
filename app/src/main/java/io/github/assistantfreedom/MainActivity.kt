package io.github.assistantfreedom

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.widget.Toast
import io.github.assistantfreedom.RepairPolicy.Decision

class MainActivity : Activity() {
    private val mode by lazy { Rootless(applicationContext) }
    private val selection by lazy { ModeSelection(applicationContext, mode) }
    private var pendingExit: Boolean? = null
    private val setup by lazy {
        ShizukuSetup(this) { error ->
            busy = false
            render()
            if (error.isNotEmpty()) toast(error)
            else if (!finishSetup()) toast("配置未生效，请检查 USB 调试（安全设置）")
        }
    }
    private lateinit var screen: SettingsScreen
    private var busy = false
    private var problem: String? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (!getSystemService(UserManager::class.java).isUserUnlocked) {
            toast("请先解锁手机")
            finish()
            return
        }
        if (ConfigStore.read(this).component?.packageName == RoutePolicy.GOOGLE) {
            val replacement = packageManager.getLaunchIntentForPackage(RoutePolicy.GEMINI)?.component
            ConfigStore.prefs(this).edit().putString(ConfigStore.TARGET, replacement?.flattenToString()).apply()
        }
        if (state?.containsKey("exit") == true) pendingExit = state.getBoolean("exit")
        screen = SettingsScreen(this, selection, state)
        setContentView(screen.scroll)
        render()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        pendingExit?.let { out.putBoolean("exit", it) }
        if (::screen.isInitialized) screen.save(out)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (!::screen.isInitialized || !screen.back()) super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        if (!::screen.isInitialized || busy) return
        if (pendingExit != null && finishSetup()) return
        if (mode.enabled) perform {
            when (mode.checkAndRepair()) {
                Decision.NEED_PERMISSION -> error("请重新授权")
                Decision.UNAVAILABLE -> error("请重新选择可用的语音助手")
                Decision.USER_CHANGED -> error("系统设置已更改，请确认后重新应用")
                Decision.RESTORE -> "已恢复语音服务"
                else -> null
            }
        } else render()
    }

    private fun finishSetup(): Boolean {
        val exit = pendingExit
        if (exit != null) {
            if (mode.restoreKey != null) return false
            pendingExit = null
            useLegacy(exit)
        } else {
            if (!mode.prepared) return false
            render()
            enableRootless()
        }
        return true
    }

    override fun onDestroy() {
        setup.close()
        super.onDestroy()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun render() = screen.render(mode, busy, problem)

    private fun perform(changingMode: Boolean = false, action: () -> String?) {
        if (busy) return
        busy = true
        render()
        Rootless.worker.execute {
            val result = runCatching(action)
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                busy = false
                problem = when (val e = result.exceptionOrNull()) {
                    null -> null
                    is SecurityException -> "系统拒绝写入，请检查授权和快捷键设置"
                    else -> e.message?.take(85) ?: "操作失败，请重试"
                }
                (problem ?: result.getOrNull())?.let(::toast)
                if (changingMode && result.isSuccess) screen.home()
                render()
            }
        }
    }

    fun select(target: ComponentName, label: String) {
        if (selection.state.configuring) {
            selection.stage(target)
            problem = null
            render()
            return
        }
        perform {
            if (mode.enabled) mode.activate(target)
            else {
                check(RoutePolicy.valid(this, target)) { "此应用无法启动" }
                ConfigStore.prefs(this).edit().putString(ConfigStore.TARGET, target.flattenToString()).apply()
            }
            "已选择 $label"
        }
    }

    fun enableRootless() {
        val target = selection.target ?: return toast("请先选择要唤起的语音助手")
        if (RoutePolicy.service(this, target) == null) return toast("请选择支持语音服务的助手")
        if (!mode.prepared) return showGrant()
        AlertDialog.Builder(this).setTitle(if (mode.enabled) "重新应用助手设置" else "启用 ${selection.state.selected?.title} 模式")
            .setMessage("使用所选助手的语音服务，开机首次解锁后自动检查。请允许本应用自启动。还原电源键时需要 ADB 或 Shizuku。")
            .setNegativeButton("取消", null)
            .setPositiveButton("应用") { _, _ ->
                perform(changingMode = true) {
                    mode.activate(target)
                    selection.complete()
                    "已启用，长按电源键试试"
                }
            }.show()
    }

    fun chooseMode(next: WorkMode) {
        pendingExit = null
        if (next == WorkMode.LSPOSED) return useLegacy(true)
        selection.chooseChannel(next)
        screen.home()
        render()
    }

    fun stopRouting() {
        AlertDialog.Builder(this).setTitle("停止接管电源键？")
            .setMessage("退出当前工作模式，保留原有助手选择和超级小爱设置。")
            .setNegativeButton("取消", null)
            .setPositiveButton("停止接管") { _, _ -> useLegacy(false) }.show()
    }

    private fun useLegacy(intercept: Boolean) {
        val restore = mode.restoreKey
        if ((mode.enabled || selection.state.configuring) && restore != null) {
            pendingExit = intercept
            return setupDialog(restore, true)
        }
        if (!mode.enabled && ConfigStore.read(this).intercept == intercept) {
            selection.complete()
            screen.home()
            render()
            return
        }
        perform(changingMode = true) {
            val changed = ConfigStore.read(this).intercept != intercept
            mode.leave(intercept)
            selection.complete()
            if (changed) ConfigStore.mark(this, ConfigStore.WAKE)
            if (changed) "唤起方式将在重启后生效" else "已恢复原系统设置"
        }
    }

    private fun showGrant() {
        pendingExit = null
        runCatching { mode.rememberKey() }.onFailure { return toast(it.message ?: "备份失败") }
        setupDialog(RepairPolicy.ACTION, false)
    }

    private fun setupDialog(key: String, restore: Boolean) {
        val commands = if (restore) Rootless.SET_POWER + key
            else Rootless.GRANT + "\n" + Rootless.SET_POWER + key
        val channel = selection.state.selected
        val adb = restore || channel != WorkMode.SHIZUKU
        val title = when {
            restore -> "还原快捷键"
            adb -> "ADB 首次激活"
            else -> "Shizuku 授权"
        }
        val text = when {
            restore -> "请用 Shizuku 还原原来的电源键操作，或在电脑上执行命令后返回本应用。"
            adb -> "在电脑上依次执行以下命令，授权写入安全设置并配置电源键。返回后点击启用。"
            else -> "请先启动 Shizuku，再点击授权。应用将申请写入安全设置，并把长按电源键设为唤起系统助手。"
        }
        val dialog = AlertDialog.Builder(this).setTitle(title)
            .setMessage(if (adb) "$text\n\n$commands" else text)
            .setOnCancelListener { pendingExit = null }
            .setNeutralButton("取消") { _, _ -> pendingExit = null }
        if (adb) dialog.setNegativeButton("复制命令") { _, _ ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(
                    ClipData.newPlainText("ADB", commands))
                toast("已复制，执行后请返回本应用")
            }
        if (restore || channel != WorkMode.ADB) dialog.setPositiveButton("用 Shizuku") { _, _ ->
                if (getSystemService(UserManager::class.java).isSystemUser) {
                    busy = true
                    render()
                    setup.start(key)
                } else toast("仅支持手机主用户")
            }
        dialog.show()
    }

    fun changeBlock(block: Boolean) {
        if (!getSystemService(UserManager::class.java).isSystemUser) return toast("仅支持手机主用户")
        perform {
            val manager = XiaoAiRootManager()
            val result = if (block) manager.disable() else manager.restore()
            check(result.rootAvailable) { "未获得 Root 权限，未修改超级小爱" }
            check(result.success && result.packageResults.any {
                it.state != XiaoAiRootManager.PackageState.NOT_INSTALLED
            }) { "未完全处理，请核对组件状态" }
            ConfigStore.prefs(this).edit().putBoolean(ConfigStore.BLOCK, block).apply()
            ConfigStore.mark(this, ConfigStore.XIAOAI)
            if (block) "已屏蔽超级小爱，重启后生效" else "已还原超级小爱，重启后生效"
        }
    }

    fun settings() {
        for (action in listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) {
            if (runCatching { startActivity(Intent(action)) }.isSuccess) return
        }
        toast("请在系统设置中搜索「默认数字助理应用」")
    }
}
