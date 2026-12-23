package io.github.assistantfreedom

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/** A static voice trace, drawn at the device's native resolution. */
class VoiceWave(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 0.85f
    }
    private val traces = List(24) { Path() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), 0f,
            intArrayOf(context.getColor(R.color.wave_start), context.getColor(R.color.wave_mid),
                context.getColor(R.color.wave_peak), context.getColor(R.color.wave_end)),
            floatArrayOf(0f, 0.4f, 0.72f, 1f), Shader.TileMode.CLAMP)
        traces.forEachIndexed { i, path ->
            val phase = i.toDouble() / traces.lastIndex
            path.reset()
            for (j in 0..160) {
                val t = j / 160.0
                val envelope = sin(t * PI * 0.83)
                val y = 0.5 + envelope * (0.32 * sin(3.8 * PI * t + phase * 2.5) +
                    0.12 * sin(6 * PI * t - 3 * phase))
                if (j == 0) path.moveTo(0f, h / 2f) else path.lineTo((t * w).toFloat(), (y * h).toFloat())
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        traces.forEach { canvas.drawPath(it, paint) }
    }
}
