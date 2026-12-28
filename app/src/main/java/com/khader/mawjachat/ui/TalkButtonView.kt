package com.khader.mawjachat.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.khader.mawjachat.R

/** Round metallic hold-to-talk button with a glowing ring. */
class TalkButtonView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = context.themeColor(R.attr.mawjaAccent2)
    private var pulse = 0f
    private var animator: ValueAnimator? = null

    var recording: Boolean = false
        set(value) {
            field = value
            if (value) startPulse() else stopPulse()
            invalidate()
        }

    private fun startPulse() {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = LinearInterpolator()
            addUpdateListener {
                pulse = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopPulse() {
        animator?.cancel()
        animator = null
        pulse = 0f
    }

    override fun onDetachedFromWindow() {
        stopPulse()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = (ring and 0x00FFFFFF) or ((if (recording) 90 + (pulse * 70).toInt() else 55) shl 24)
        canvas.drawCircle(cx, cy, r * (if (recording) 0.96f + pulse * 0.04f else 0.96f), paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.07f
        paint.color = ring
        canvas.drawCircle(cx, cy, r * 0.84f, paint)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.25f, r * 0.9f,
            intArrayOf(0xFFEDEFF1.toInt(), 0xFFAEB3B9.toInt(), 0xFF6D7278.toInt()),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.76f, paint)
        paint.shader = null

        paint.color = Color.rgb(32, 35, 38)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = r * 0.2f
        val lines = if (recording) listOf("جاري", "التسجيل", "أفلت للإرسال") else listOf("اضغط", "مطولاً", "للتحدث")
        val lh = paint.textSize * 1.3f
        lines.forEachIndexed { i, t ->
            canvas.drawText(t, cx, cy + (i - (lines.size - 1) / 2f) * lh + paint.textSize * 0.35f, paint)
        }
    }
}
