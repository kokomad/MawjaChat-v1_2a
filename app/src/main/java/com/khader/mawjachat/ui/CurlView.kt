package com.khader.mawjachat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.khader.mawjachat.R

/** Page-curl corners (top-right and bottom-left) drawn above the content, like the wallpapers. */
class CurlView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val accent = context.themeColor(R.attr.mawjaAccent)
    private val accentDark = context.themeColor(R.attr.mawjaAccentDark)
    private val light = context.themeColor(R.attr.mawjaCurlLight)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w, h) * 0.25f

        drawCorner(canvas, w, s)
        canvas.save()
        canvas.rotate(180f, w / 2f, h / 2f)
        drawCorner(canvas, w, s)
        canvas.restore()
    }

    private fun drawCorner(canvas: Canvas, w: Float, s: Float) {
        // face of the page
        path.reset()
        path.moveTo(w - s, 0f)
        path.quadTo(w - s * 0.42f, s * 0.42f, w, s)
        path.lineTo(w, 0f)
        path.close()
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(w - s, 0f, w, s, accentDark, accent, Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)

        // lifted underside (lighter)
        path.reset()
        path.moveTo(w - s, 0f)
        path.quadTo(w - s * 0.42f, s * 0.42f, w, s)
        path.quadTo(w - s * 0.55f, s * 0.66f, w - s, 0f)
        path.close()
        paint.shader = LinearGradient(w - s, 0f, w, s, light, accent, Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)

        // soft shadow on the fold
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.argb(90, 0, 0, 0)
        path.reset()
        path.moveTo(w - s, 0f)
        path.quadTo(w - s * 0.55f, s * 0.66f, w, s)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }
}
