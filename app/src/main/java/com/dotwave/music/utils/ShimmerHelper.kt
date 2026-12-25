package com.dotwave.music.utils
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.dotwave.music.theme.*

class ShimmerSkeletonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var cornerDp: Float = 14f

    constructor(context: Context, cornerDp: Float) : this(context) {
        this.cornerDp = cornerDp
    }

    private val theme = ThemeManager.current(context)
    private val dp = resources.displayMetrics.density
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaderMatrix = Matrix()
    private var gradient: LinearGradient? = null
    private var phase = -1f
    private var animator: ValueAnimator? = null

    private val baseColor = theme.surfaceColor
    private val highlightColor = if (theme.isLight) {
        ColorUtils.blendARGB(theme.surfaceColor, theme.accentColor, 0.14f)
    } else {
        ColorUtils.blendARGB(theme.elevatedColor, theme.accentColor, 0.20f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0) return
        gradient = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(baseColor, highlightColor, baseColor),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.shader = gradient
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startShimmer()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    private fun startShimmer() {
        if (animator != null) return
        animator = ValueAnimator.ofFloat(-1f, 2f).apply {
            duration = 1250L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                phase = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        gradient?.let { grad ->
            shaderMatrix.setTranslate(w * phase, 0f)
            grad.setLocalMatrix(shaderMatrix)
        }
        rect.set(0f, 0f, w, h)
        val r = cornerDp * dp
        canvas.drawRoundRect(rect, r, r, paint)
    }
}

object ShimmerHelper {

    fun buildHomeSkeleton(context: Context): LinearLayout {
        val dp = context.resources.displayMetrics.density
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt(), (24 * dp).toInt())
        }

        // Story / OTT Hub skeleton strip
        val hubRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (18 * dp).toInt()
            }
        }
        repeat(5) { idx ->
            hubRow.addView(ShimmerSkeletonView(context, 16f).apply {
                layoutParams = LinearLayout.LayoutParams((62 * dp).toInt(), (62 * dp).toInt()).apply {
                    if (idx < 4) marginEnd = (10 * dp).toInt()
                }
            })
        }
        container.addView(hubRow)

        // Two section titles + horizontal poster skeletons
        repeat(2) { secIdx ->
            container.addView(ShimmerSkeletonView(context, 8f).apply {
                layoutParams = LinearLayout.LayoutParams((160 * dp).toInt(), (18 * dp).toInt()).apply {
                    bottomMargin = (12 * dp).toInt()
                    if (secIdx > 0) topMargin = (20 * dp).toInt()
                }
            })

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            repeat(3) { cardIdx ->
                row.addView(ShimmerSkeletonView(context, 14f).apply {
                    layoutParams = LinearLayout.LayoutParams((114 * dp).toInt(), (166 * dp).toInt()).apply {
                        if (cardIdx < 2) marginEnd = (10 * dp).toInt()
                    }
                })
            }
            container.addView(row)
        }

        return container
    }

    fun buildEpisodeSkeletons(context: Context, count: Int = 4): LinearLayout {
        val dp = context.resources.displayMetrics.density
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        repeat(count) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (12 * dp).toInt()
                }
            }
            row.addView(ShimmerSkeletonView(context, 10f).apply {
                layoutParams = LinearLayout.LayoutParams((132 * dp).toInt(), (76 * dp).toInt())
            })
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (12 * dp).toInt()
                }
            }
            textCol.addView(ShimmerSkeletonView(context, 6f).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (16 * dp).toInt()
                ).apply {
                    bottomMargin = (8 * dp).toInt()
                }
            })
            textCol.addView(ShimmerSkeletonView(context, 6f).apply {
                layoutParams = LinearLayout.LayoutParams((110 * dp).toInt(), (12 * dp).toInt())
            })
            row.addView(textCol)
            col.addView(row)
        }
        return col
    }
}
