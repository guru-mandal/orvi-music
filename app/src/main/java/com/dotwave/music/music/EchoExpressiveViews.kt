package com.dotwave.music.music

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Echo / Material 3 Expressive scalloped Polygon Cookie shape drawable.
 * Mirrors the exact cosine-modulated polar cookie silhouette from Echo Music.
 */
class PolygonCookieDrawable(
    fillColor: Int,
    strokeColor: Int = Color.TRANSPARENT,
    strokeWidthPx: Float = 0f,
    private val sides: Int = 10,
    private val indent: Float = 0.082f
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = strokeColor
        strokeWidth = strokeWidthPx
    }

    private val path = Path()
    private val hasStroke = strokeColor != Color.TRANSPARENT && strokeWidthPx > 0f

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val maxR = (minOf(w, h) / 2f) - if (hasStroke) strokePaint.strokeWidth else 0f
        if (maxR <= 1f) return
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val steps = 120
        path.reset()
        for (i in 0..steps) {
            val angle = i * Math.PI * 2.0 / steps
            val r = maxR * (1.0 - indent + indent * cos(sides * angle)).toFloat()
            val x = cx + r * cos(angle).toFloat()
            val y = cy + r * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(path, fillPaint)
        if (hasStroke) {
            canvas.drawPath(path, strokePaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Echo Music circular mini-player playback ring drawn cleanly around circular album art.
 */
class CircularRingProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var progress: Int = 0
        set(value) {
            val c = value.coerceIn(0, max)
            if (field != c) {
                field = c
                invalidate()
            }
        }

    var max: Int = 1000
        set(value) {
            field = value.coerceAtLeast(1)
            invalidate()
        }

    var ringColor: Int = Color.parseColor("#FF2E54")
        set(value) {
            if (field != value) {
                field = value
                ringPaint.color = value
                invalidate()
            }
        }

    var trackColor: Int = Color.parseColor("#33FFFFFF")
        set(value) {
            if (field != value) {
                field = value
                trackPaint.color = value
                invalidate()
            }
        }

    var dotMatrixMode: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val strokePx = 2.6f * resources.displayMetrics.density
    private val rect = RectF()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        color = trackColor
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        strokeCap = Paint.Cap.ROUND
        color = ringColor
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = strokePx / 2f + 1f
        rect.set(inset, inset, width - inset, height - inset)
        if (rect.width() <= 2f || rect.height() <= 2f) return
        if (dotMatrixMode) {
            val cx = rect.centerX()
            val cy = rect.centerY()
            val radius = minOf(rect.width(), rect.height()) / 2f
            val totalDots = 24
            val activeCount = ((progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) * totalDots).toInt()
            val dotR = 1.45f * resources.displayMetrics.density
            for (i in 0 until totalDots) {
                val angle = Math.toRadians(-90.0 + (i * 360.0 / totalDots))
                val dx = cx + (radius * kotlin.math.cos(angle)).toFloat()
                val dy = cy + (radius * kotlin.math.sin(angle)).toFloat()
                dotPaint.color = if (i < activeCount) ringColor else trackColor
                canvas.drawCircle(dx, dy, if (i == activeCount - 1 && activeCount > 0) dotR * 1.25f else dotR, dotPaint)
            }
            return
        }
        canvas.drawOval(rect, trackPaint)
        val sweep = (progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) * 360f
        if (sweep > 0.5f) {
            canvas.drawArc(rect, -90f, sweep, false, ringPaint)
        }
    }
}
