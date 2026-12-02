package com.jarvis.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * Animated mechanical Jarvis face inspired by a futuristic armored AI.
 * Keeps the existing service modes and speech-level interface so the face
 * remains synchronized with the voice pipeline already used by HomeFragment.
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
    private val head = Path()
    private val plate = Path()
    private val leftEye = Path()
    private val rightEye = Path()
    private val jaw = Path()
    private val bounds = RectF()
    private val startTime = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = if (animate) (System.currentTimeMillis() - startTime) / 1000f else 0.4f
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        if (r <= 0f) return

        val active = mode != Mode.OFF
        val power = when (mode) {
            Mode.OFF -> 0.38f
            Mode.WORKING -> 0.82f
            Mode.LISTENING -> 1f
            Mode.IDLE -> 0.76f
        }
        val pulse = if (active && animate) 0.5f + 0.5f * sin(t * 2.2f) else 0.25f
        val blue = Color.rgb(45, 190, 255)
        val red = Color.rgb(150, 35, 48)
        val steel = Color.rgb(104, 122, 143)
        val dark = Color.rgb(17, 25, 39)

        // Outer reactor rings and mode feedback.
        stroke.strokeWidth = r * 0.018f
        stroke.color = alpha(blue, (42 + 75 * power).toInt())
        canvas.drawCircle(cx, cy, r * 0.91f, stroke)
        bounds.set(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f)
        stroke.strokeWidth = r * 0.025f
        stroke.color = alpha(blue, (90 + 150 * pulse * power).toInt())
        val sweep = if (mode == Mode.WORKING && animate) t * 150f else -38f
        canvas.drawArc(bounds, sweep, if (mode == Mode.LISTENING) 260f else 105f, false, stroke)
        if (mode == Mode.LISTENING) {
            for (i in 0..2) {
                val p = (t * 0.55f + i / 3f) % 1f
                stroke.strokeWidth = r * 0.012f
                stroke.color = alpha(blue, (100 * (1f - p)).toInt())
                canvas.drawCircle(cx, cy, r * (0.72f + 0.19f * p), stroke)
            }
        }

        // Angular armored helmet silhouette.
        val breathe = if (mode == Mode.IDLE && !speaking && animate) 1f + 0.006f * sin(t * 1.5f) else 1f
        canvas.save()
        canvas.scale(breathe, breathe, cx, cy)
        head.reset()
        head.moveTo(cx, cy - r * 0.78f)
        head.cubicTo(cx + r * 0.42f, cy - r * 0.78f, cx + r * 0.66f, cy - r * 0.48f, cx + r * 0.62f, cy - r * 0.08f)
        head.lineTo(cx + r * 0.49f, cy + r * 0.49f)
        head.lineTo(cx + r * 0.25f, cy + r * 0.73f)
        head.lineTo(cx, cy + r * 0.80f)
        head.lineTo(cx - r * 0.25f, cy + r * 0.73f)
        head.lineTo(cx - r * 0.49f, cy + r * 0.49f)
        head.lineTo(cx - r * 0.62f, cy - r * 0.08f)
        head.cubicTo(cx - r * 0.66f, cy - r * 0.48f, cx - r * 0.42f, cy - r * 0.78f, cx, cy - r * 0.78f)
        head.close()
        fill.color = dark
        canvas.drawPath(head, fill)
        stroke.strokeWidth = r * 0.035f
        stroke.color = alpha(steel, (155 * power).toInt())
        canvas.drawPath(head, stroke)

        // Red side armor plates.
        plate.reset()
        plate.moveTo(cx - r * 0.55f, cy - r * 0.42f)
        plate.lineTo(cx - r * 0.39f, cy - r * 0.55f)
        plate.lineTo(cx - r * 0.34f, cy + r * 0.28f)
        plate.lineTo(cx - r * 0.49f, cy + r * 0.43f)
        plate.close()
        fill.color = red
        canvas.drawPath(plate, fill)
        canvas.save()
        canvas.scale(-1f, 1f, cx, cy)
        canvas.drawPath(plate, fill)
        canvas.restore()

        // Forehead reactor: concentric luminous core.
        fill.color = alpha(blue, (35 + 55 * pulse).toInt())
        canvas.drawCircle(cx, cy - r * 0.53f, r * 0.15f, fill)
        stroke.strokeWidth = r * 0.025f
        stroke.color = alpha(blue, (170 + 80 * pulse).toInt())
        canvas.drawCircle(cx, cy - r * 0.53f, r * 0.125f, stroke)
        fill.color = alpha(Color.rgb(190, 242, 255), (205 + 50 * pulse).toInt())
        canvas.drawCircle(cx, cy - r * 0.53f, r * 0.067f, fill)

        // Angular eye sockets and bright blue visor slits.
        val eyeY = cy - r * 0.12f
        for (side in -1..1 step 2) {
            val sideScale = side.toFloat()
            val eye = if (side < 0) leftEye else rightEye
            eye.reset()
            eye.apply {
                moveTo(cx + sideScale * r * 0.08f, eyeY - r * 0.045f)
                lineTo(cx + sideScale * r * 0.39f, eyeY - r * 0.105f)
                lineTo(cx + sideScale * r * 0.32f, eyeY + r * 0.035f)
                lineTo(cx + sideScale * r * 0.12f, eyeY + r * 0.025f)
                close()
            }
            fill.color = Color.rgb(5, 20, 36)
            canvas.drawPath(eye, fill)
            fill.color = alpha(blue, (150 + 105 * pulse * power).toInt())
            canvas.drawOval(
                cx + sideScale * r * 0.34f - r * 0.105f,
                eyeY - r * 0.025f,
                cx + sideScale * r * 0.34f + r * 0.105f,
                eyeY + r * 0.025f,
                fill,
            )
        }

        // Nose bridge and segmented lower face.
        stroke.strokeWidth = r * 0.024f
        stroke.color = alpha(steel, (170 * power).toInt())
        canvas.drawLine(cx, eyeY + r * 0.06f, cx, cy + r * 0.31f, stroke)
        jaw.reset()
        jaw.apply {
            moveTo(cx - r * 0.36f, cy + r * 0.34f)
            lineTo(cx - r * 0.22f, cy + r * 0.58f)
            lineTo(cx, cy + r * 0.66f)
            lineTo(cx + r * 0.22f, cy + r * 0.58f)
            lineTo(cx + r * 0.36f, cy + r * 0.34f)
        }
        stroke.strokeWidth = r * 0.045f
        stroke.color = alpha(steel, (190 * power).toInt())
        canvas.drawPath(jaw, stroke)

        // Mouth grille opens subtly with measured TTS level.
        val measured = speechLevel?.coerceIn(0f, 1f)
        val opening = if (speaking && animate) {
            if (measured != null && measured > 0.015f) 0.018f + measured * 0.075f
            else 0.022f + abs(sin(t * 12f)) * 0.055f
        } else 0.012f
        bounds.set(cx - r * 0.17f, cy + r * 0.405f, cx + r * 0.17f, cy + r * 0.405f + r * opening)
        fill.color = alpha(blue, if (speaking) 225 else 115)
        canvas.drawRoundRect(bounds, r * 0.025f, r * 0.025f, fill)
        stroke.strokeWidth = r * 0.012f
        stroke.color = alpha(steel, 170)
        for (i in -2..2) {
            val x = cx + i * r * 0.052f
            canvas.drawLine(x, cy + r * 0.39f, x, cy + r * 0.43f + r * opening, stroke)
        }

        // Small chin plate and side seams finish the armored mask.
        stroke.strokeWidth = r * 0.018f
        stroke.color = alpha(red, 205)
        canvas.drawLine(cx - r * 0.14f, cy + r * 0.63f, cx, cy + r * 0.69f, stroke)
        canvas.drawLine(cx, cy + r * 0.69f, cx + r * 0.14f, cy + r * 0.63f, stroke)
        canvas.restore()

        if (animate && isAttachedToWindow && (mode != Mode.OFF || speaking)) {
            postInvalidateOnAnimation()
        }
    }

    private fun alpha(color: Int, value: Int) =
        Color.argb(value.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
