package io.github.assistantfreedom

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

class SettingsScreen(
    private val host: MainActivity,
    private val selection: ModeSelection,
    state: Bundle?
) {
    private val primary = host.getColor(R.color.ink)
    private val muted = host.getColor(R.color.secondary_text)
    private val backgroundColor = host.getColor(R.color.page)
    private val surface = host.getColor(R.color.surface)
    private val accent = host.getColor(R.color.accent)
    private val onAccent = host.getColor(R.color.on_accent)
    private val tint = host.getColor(R.color.accent_soft)
    private val amber = host.getColor(R.color.warning_text)
    private val feedback = ColorStateList.valueOf(host.getColor(R.color.touch_feedback))
    private val pm = host.packageManager
    private var picker = state?.getBoolean("picker") ?: selection.state.firstRun
    private var choice = state?.getString("choice")?.let(WorkMode::valueOf) ?: selection.state.selected ?: WorkMode.ADB
    private var blockOpen = state?.getBoolean("block") ?: false
    private var locked = false
    private lateinit var mode: Rootless
    private var problem: String? = null
    private val screen = column().apply { clipToPadding = false }
    val scroll = ScrollView(host).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        setBackgroundColor(backgroundColor)
        addView(screen, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        setOnApplyWindowInsetsListener { _, insets ->
            val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val margin = maxOf(dp(20), (width - dp(540)) / 2)
            screen.setPadding(margin + safe.left, dp(12) + safe.top, margin + safe.right, dp(26) + safe.bottom)
            insets
        }
    }

    init {
        host.window.setDecorFitsSystemWindows(false)
        scroll.post { scroll.scrollTo(0, state?.getInt("scroll") ?: 0) }
    }

    fun save(out: Bundle) {
        out.putBoolean("picker", picker)
        out.putString("choice", choice.name)
        out.putBoolean("block", blockOpen)
        out.putInt("scroll", scroll.scrollY)
    }

    fun back(): Boolean {
        if (!picker || selection.state.firstRun) return false
        if (!locked) {
            home()
            refresh()
        }
        return true
    }

    fun home() {
        picker = false
        scroll.scrollTo(0, 0)
    }

    private data class Target(val pkg: String, val name: String, val icon: Drawable, val component: ComponentName?)

    private fun discover(): List<Target> {
        val apps = linkedMapOf<String, Target>()
        val known = linkedMapOf("com.miui.voiceassist" to "超级小爱", "com.openai.chatgpt" to "ChatGPT",
            RoutePolicy.GEMINI to "Gemini", "com.anthropic.claude" to "Claude")
        for ((pkg, name) in known) {
            val app = try { pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS) }
                catch (_: PackageManager.NameNotFoundException) { continue }
            apps[pkg] = Target(pkg, name, app.loadIcon(pm), pm.getLaunchIntentForPackage(pkg)?.component)
        }
        for (resolved in pm.queryIntentActivities(Intent(Intent.ACTION_ASSIST), PackageManager.MATCH_ALL)) {
            val activity = resolved.activityInfo ?: continue
            val pkg = activity.packageName
            if (pkg == host.packageName || pkg == RoutePolicy.GOOGLE || !activity.exported) continue
            if (apps[pkg]?.component == null) {
                apps[pkg] = Target(pkg, known[pkg] ?: resolved.loadLabel(pm).toString(),
                    resolved.loadIcon(pm), ComponentName(pkg, activity.name))
            }
        }
        return apps.values.toList()
    }

    fun render(mode: Rootless, busy: Boolean, error: String?) {
        this.mode = mode
        locked = busy
        problem = error
        refresh()
    }

    private fun refresh() {
        screen.removeAllViews()
        if (picker) showPicker() else showDashboard()
    }

    private fun brand() = row().apply {
        minimumHeight = dp(48)
        addView(icon(R.drawable.ic_sound, accent), square(23))
        addView(label("Assistant Freedom", 17, bold = true), weight(9))
    }

    private fun showPicker() = with(screen) {
        val state = selection.state
        val first = state.firstRun
        val extra = (resources.configuration.screenHeightDp - 680).coerceIn(0, 520)
        if (first) {
            addView(brand(), params())
        } else {
            addView(row().apply {
                addView(icon(R.drawable.ic_back).apply {
                    contentDescription = "返回首页"
                    pad(12, 12)
                    clickable { back() }
                }, square(48))
                addView(label("Assistant Freedom", 17, bold = true), weight(4))
            }, params(side = -12))
        }
        addView(VoiceWave(host), LayoutParams(MATCH_PARENT, dp(50 + extra / 6)).apply {
            setMargins(-dp(20), dp(4 + extra / 14), -dp(20), dp(6 + extra / 14))
        })
        addView(label(if (first) "选择工作模式" else "切换工作模式", 29, bold = true), params())
        addView(label(when {
            first -> "点卡片选择模式，点「教程」查看操作步骤。"
            state.configuring -> "${state.selected?.title} 待激活 · 当前${if (state.intercept) "使用 LSPosed" else "未接管电源键"}"
            else -> "当前模式 · ${state.currentTitle}"
        }, 14, muted), params(top = 7, bottom = 18 + extra / 15))
        for (item in WorkMode.entries) {
            val checked = choice == item
            addView(row().apply {
                pad(13, 12 + extra / 28)
                addView(icon(item.icon, if (checked) accent else primary).apply {
                    pad(10, 10)
                    background = shape(host.getColor(if (checked) R.color.accent_tile else R.color.icon_tile), 14)
                }, square(44))
                addView(column().apply {
                    addView(row().apply {
                        if (checked) addView(indicator(true), square(17))
                        addView(label(if (item == WorkMode.ADB) "ADB 首次激活" else item.title,
                            16, if (checked) accent else primary, true), weight(if (checked) 6 else 0))
                    })
                    addView(label(item.detail, 13, muted), params(top = 5))
                }, weight(11, 8))
                addView(label("教程", 14, accent, true).apply {
                    contentDescription = "${item.title} 激活教程"
                    gravity = Gravity.CENTER
                    minimumHeight = dp(48)
                    minWidth = dp(56)
                    pad(8, 6)
                    clickable(shape(if (checked) surface else tint, 16)) { openGuide(item) }
                })
                isSelected = checked
                clickable(if (checked) shape(tint, 20, accent) else shape(surface)) {
                    choice = item
                    refresh()
                }
            }, params(bottom = 10 + extra / 48))
        }
        addView(View(host), LayoutParams(0, dp(12), 1f))
        if (problem != null && !locked) note(requireNotNull(problem), amber)
        if (mode.enabled && choice != WorkMode.LSPOSED && choice != state.selected) {
            note("ADB 和 Shizuku 共用已激活的权限。切换只会更改后续授权方式。")
        }
        val title = when {
            locked -> "正在检查配置…"
            choice != WorkMode.LSPOSED && !mode.enabled -> "继续配置 ${choice.title}"
            first -> "启用 LSPosed 模式"
            choice == state.selected -> "返回首页"
            else -> "切换到 ${choice.title}"
        }
        action(title) { host.chooseMode(choice) }
    }

    private fun openGuide(item: WorkMode) {
        host.startActivity(Intent(host, GuideActivity::class.java).putExtra(GuideActivity.MODE, item.name))
    }

    private fun showDashboard() = with(screen) {
        val state = selection.state
        val selected = state.selected
        val pending = state.configuring
        val title = selected?.title ?: state.currentTitle
        addView(row().apply {
            addView(brand(), weight(0, 6))
            addView(row().apply {
                pad(12, 0)
                minimumHeight = dp(48)
                contentDescription = "工作模式，${title}${if (pending) "，待配置" else ""}，点击切换"
                addView(icon(selected?.icon ?: R.drawable.ic_phone, accent), square(17))
                addView(label(title, 14, accent, true), wrap(6, 5))
                addView(icon(R.drawable.ic_down, accent), square(16))
                clickable(shape(tint, 26)) {
                    choice = selected ?: WorkMode.ADB
                    picker = true
                    scroll.scrollTo(0, 0)
                    refresh()
                }
            })
        }, params(bottom = 20))

        val target = selection.target
        val apps = discover()
        val active = apps.firstOrNull { it.pkg == target?.packageName }
        val ready = target != null && RoutePolicy.service(host, target) != null
        val name = active?.name ?: if (target == null) "尚未选择" else "目标不可用"
        val description = when {
            pending -> if (state.intercept) "待激活 · 仍在使用 LSPosed" else "待激活 · 尚未接管电源键"
            mode.enabled && !mode.prepared -> "请检查授权和电源键设置"
            selected == null && !mode.enabled -> "电源键由系统管理"
            active == null -> "请先选择可用的助手"
            else -> "长按电源键 0.5 秒唤起"
        }
        addView(FrameLayout(host).apply {
            clipToOutline = true
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(host.getColor(R.color.banner_start), host.getColor(R.color.banner_end))).apply {
                cornerRadius = dp(24).toFloat()
            }
            addView(VoiceWave(host), FrameLayout.LayoutParams(MATCH_PARENT, dp(108), Gravity.CENTER_VERTICAL).apply {
                leftMargin = dp(148)
            })
            addView(column().apply {
                pad(21, 20)
                addView(label(if (pending) "待启用助手" else "目标助手", 14, accent))
                addView(label(name, 28, bold = true).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, params(top = 6, bottom = 8).apply { rightMargin = dp(62) })
                addView(label(description, 13, if (pending) amber else muted))
            })
        }, params())
        val restart = when (ConfigStore.reasons(host)) {
            0 -> null
            1 -> "唤起方式将在重启后生效"
            2 -> "超级小爱状态将在重启后生效"
            else -> "多项设置将在重启后生效"
        }
        if (locked) note("正在检查配置…")
        else problem?.let { note(it, amber) }
        restart?.let { note(it, amber) }

        addView(row().apply {
            addView(label("选择助手", 17, bold = true), weight())
            addView(label(host.getString(R.string.assistant_count, apps.size), 13, muted))
        }, params(2, 24, 11))
        val needsService = pending || mode.enabled
        val list = column().apply { background = shape(surface); clipToOutline = true }
        var available = 0
        apps.forEachIndexed { index, item ->
            val component = item.component
            val valid = component != null && RoutePolicy.valid(host, component)
            val service = valid && RoutePolicy.service(host, requireNotNull(component)) != null
            val enabled = valid && (!needsService || service)
            if (enabled) available++
            if (index != 0) list.line()
            list.addView(row().apply {
                pad(16, 12)
                minimumHeight = dp(68)
                addView(ImageView(host).apply {
                    setImageDrawable(item.icon)
                    if (!enabled) alpha = 0.65f
                }, square(40))
                addView(column().apply {
                    addView(label(item.name, 16, when {
                        !enabled -> muted
                        item == active -> accent
                        else -> primary
                    }, bold = enabled && item == active))
                    val detail = when {
                        !RoutePolicy.isAllowedPackage(item.pkg) -> "系统内置 · 仅检测"
                        !valid -> "当前不可用"
                        service -> "支持语音服务"
                        needsService -> "不支持免 Root 模式"
                        else -> "应用入口"
                    }
                    addView(label(detail, 12, muted), params(top = 2))
                }, weight(13, 8))
                if (enabled) {
                    isSelected = item == active
                    addView(indicator(isSelected), square(22))
                    clickable { host.select(requireNotNull(component), item.name) }
                }
            }, params())
        }
        if (available == 0) list.addView(column().apply {
            pad(20, 20)
            addView(label("暂无可选助手", 16, bold = true))
            addView(label(if (needsService) "请安装提供系统语音服务的助手，再回到这里。"
                else "安装支持语音助手功能的应用后，返回此页即可刷新。", 14, muted), params(top = 5))
        })
        addView(list, params())

        if (needsService) {
            if (pending && !mode.prepared && available > 0) {
                note(if (selected == WorkMode.ADB) "选择助手后，在电脑上执行 ADB 命令完成首次激活。"
                    else "选择助手后，启动手机上的 Shizuku 并授权。")
            }
            if (pending && selected != null) action("查看 ${selected.title} 激活教程", false) {
                openGuide(selected)
            }
            if (pending && ready) action(when {
                mode.prepared -> "启用 $title 模式"
                selected == WorkMode.ADB -> "查看 ADB 激活命令"
                else -> "通过 Shizuku 授权"
            }) {
                host.enableRootless()
            }
            if (mode.enabled) {
                note("请允许本应用自启动，并允许目标助手在后台弹出界面。")
                action(if (mode.prepared) "重新应用设置" else "重新配置授权", false) { host.enableRootless() }
            }
        } else if (selected == WorkMode.LSPOSED) {
            note("请在 LSPosed 中启用模块，勾选系统框架和超级小爱。")
            action("查看 LSPosed 激活教程", false) { openGuide(WorkMode.LSPOSED) }
        }
        addView(label("更多设置", 17, bold = true), params(2, 24, 11))
        addView(column().apply {
            background = shape(surface)
            clipToOutline = true
            setting(R.drawable.ic_tune, "系统助手设置") { host.settings() }
            line()
            setting(R.drawable.ic_sound, "ChatGPT 应用内设置教程") {
                GuideActivity.openChatGptGuide(host)
            }
            line()
            xiaoAi()
            if (selected != null || mode.enabled) {
                line()
                setting(R.drawable.ic_power, if (pending) "退出配置并停止接管" else "停止接管电源键") { host.stopRouting() }
            }
        }, params())
    }

    private fun LinearLayout.xiaoAi() {
        val states = XiaoAiRootManager.targetPackages().mapNotNull {
            try { pm.getApplicationInfo(it, PackageManager.MATCH_DISABLED_COMPONENTS).enabled }
            catch (_: PackageManager.NameNotFoundException) { null }
        }
        val blocked = states.isNotEmpty() && states.none { it }
        val status = when {
            states.isEmpty() -> "未安装"
            blocked -> "已屏蔽"
            states.all { it } -> "未屏蔽"
            else -> "部分屏蔽"
        }
        setting(R.drawable.ic_shield, "超级小爱", status, blockOpen) {
            blockOpen = !blockOpen
            refresh()
            if (blockOpen) post { scroll.smoothScrollTo(0, screen.height) }
        }
        if (blockOpen) {
            addView(column().apply {
                pad(16, 12)
                addView(label("屏蔽需要 Root 权限。仅停用主应用、代理与浮层，保留语音引擎和应用数据。", 14, muted))
                if (states.isNotEmpty()) action(if (blocked) "还原超级小爱" else "屏蔽超级小爱", false) {
                    host.changeBlock(!blocked)
                }
            }, params())
        }
    }

    private fun LinearLayout.setting(
        image: Int, title: String, status: String = "", open: Boolean = false, tap: () -> Unit
    ) {
        addView(row().apply {
            minimumHeight = dp(60)
            pad(17, 10)
            addView(icon(image, accent), square(21))
            addView(label(title, 15), weight(14, 8))
            if (status.isNotEmpty()) addView(label(status, 13, muted), wrap(0, 6))
            addView(icon(if (open) R.drawable.ic_down else R.drawable.ic_more, muted), square(17))
            clickable(action = tap)
        }, params())
    }

    private fun LinearLayout.line() = addView(View(host).apply {
        setBackgroundColor(host.getColor(R.color.divider))
    }, LayoutParams(MATCH_PARENT, dp(1)).apply { leftMargin = dp(52) })

    private fun LinearLayout.note(text: String, color: Int = muted) =
        addView(label(text, 13, color), params(3, 12))

    private fun LinearLayout.action(title: String, filled: Boolean = true, tap: () -> Unit) {
        addView(label(title, 16, if (filled) onAccent else accent, true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(54)
            pad(12, 10)
            clickable(shape(if (filled) accent else tint, 18), tap)
        }, params(top = 14))
    }

    private fun row() = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun column() = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private fun label(value: String, size: Int, color: Int = primary, bold: Boolean = false) = TextView(host).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun icon(image: Int, color: Int = primary) = ImageView(host).apply {
        setImageResource(image)
        setColorFilter(color)
    }
    private fun indicator(checked: Boolean) = ImageView(host).apply {
        if (checked) {
            background = shape(accent, 12)
            setImageResource(R.drawable.ic_tick)
            setColorFilter(onAccent)
            pad(3, 3)
        } else background = shape(0, 12, host.getColor(R.color.outline))
    }
    private fun View.clickable(fill: Drawable? = null, action: () -> Unit) {
        background = RippleDrawable(feedback, fill, if (fill == null) shape(primary) else null)
        isFocusable = true
        setOnClickListener { if (!locked) action() }
    }
    private fun shape(color: Int, radius: Int = 20, border: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (border != null) setStroke(dp(1), border)
    }
    private fun dp(value: Int) = (value * host.resources.displayMetrics.density).roundToInt()
    private fun View.pad(x: Int, y: Int) = setPadding(dp(x), dp(y), dp(x), dp(y))
    private fun square(size: Int) = LayoutParams(dp(size), dp(size))
    private fun wrap(left: Int, right: Int) = LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        setMargins(dp(left), 0, dp(right), 0)
    }
    private fun weight(left: Int = 0, right: Int = 0) = LayoutParams(0, WRAP_CONTENT, 1f).apply {
        setMargins(dp(left), 0, dp(right), 0)
    }
    private fun params(side: Int = 0, top: Int = 0, bottom: Int = 0) =
        LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(side), dp(top), dp(side), dp(bottom)) }
}
