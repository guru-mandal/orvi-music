package com.dotwave.music.music

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.sin
import kotlin.random.Random

/**
 * Custom Nothing-OS inspired Dot-Matrix Audio Visualizer & LED Widget View.
 * Renders a perforated dot-matrix canvas (Dark or Light) with animated active equalizer dots
 * and signature Nothing Red (#D71921) peak indicators.
 */
class NothingDotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density
    private val cols = 22
    private val rows = 7
    private val bars = FloatArray(cols) { 0.25f }
    private val targets = FloatArray(cols) { 0.35f }
    private val peaks = IntArray(cols) { 1 }
    private var phase = 0f

    var isPlayingActive: Boolean = false
        set(value) {
            field = value
            if (value) postInvalidateOnAnimation() else invalidate()
        }

    var ledRedColor: Int = Color.parseColor("#D71921")
    var dotActiveColor: Int = Color.WHITE
    var dotDimColor: Int = Color.parseColor("#24242C")
    var cardFillColor: Int = Color.parseColor("#0D0D10")
    var cardStrokeColor: Int = Color.parseColor("#2B2B33")

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * dp
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun applyTheme(theme: MusicTheme) {
        ledRedColor = Color.parseColor("#D71921")
        if (theme.isLight) {
            cardFillColor = Color.parseColor("#FFFFFF")
            cardStrokeColor = Color.parseColor("#D4D4DE")
            dotActiveColor = Color.parseColor("#0A0A0C")
            dotDimColor = Color.parseColor("#E3E3EC")
        } else {
            cardFillColor = Color.parseColor("#0D0D10")
            cardStrokeColor = Color.parseColor("#2A2A32")
            dotActiveColor = Color.WHITE
            dotDimColor = Color.parseColor("#24242C")
        }
        invalidate()
    }

    fun seedFromTrackKey(key: String) {
        val rng = Random(key.hashCode())
        for (i in 0 until cols) {
            targets[i] = 0.22f + rng.nextFloat() * 0.65f
            bars[i] = targets[i] * 0.7f
            peaks[i] = (bars[i] * rows).toInt().coerceIn(0, rows - 1)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val corner = 18f * dp
        bgPaint.color = cardFillColor
        canvas.drawRoundRect(0f, 0f, w, h, corner, corner, bgPaint)

        strokePaint.color = cardStrokeColor
        val halfS = strokePaint.strokeWidth / 2f
        canvas.drawRoundRect(halfS, halfS, w - halfS, h - halfS, corner, corner, strokePaint)

        // Top-left Nothing Red recording/live dot
        val padX = 14f * dp
        val padY = 12f * dp
        dotPaint.color = if (isPlayingActive) ledRedColor else dotDimColor
        canvas.drawCircle(padX + 3f * dp, padY, 3.2f * dp, dotPaint)

        val gridLeft = padX + 14f * dp
        val gridRight = w - padX
        val gridTop = 8f * dp
        val gridBottom = h - 8f * dp
        val cellW = ((gridRight - gridLeft) / cols.toFloat()).coerceAtLeast(4f * dp)
        val cellH = ((gridBottom - gridTop) / rows.toFloat()).coerceAtLeast(4f * dp)
        val dotR = (minOf(cellW, cellH) * 0.27f).coerceIn(1.5f * dp, 3.4f * dp)

        for (c in 0 until cols) {
            if (isPlayingActive) {
                val wave = 0.5f + 0.5f * sin(phase + c * 0.48f)
                val nextTarget = (0.20f + 0.78f * wave).coerceIn(0.14f, 1.0f)
                bars[c] += (nextTarget - bars[c]) * 0.24f
            } else {
                bars[c] += (0.16f - bars[c]) * 0.14f
            }
            val litCount = (bars[c] * rows).toInt().coerceIn(0, rows)
            val peakRow = (rows - litCount).coerceIn(0, rows - 1)
            peaks[c] = peakRow

            val cx = gridLeft + c * cellW + cellW / 2f
            for (r in 0 until rows) {
                val cy = gridTop + r * cellH + cellH / 2f
                val activeRow = r >= rows - litCount
                dotPaint.color = when {
                    litCount > 0 && r == peakRow && isPlayingActive -> ledRedColor
                    activeRow -> dotActiveColor
                    else -> dotDimColor
                }
                canvas.drawCircle(cx, cy, dotR, dotPaint)
            }
        }

        if (isPlayingActive) {
            phase += 0.18f
            postInvalidateOnAnimation()
        }
    }
}

/**
 * Nothing-OS dotted circular/pill border drawable for dot-matrix widget controls.
 */
class DotBorderDrawable(
    private val fillColor: Int,
    private val dotStrokeColor: Int,
    private val radiusDp: Float,
    private val density: Float,
    private val dotSizeDp: Float = 2f,
    private val dotGapDp: Float = 4f
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = dotStrokeColor
        strokeWidth = dotSizeDp * density
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(0.5f * density, dotGapDp * density), 0f)
    }
    private val rect = RectF()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val inset = strokePaint.strokeWidth
        rect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
    }

    override fun draw(canvas: Canvas) {
        val r = if (radiusDp >= 999f) minOf(rect.width(), rect.height()) / 2f else radiusDp * density
        canvas.drawRoundRect(rect, r, r, fillPaint)
        canvas.drawRoundRect(rect, r, r, strokePaint)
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
 * Perforated Nothing-OS dot-grid surface background for cards, widgets & telemetry panels.
 */
class DotGridCardDrawable(
    private val fillColor: Int,
    private val strokeColor: Int,
    private val dotColor: Int,
    private val radiusDp: Float,
    private val density: Float
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = strokeColor
        strokeWidth = 1.1f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ColorUtils.setAlphaComponent(dotColor, 36)
    }
    private val rect = RectF()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val inset = strokePaint.strokeWidth / 2f
        rect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
    }

    override fun draw(canvas: Canvas) {
        val r = radiusDp * density
        canvas.drawRoundRect(rect, r, r, fillPaint)
        val step = 12f * density
        val dotR = 1.05f * density
        var y = rect.top + step
        while (y < rect.bottom - step * 0.5f) {
            var x = rect.left + step
            while (x < rect.right - step * 0.5f) {
                canvas.drawCircle(x, y, dotR, dotPaint)
                x += step
            }
            y += step
        }
        canvas.drawRoundRect(rect, r, r, strokePaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        dotPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        dotPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
