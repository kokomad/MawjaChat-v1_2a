package com.khader.mawjachat.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import com.khader.mawjachat.R
import kotlin.math.ceil
import kotlin.math.max
import java.util.Random

/** Dark tiled background (like the reference screens). The crimson theme uses the supplied wallpaper. */
class BackdropView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cell = 30f * resources.displayMetrics.density
    private var wallpaper: Bitmap? = null

    init {
        if (ThemeManager.index(context) == 2) {
            try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                wallpaper = BitmapFactory.decodeResource(resources, R.drawable.bg_crimson, opts)
            } catch (_: Throwable) {
                wallpaper = null
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val bmp = wallpaper
        if (bmp != null) {
            val scale = max(w / bmp.width, h / bmp.height)
            val srcW = (w / scale).toInt()
            val srcH = (h / scale).toInt()
            val src = Rect((bmp.width - srcW) / 2, (bmp.height - srcH) / 2,
                (bmp.width + srcW) / 2, (bmp.height + srcH) / 2)
            canvas.drawBitmap(bmp, src, Rect(0, 0, width, height), paint)
            paint.color = Color.argb(120, 0, 0, 0)
            canvas.drawRect(0f, 0f, w, h, paint)
            return
        }
        canvas.drawColor(Color.rgb(10, 10, 12))
        val rnd = Random(11)
        val cols = ceil(w / cell).toInt()
        val rows = ceil(h / cell).toInt()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val shade = 16 + rnd.nextInt(26)
                paint.color = Color.rgb(shade, shade, shade + 2)
                canvas.drawRect(c * cell + 1f, r * cell + 1f, (c + 1) * cell - 1f, (r + 1) * cell - 1f, paint)
            }
        }
    }
}
