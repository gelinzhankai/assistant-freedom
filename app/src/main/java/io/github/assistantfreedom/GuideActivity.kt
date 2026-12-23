package io.github.assistantfreedom

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.roundToInt

/** Render the repository's small Markdown subset offline, without loading a browser. */
class GuideActivity : Activity() {
    companion object {
        const val MODE = "guide_mode"
        private const val CHATGPT = "chatgpt.md"

        fun openChatGptGuide(host: Activity) {
            host.startActivity(Intent(host, GuideActivity::class.java).putExtra(MODE, CHATGPT))
        }
    }

    private val body by lazy { column() }
    private val decoder = Executors.newSingleThreadExecutor()
    private val figures = mutableListOf<GuideFigure>()
    private val link = Regex("""(!?)\[([^]]+)]\(([^)]+)\)""")
    private lateinit var section: LinearLayout

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val page = intent.getStringExtra(MODE)
        val mode = WorkMode.entries.firstOrNull { it.name == page }
        if (mode == null && page != CHATGPT) return finish()
        val title = if (mode == null) "ChatGPT 应用内设置" else "${mode.title} 激活教程"
        val back = if (mode == null) "返回上一页" else "返回工作模式"
        val root = column().apply {
            setBackgroundColor(getColor(R.color.page))
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val side = maxOf(0, (width - dp(580)) / 2)
                setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom)
                insets
            }
        }
        val scroll = ScrollView(this).apply {
            id = R.id.guide_scroll
            addView(body)
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@GuideActivity).apply {
                setImageResource(R.drawable.ic_back)
                setColorFilter(getColor(R.color.ink))
                contentDescription = back
                setPadding(dp(14), dp(14), dp(14), dp(14))
                setOnClickListener { finish() }
            }, LayoutParams(dp(52), dp(52)))
            addView(text(title, 18, true))
        })
        body.setPadding(dp(16), 0, dp(16), dp(24))
        root.addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)
        if (mode == null) {
            appendPage(CHATGPT)
        } else {
            appendPage("${mode.name.lowercase()}.md")
            appendPage("check.md")
        }
        section.addView(button(back) { finish() }, full(16))
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> updateFigures(scroll) }
        body.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateFigures(scroll) }
    }

    override fun onDestroy() {
        decoder.shutdownNow()
        super.onDestroy()
    }

    // Keep the current screen and one screen on either side decoded.
    private fun updateFigures(scroll: ScrollView) {
        if (decoder.isShutdown || scroll.height == 0) return
        val start = scroll.scrollY - scroll.height
        val end = scroll.scrollY + 2 * scroll.height
        for (image in figures) {
            val top = (image.parent as LinearLayout).top + image.top
            image.loadIfNeeded(top < end && top + image.height > start)
        }
    }

    private inner class GuideFigure(val path: String) : ImageView(this@GuideActivity) {
        private val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        private var request: Future<*>? = null

        init {
            assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
        }

        // Reserve the full screenshot height so loading never shifts the text.
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(width, (width * bounds.outHeight.toFloat() / bounds.outWidth).roundToInt())
        }

        fun loadIfNeeded(nearby: Boolean) {
            if (!nearby) {
                request?.cancel(false)
                request = null
                if (drawable != null) setImageDrawable(null)
            } else if (request == null) {
                request = decoder.submit {
                    val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) }
                    runOnUiThread {
                        if (!isDestroyed && request != null) setImageBitmap(bitmap)
                    }
                }
            }
        }
    }

    private fun appendPage(file: String) {
        var code = false
        assets.open(file).bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.startsWith("```")) { code = !code; continue }
                if (line.isBlank()) continue
                val match = link.matchEntire(line)
                when {
                    code -> section.addView(text(line, 14).apply {
                        typeface = Typeface.MONOSPACE
                        setTextIsSelectable(true)
                        background = rounded(R.color.page)
                        setPadding(dp(10), dp(10), dp(10), dp(10))
                    }, full(8))
                    line.startsWith("# ") || line.startsWith("## ") -> {
                        section = column().apply {
                            background = rounded(R.color.surface)
                            setPadding(dp(16), dp(16), dp(16), dp(18))
                            addView(text(line.substringAfter(' '), if (line.startsWith("# ")) 21 else 17, true))
                        }
                        body.addView(section, full(12))
                    }
                    match == null -> section.addView(text(line, 15), full(9))
                    else -> {
                        val (image, label, path) = match.destructured
                        if (image.isNotEmpty()) figure(label, path)
                        else if (path == CHATGPT) section.addView(button(label) {
                            openChatGptGuide(this)
                        }, full(10))
                        else if (path.startsWith("https://")) section.addView(button(label) {
                            launch(Intent(Intent.ACTION_VIEW, Uri.parse(path)))
                        }, full(10))
                        // The shared check.md section follows each route inline.
                    }
                }
            }
        }
    }

    private fun figure(label: String, path: String) {
        section.addView(GuideFigure(path).apply {
            contentDescription = label
            figures.add(this)
        }, full(12))
        when (path) {
            "figures/gpt-menu.png" -> section.addView(button("打开 ChatGPT") {
                val app = packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
                if (app != null) launch(app)
                else Toast.makeText(this, "请先安装 ChatGPT", Toast.LENGTH_LONG).show()
            }, full(10))
            "figures/usb.png", "figures/wifi.png" -> section.addView(button("打开开发者选项") {
                launch(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }, full(10))
            "figures/auto.png", "figures/gpt.png" -> {
                val assistant = path.endsWith("/gpt.png")
                val name = if (assistant) "ChatGPT" else "Assistant Freedom"
                val pkg = if (assistant) "com.openai.chatgpt" else packageName
                section.addView(button("打开 $name 应用信息") {
                    launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
                }, full(10))
            }
        }
    }

    private fun launch(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "无法直接打开，请按图中路径手动进入", Toast.LENGTH_LONG).show()
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(getColor(color))
        cornerRadius = dp(16).toFloat()
    }
    private fun text(value: String, size: Int, heading: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(getColor(if (heading) R.color.ink else R.color.secondary_text))
        if (heading) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(dp(3).toFloat(), 1f)
    }
    private fun button(label: String, tap: () -> Unit) = text(label, 14, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setTextColor(getColor(R.color.accent))
        background = rounded(R.color.accent_soft)
        setOnClickListener { tap() }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun full(margin: Int) = LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(margin) }
}
