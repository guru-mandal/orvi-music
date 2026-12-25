package com.dotwave.music.music

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Interactive multi-bar audio spectrum waveform visualizer for Spectrum Aura & Multi-Style Now Playing.
 * Gently animates organic bar heights while audio plays and allows direct scrub/seek touch gestures.
 */
class SpectrumWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onSeekFractionChanged: ((fraction: Float, fromUserEnd: Boolean) -> Unit)? = null

    private val barCount = 46
    private val baseAmplitudes = FloatArray(barCount) { idx ->
        val wave = sin(idx * 0.48) * 0.28 + sin(idx * 0.93) * 0.18 + 0.56
        wave.toFloat().coerceIn(0.20f, 1.0f)
    }

    private var progressFraction: Float = 0f
    private var playing: Boolean = false
    private var phase: Float = 0f
    private var playedStartColor: Int = Color.parseColor("#38BDF8")
    private var playedEndColor: Int = Color.parseColor("#E07A48")
    private var unplayedColor: Int = Color.parseColor("#4DFFFFFF")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barRect = RectF()
    private var isDragging = false

    fun setPalette(startColor: Int, endColor: Int, trackColor: Int) {
        playedStartColor = startColor
        playedEndColor = endColor
        unplayedColor = trackColor
        invalidate()
    }

    fun setProgressFraction(fraction: Float) {
        if (!isDragging) {
            progressFraction = fraction.coerceIn(0f, 1f)
            invalidate()
        }
    }

    fun setPlaying(isPlayingNow: Boolean) {
        if (playing == isPlayingNow) return
        playing = isPlayingNow
        if (playing) {
            removeCallbacks(animRunnable)
            postOnAnimation(animRunnable)
        } else {
            removeCallbacks(animRunnable)
            invalidate()
        }
    }

    fun seedFromTrackKey(key: String) {
        var h = key.hashCode()
        for (i in 0 until barCount) {
            h = h * 1664525 + 1013904223
            val n = ((h ushr 16) and 0xFF) / 255f
            val env = sin((i.toFloat() / barCount) * PI).toFloat()
            baseAmplitudes[i] = (0.22f + (n * 0.55f + env * 0.28f)).coerceIn(0.20f, 1.0f)
        }
        invalidate()
    }

    private val animRunnable = object : Runnable {
        override fun run() {
            if (!playing) return
            phase += 0.14f
            if (phase > 62.83f) phase = 0f
            invalidate()
            postOnAnimationDelayed(this, 42L)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(animRunnable)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return

        val slotW = w.toFloat() / barCount
        val barW = (slotW * 0.56f).coerceAtLeast(2f)
        val radius = barW / 2f
        val centerY = paddingTop + h / 2f
        val maxBarH = h * 0.90f
        val minBarH = h * 0.14f

        for (i in 0 until barCount) {
            val frac = (i + 0.5f) / barCount
            val pulse = if (playing) {
                0.76f + 0.24f * abs(sin(phase + i * 0.42f))
            } else {
                0.82f
            }
            val amp = (baseAmplitudes[i] * pulse).coerceIn(0.16f, 1.0f)
            val barH = (minBarH + (maxBarH - minBarH) * amp).coerceAtMost(h.toFloat())
            val left = paddingLeft + i * slotW + (slotW - barW) / 2f
            val top = centerY - barH / 2f
            val bottom = centerY + barH / 2f
            barRect.set(left, top, left + barW, bottom)

            paint.color = if (frac <= progressFraction) {
                ColorUtils.blendARGB(playedStartColor, playedEndColor, frac)
            } else {
                unplayedColor
            }
            canvas.drawRoundRect(barRect, radius, radius, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val usableW = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val frac = ((event.x - paddingLeft) / usableW.toFloat()).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isDragging = true
                progressFraction = frac
                onSeekFractionChanged?.invoke(frac, false)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                progressFraction = frac
                onSeekFractionChanged?.invoke(frac, false)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                isDragging = false
                progressFraction = frac
                onSeekFractionChanged?.invoke(frac, true)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
