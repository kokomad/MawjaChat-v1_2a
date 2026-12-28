package com.khader.mawjachat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import com.khader.mawjachat.R

/** Metallic ring with a glowing sound wave, as in the reference design. */
class LogoView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent = context.themeColor(R.attr.mawjaAccent)
    private val bars = floatArrayOf(0.16f, 0.34f, 0.58f, 0.88f, 0.5f, 0.74f, 0.3f, 0.52f, 0.2f)

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f * 0.96f

        paint.style = Paint.Style.FILL
        paint.shader = SweepGradient(
            cx, cy,
            intArrayOf(0xFF9AA0A6.toInt(), 0xFF2A2D31.toInt(), 0xFFD0D4D8.toInt(), 0xFF2A2D31.toInt(), 0xFF9AA0A6.toInt()),
            null
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        paint.color = Color.rgb(8, 10, 12)
        canvas.drawCircle(cx, cy, r * 0.82f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.05f
        paint.color = accent
        canvas.drawCircle(cx, cy, r * 0.78f, paint)

        val gap = r * 0.15f
        val startX = cx - gap * (bars.size - 1) / 2f
        paint.strokeCap = Paint.Cap.ROUND
        bars.forEachIndexed { i, hFrac ->
            val x = startX + i * gap
            val half = r * 0.62f * hFrac
            paint.strokeWidth = r * 0.14f
            paint.color = (accent and 0x00FFFFFF) or 0x33000000
            canvas.drawLine(x, cy - half, x, cy + half, paint)      // glow
            paint.strokeWidth = r * 0.07f
            paint.color = accent
            canvas.drawLine(x, cy - half, x, cy + half, paint)
        }
    }
}
