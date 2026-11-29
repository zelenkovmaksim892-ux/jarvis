package com.jarvis.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Animated holographic face for Jarvis. Listening expands the scan rings, working rotates the
 * outer arc, and speech animates the mouth for the full duration of the spoken reply.
 */
class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    enum class Mode { OFF, IDLE, LISTENING, WORKING }

    var mode: Mode = Mode.OFF
        set(value) { field = value; invalidate() }

    @Volatile
    var speaking: Boolean = false
        set(value) { field = value; invalidate() }

    var animate = true

    var speechLevel: Float? = null
        set(value) { field = value; invalidate() }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val head = RectF()
    private val outer = RectF()
    private val mouth = RectF()
    private val startTime = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = if (animate) (System.currentTimeMillis() - startTime) / 1000f else 0.4f
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        val base = when (mode) {
            Mode.OFF -> Color.rgb(105, 112, 122)
            Mode.WORKING -> Color.rgb(255, 190, 92)
            else -> Color.rgb(76, 218, 255)
        }
        val glow = if (mode == Mode.OFF) 0.45f else 1f

        // Scanner rings around the face.
        if (mode == Mode.LISTENING) {
            stroke.strokeWidth = r * 0.018f
            for (i in 0 until 3) {
                val p = (t * 0.65f + i / 3f) % 1f
                stroke.color = withAlpha(base, (115 * (1f - p)).toInt())
                canvas.drawCircle(cx, cy, r * (0.62f + 0.34f * p), stroke)
            }
        } else if (mode == Mode.WORKING) {
            stroke.strokeWidth = r * 0.025f
            stroke.color = withAlpha(base, 55)
            canvas.drawCircle(cx, cy, r * 0.88f, stroke)
            stroke.color = withAlpha(base, 230)
            outer.set(cx - r * 0.88f, cy - r * 0.88f, cx + r * 0.88f, cy + r * 0.88f)
            canvas.drawArc(outer, t * 230f, 92f, false, stroke)
        } else {
            stroke.strokeWidth = r * 0.012f
            stroke.color = withAlpha(base, (45 * glow).toInt())
            canvas.drawCircle(cx, cy, r * (0.83f + 0.02f * sin(t * 1.4f)), stroke)
        }

        // Face silhouette.
        val breathe = if (mode == Mode.IDLE && !speaking) 1f + 0.012f * sin(t * 1.8f) else 1f
        val faceW = r * 0.92f * breathe
        val faceH = r * 1.18f * breathe
        head.set(cx - faceW * 0.5f, cy - faceH * 0.48f, cx + faceW * 0.5f, cy + faceH * 0.48f)
        fill.color = withAlpha(base, (15 * glow).toInt())
        canvas.drawOval(head, fill)
        stroke.strokeWidth = r * 0.025f
        stroke.color = withAlpha(base, (225 * glow).toInt())
        canvas.drawOval(head, stroke)

        // Brows and eyes.
        val eyeY = cy - r * 0.12f
        val eyeDx = r * 0.22f
        stroke.strokeWidth = r * 0.035f
        stroke.color = withAlpha(base, (220 * glow).toInt())
        canvas.drawLine(cx - eyeDx - r * 0.09f, eyeY - r * 0.10f, cx - eyeDx + r * 0.09f, eyeY - r * 0.10f, stroke)
        canvas.drawLine(cx + eyeDx - r * 0.09f, eyeY - r * 0.10f, cx + eyeDx + r * 0.09f, eyeY - r * 0.10f, stroke)
        fill.color = withAlpha(base, (245 * glow).toInt())
        canvas.drawCircle(cx - eyeDx, eyeY, r * 0.045f, fill)
        canvas.drawCircle(cx + eyeDx, eyeY, r * 0.045f, fill)

        // Minimal nose bridge.
        stroke.strokeWidth = r * 0.018f
        stroke.color = withAlpha(base, (125 * glow).toInt())
        canvas.drawLine(cx, eyeY + r * 0.04f, cx - r * 0.035f, cy + r * 0.12f, stroke)
        canvas.drawLine(cx - r * 0.035f, cy + r * 0.12f, cx + r * 0.045f, cy + r * 0.12f, stroke)

        // Mouth opens and closes while the voice engine is speaking.
        val measured = speechLevel?.coerceIn(0f, 1f)
        val open = if (speaking && animate) {
            if (measured != null && measured > 0.015f) 0.025f + measured * 0.15f
            else 0.035f + abs(sin(t * 12.5f)) * 0.105f
        } else 0.018f
        mouth.set(cx - r * 0.16f, cy + r * 0.25f - r * open * 0.5f,
            cx + r * 0.16f, cy + r * 0.25f + r * open * 0.5f)
        fill.color = withAlpha(base, if (speaking) 220 else 150)
        canvas.drawRoundRect(mouth, r * 0.08f, r * 0.08f, fill)

        if (animate && isAttachedToWindow && mode != Mode.OFF || animate && isAttachedToWindow && speaking) {
            postInvalidateOnAnimation()
        }
    }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
