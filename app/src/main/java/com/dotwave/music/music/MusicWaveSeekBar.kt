package com.dotwave.music.music

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom Material 3 Expressive / Apple / Nothing SeekBar supporting 4 live styles:
 * - "m3_wavy": Animated Material 3 squiggle wave for active elapsed track + vertical pill thumb
 * - "m3_pill": Material 3 thick active bar + gap + tall pill handle
 * - "apple_bar": Sleek Apple Music smooth rounded track
 * - "nothing_dots": Solid elapsed + red/accent dot + dotted remaining line
 */
class MusicWaveSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var progress: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, max)
            if (field != clamped && !isDragging) {
                field = clamped
                invalidate()
            }
        }

    var bufferedProgress: Int = 0
        set(value) {
            val clamped = value.coerceIn(0, max)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    var max: Int = 1000
        set(value) {
            field = value.coerceAtLeast(1)
            invalidate()
        }

    var seekStyle: String = "nothing_dots"
        set(value) {
            field = value
            invalidate()
        }

    var isPlayingActive: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                if (value && seekStyle == "m3_wavy") {
                    postInvalidateOnAnimation()
                } else {
                    invalidate()
                }
            }
        }

    var activeColor: Int = Color.parseColor("#FF2E54")
        set(value) {
            field = value
            invalidate()
        }

    var trackColor: Int = Color.parseColor("#4DFFFFFF")
        set(value) {
            field = value
            invalidate()
        }

    var thumbColor: Int = Color.WHITE
        set(value) {
            field = value
            invalidate()
        }

    var onSeekListener: ((progress: Int, fromUser: Boolean, isFinished: Boolean) -> Unit)? = null

    private var isDragging = false
    private var dragProgress = 0
    private var wavePhase = 0f
    private var lastFrameNs = 0L

    private val dp = resources.displayMetrics.density
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val wavePath = Path()
    private val tempRect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH = (32 * dp).toInt()
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cy = h / 2f
        val pad = 8f * dp
        val usableW = (w - pad * 2f).coerceAtLeast(1f)
        val shown = if (isDragging) dragProgress else progress
        val frac = (shown.toFloat() / max.toFloat()).coerceIn(0f, 1f)
        val thumbX = pad + usableW * frac

        when (seekStyle) {
            "apple_bar" -> drawAppleBar(canvas, cy, pad, w - pad, thumbX)
            "nothing_dots" -> drawNothingDots(canvas, cy, pad, w - pad, thumbX)
            "m3_pill" -> drawM3Pill(canvas, cy, pad, w - pad, thumbX)
            else -> drawM3Wavy(canvas, cy, pad, w - pad, thumbX)
        }

        if (isPlayingActive && seekStyle == "m3_wavy" && isAttachedToWindow) {
            val now = System.nanoTime()
            val dt = if (lastFrameNs == 0L) 0.016f else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastFrameNs = now
            wavePhase = ((wavePhase + dt * 4.4f) % (2f * PI.toFloat()))
            postInvalidateOnAnimation()
        } else {
            lastFrameNs = 0L
        }
    }

    private fun drawM3Wavy(canvas: Canvas, cy: Float, startX: Float, endX: Float, thumbX: Float) {
        val activeStroke = 2.8f * dp
        val gap = if (isDragging) 6.5f * dp else 4.5f * dp
        val amp = if (isPlayingActive) 2.8f * dp else 1.0f * dp
        val waveLen = 20f * dp

        // Inactive straight track
        val inStart = (thumbX + gap).coerceAtMost(endX)
        if (inStart < endX) {
            fillPaint.color = trackColor
            tempRect.set(inStart, cy - 1.6f * dp, endX, cy + 1.6f * dp)
            canvas.drawRoundRect(tempRect, 1.6f * dp, 1.6f * dp, fillPaint)
            val bufFrac = (bufferedProgress.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            val bufX = startX + (endX - startX) * bufFrac
            if (bufX > inStart) {
                fillPaint.color = ColorUtils.setAlphaComponent(activeColor, 85)
                tempRect.set(inStart, cy - 1.6f * dp, bufX.coerceAtMost(endX), cy + 1.6f * dp)
                canvas.drawRoundRect(tempRect, 1.6f * dp, 1.6f * dp, fillPaint)
            }
        }

        // Active wavy squiggle path
        val actEnd = (thumbX - gap).coerceAtLeast(startX)
        if (actEnd > startX + 1f) {
            activePaint.color = activeColor
            activePaint.strokeWidth = activeStroke
            wavePath.reset()
            val step = (2f * dp).coerceAtLeast(2f)
            var x = startX
            var first = true
            while (x <= actEnd) {
                val edgeFade = ((x - startX) / (8f * dp)).coerceIn(0f, 1f) *
                    ((actEnd - x) / (6f * dp)).coerceIn(0f, 1f)
                val y = cy + sin(((x - startX) / waveLen) * (2f * PI.toFloat()) - wavePhase) * amp * edgeFade
                if (first) {
                    wavePath.moveTo(x, y)
                    first = false
                } else {
                    wavePath.lineTo(x, y)
                }
                x += step
            }
            wavePath.lineTo(actEnd, cy)
            canvas.drawPath(wavePath, activePaint)
        }

        // Refined Material 3 pill thumb handle
        val thumbW = if (isDragging) 4.8f * dp else 3.5f * dp
        val thumbH = if (isDragging) 18f * dp else 14f * dp
        fillPaint.color = thumbColor
        tempRect.set(thumbX - thumbW / 2f, cy - thumbH / 2f, thumbX + thumbW / 2f, cy + thumbH / 2f)
        canvas.drawRoundRect(tempRect, thumbW / 2f, thumbW / 2f, fillPaint)
    }

    private fun drawM3Pill(canvas: Canvas, cy: Float, startX: Float, endX: Float, thumbX: Float) {
        val gap = 5f * dp
        val trackH = 4.2f * dp

        val inStart = (thumbX + gap).coerceAtMost(endX)
        if (inStart < endX) {
            fillPaint.color = trackColor
            tempRect.set(inStart, cy - trackH / 2f, endX, cy + trackH / 2f)
            canvas.drawRoundRect(tempRect, trackH / 2f, trackH / 2f, fillPaint)
        }

        val actEnd = (thumbX - gap).coerceAtLeast(startX)
        if (actEnd > startX) {
            fillPaint.color = activeColor
            tempRect.set(startX, cy - trackH / 2f, actEnd, cy + trackH / 2f)
            canvas.drawRoundRect(tempRect, trackH / 2f, trackH / 2f, fillPaint)
        }

        val thumbW = if (isDragging) 4.8f * dp else 3.6f * dp
        val thumbH = if (isDragging) 18f * dp else 14.5f * dp
        fillPaint.color = thumbColor
        tempRect.set(thumbX - thumbW / 2f, cy - thumbH / 2f, thumbX + thumbW / 2f, cy + thumbH / 2f)
        canvas.drawRoundRect(tempRect, thumbW / 2f, thumbW / 2f, fillPaint)
    }

    private fun drawAppleBar(canvas: Canvas, cy: Float, startX: Float, endX: Float, thumbX: Float) {
        val barH = if (isDragging) 6f * dp else 3.8f * dp
        fillPaint.color = trackColor
        tempRect.set(startX, cy - barH / 2f, endX, cy + barH / 2f)
        canvas.drawRoundRect(tempRect, barH / 2f, barH / 2f, fillPaint)

        val bufFrac = (bufferedProgress.toFloat() / max.toFloat()).coerceIn(0f, 1f)
        val bufX = startX + (endX - startX) * bufFrac
        if (bufX > startX + barH) {
            fillPaint.color = ColorUtils.setAlphaComponent(thumbColor, 85)
            tempRect.set(startX, cy - barH / 2f, bufX.coerceAtMost(endX), cy + barH / 2f)
            canvas.drawRoundRect(tempRect, barH / 2f, barH / 2f, fillPaint)
        }

        val actEnd = thumbX.coerceAtLeast(startX + barH)
        fillPaint.color = thumbColor
        tempRect.set(startX, cy - barH / 2f, actEnd.coerceAtMost(endX), cy + barH / 2f)
        canvas.drawRoundRect(tempRect, barH / 2f, barH / 2f, fillPaint)
        if (isDragging) {
            canvas.drawCircle(thumbX, cy, 6.5f * dp, fillPaint)
        }
    }

    private fun drawNothingDots(canvas: Canvas, cy: Float, startX: Float, endX: Float, thumbX: Float) {
        val spacing = 7.5f * dp
        // Full dot-matrix track: active dots before thumb, dim dots after thumb
        var dx = startX
        while (dx <= endX) {
            val isBefore = dx <= thumbX
            if (isBefore) {
                fillPaint.color = thumbColor
                canvas.drawCircle(dx, cy, 2.0f * dp, fillPaint)
            } else {
                fillPaint.color = ColorUtils.setAlphaComponent(trackColor, 185)
                canvas.drawCircle(dx, cy, 1.55f * dp, fillPaint)
            }
            dx += spacing
        }

        // Signature Nothing Red thumb dot with subtle outer halo
        fillPaint.color = ColorUtils.setAlphaComponent(activeColor, 64)
        canvas.drawCircle(thumbX, cy, if (isDragging) 11f * dp else 8.5f * dp, fillPaint)

        fillPaint.color = activeColor
        canvas.drawCircle(thumbX, cy, if (isDragging) 7.0f * dp else 5.2f * dp, fillPaint)

        fillPaint.color = thumbColor
        canvas.drawCircle(thumbX, cy, if (isDragging) 2.2f * dp else 1.6f * dp, fillPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pad = 8f * dp
        val usableW = (width - pad * 2f).coerceAtLeast(1f)
        val frac = ((event.x - pad) / usableW).coerceIn(0f, 1f)
        val computed = (frac * max).toInt().coerceIn(0, max)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isDragging = true
                dragProgress = computed
                invalidate()
                onSeekListener?.invoke(dragProgress, true, false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                dragProgress = computed
                invalidate()
                onSeekListener?.invoke(dragProgress, true, false)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                progress = computed
                invalidate()
                onSeekListener?.invoke(computed, true, true)
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
