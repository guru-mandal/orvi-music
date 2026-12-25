package com.dotwave.music.utils

import android.content.Context
import android.content.res.Resources
import android.media.MediaCodecList
import android.os.Build

object DeviceMediaCapabilities {

    @Volatile
    private var cachedMaxHeight: Int = 0

    /**
     * Detects the highest video resolution height (2160, 1440, 1080, or 720)
     * actually supported by this phone's platform/hardware H.264 & HEVC decoders.
     */
    fun maxHardwareVideoHeight(): Int {
        if (cachedMaxHeight > 0) return cachedMaxHeight
        var maxH = 0
        try {
            val infos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            for (info in infos) {
                if (info.isEncoder) continue
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isSoftwareOnly) continue
                for (type in info.supportedTypes) {
                    if (!type.equals("video/avc", true) && !type.equals("video/hevc", true)) continue
                    val upperH = runCatching {
                        info.getCapabilitiesForType(type).videoCapabilities?.supportedHeights?.upper ?: 0
                    }.getOrDefault(0)
                    if (upperH > maxH) maxH = upperH
                }
            }
        } catch (_: Exception) {
        }
        val bucket = when {
            maxH >= 2160 -> 2160
            maxH >= 1440 -> 1440
            maxH >= 1080 -> 1080
            maxH >= 720 -> 720
            else -> 1080
        }
        cachedMaxHeight = bucket
        return bucket
    }

    /**
     * Physical display short-edge cap so 720p/1080p phones don't waste bandwidth or stall on heavy 12GB 4K HDR MKVs in Auto mode.
     */
    fun displayCapHeight(): Int {
        return try {
            val dm = Resources.getSystem().displayMetrics
            val shortPx = minOf(dm.widthPixels, dm.heightPixels)
            when {
                shortPx >= 1800 -> 2160
                shortPx >= 1300 -> 1440
                shortPx >= 900 -> 1080
                shortPx >= 600 -> 720
                else -> 720
            }
        } catch (_: Exception) {
            1080
        }
    }

    fun recommendedAutoMaxHeight(): Int = minOf(maxHardwareVideoHeight(), displayCapHeight())

    /**
     * Computes effective ceiling height from user's quality setting.
     * In "auto" mode, caps at the lesser of hardware decoder support and screen resolution (typically 1080p or 720p)
     * so 4K-only HDR/HEVC MKVs never choke lower-res phones. Explicit user picks override display cap.
     */
    fun effectiveMaxPlayHeight(context: Context): Int {
        val hwMax = maxHardwareVideoHeight()
        val saved = context.getSharedPreferences("nexplay_settings", Context.MODE_PRIVATE)
            .getString("video_quality", "auto")
            ?: "auto"
        return when (saved) {
            "2160" -> minOf(2160, hwMax)
            "1440" -> minOf(1440, hwMax)
            "1080" -> minOf(1080, hwMax)
            "720" -> minOf(720, hwMax)
            "480" -> 480
            "360" -> 360
            "240" -> 240
            else -> recommendedAutoMaxHeight()
        }
    }
}
