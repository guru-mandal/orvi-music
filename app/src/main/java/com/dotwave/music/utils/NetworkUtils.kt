package com.dotwave.music.utils
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.dotwave.music.R
import com.dotwave.music.theme.*

object NetworkUtils {

    fun isOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.isConnected == true
            }
        } catch (_: Exception) {
            true
        }
    }

    fun showNoInternetDialog(
        activity: AppCompatActivity,
        message: String = "Internet connection band hai. Wi-Fi ya Mobile Data on karke dubara try karein, ya apni Offline Downloads dekhein.",
        onRetry: (() -> Unit)? = null,
        onOpenDownloads: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val theme = ThemeManager.current(activity)
        val dp = activity.resources.displayMetrics.density
        val dialog = BottomSheetDialog(activity)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val r = 24f * dp
            background = GradientDrawable().apply {
                setColor(ThemeManager.modalSurfaceColor(theme))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setStroke((1f * dp).toInt().coerceAtLeast(1), theme.strokeColor)
            }
            setPadding((20 * dp).toInt(), (14 * dp).toInt(), (20 * dp).toInt(), (26 * dp).toInt())
        }

        val handle = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (4 * dp).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * dp).toInt()
            }
            background = ThemeManager.pillDrawable(theme.strokeColor, Color.TRANSPARENT, 4f, dp)
        }
        root.addView(handle)

        val badgeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * dp).toInt()
            }
        }

        val badge = TextView(activity).apply {
            text = "OFFLINE • NO INTERNET"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 10.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
            background = ThemeManager.pillDrawable(
                ColorUtils.setAlphaComponent(Color.parseColor("#EF4444"), 38),
                Color.parseColor("#EF4444"),
                10f,
                dp
            )
        }
        badgeRow.addView(badge)
        root.addView(badgeRow)

        val titleTv = TextView(activity).apply {
            text = "No Internet Connection"
            setTextColor(theme.primaryTextColor)
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(titleTv)

        val msgTv = TextView(activity).apply {
            text = message
            setTextColor(theme.mutedTextColor)
            textSize = 13.5f
            setLineSpacing(4f, 1f)
            setPadding(0, (8 * dp).toInt(), 0, (18 * dp).toInt())
        }
        root.addView(msgTv)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        if (onOpenDownloads != null) {
            val dlBtn = TextView(activity).apply {
                text = "⬇  My Downloads"
                setTextColor(theme.primaryTextColor)
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((16 * dp).toInt(), (13 * dp).toInt(), (16 * dp).toInt(), (13 * dp).toInt())
                background = ThemeManager.pillDrawable(theme.elevatedColor, theme.strokeColor, 14f, dp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (10 * dp).toInt()
                }
                setOnClickListener {
                    dialog.dismiss()
                    onOpenDownloads()
                }
            }
            btnRow.addView(dlBtn)
        }

        val retryBtn = TextView(activity).apply {
            text = if (onRetry != null) "↻  Retry" else "OK"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding((20 * dp).toInt(), (13 * dp).toInt(), (20 * dp).toInt(), (13 * dp).toInt())
            background = ThemeManager.ctaDrawable(theme, 14f, dp)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                dialog.dismiss()
                onRetry?.invoke()
            }
        }
        btnRow.addView(retryBtn)
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
                sheet.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(sheet).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }
}
