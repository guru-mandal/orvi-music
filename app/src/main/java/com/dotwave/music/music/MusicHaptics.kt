package com.dotwave.music.music

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Reliable tactile haptic engine with FLAG_IGNORE_VIEW_SETTING and Vibrator fallback
 * so controls always feel responsive across all Android devices.
 */
object MusicHaptics {

    fun tick(view: View?) {
        val v = view ?: return
        if (!isEnabled(v.context)) return
        val ok = runCatching {
            @Suppress("DEPRECATION")
            v.performHapticFeedback(
                HapticFeedbackConstants.CLOCK_TICK,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }.getOrDefault(false)
        if (!ok) vibratePulse(v.context, 10L, 65)
    }

    fun click(view: View?) {
        val v = view ?: return
        if (!isEnabled(v.context)) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.KEYBOARD_PRESS
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            v.performHapticFeedback(
                code,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }.getOrDefault(false)
        if (!ok) vibratePulse(v.context, 16L, 115)
    }

    fun confirm(view: View?) {
        val v = view ?: return
        if (!isEnabled(v.context)) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            v.performHapticFeedback(
                code,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING or HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }.getOrDefault(false)
        if (!ok) vibratePulse(v.context, 24L, 165)
    }

    @Suppress("DEPRECATION")
    private fun vibratePulse(ctx: Context, ms: Long, amp: Int) {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255)))
            } else {
                vib.vibrate(ms)
            }
        }
    }

    private fun isEnabled(ctx: Context): Boolean = MusicThemeManager.getHapticsEnabled(ctx)
}
