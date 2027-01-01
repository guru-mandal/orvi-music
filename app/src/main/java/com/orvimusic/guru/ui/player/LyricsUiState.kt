package com.orvimusic.guru.ui.player

import com.orvimusic.guru.data.lyrics.EstimatedWordTimings
import com.orvimusic.guru.data.lyrics.LyricLine
import com.orvimusic.guru.data.lyrics.LyricsRepository
import com.orvimusic.guru.data.lyrics.LyricsResult
import com.orvimusic.guru.data.lyrics.LyricsSanitizer
import com.orvimusic.guru.data.lyrics.isRtlText

@androidx.compose.runtime.Immutable
sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Success(
        val lines: List<LyricLine>,
        val isSynced: Boolean,
        val isWordSynced: Boolean = false,
        val plainLyrics: String? = null,
        val isInstrumental: Boolean = false,
        val source: String? = null,
        val trackKey: String? = null,
    ) : LyricsUiState {
        val isRtl: Boolean get() = lines.any { it.isRtl } || isRtlText(plainLyrics)
    }
    data object Empty : LyricsUiState
    data class Error(val message: String) : LyricsUiState
}

internal fun buildLyricsUiState(
    result: LyricsResult.Success,
    trackKey: String?,
    estimateWordByWord: Boolean = true,
): Triple<LyricsUiState.Success, List<LyricLine>, Boolean> {
    val sanitized = if (result.isSynced && !result.isInstrumental && result.lines.isNotEmpty()) {
        LyricsSanitizer.sanitize(result.lines)
    } else {
        result.lines.filterNot { LyricsSanitizer.shouldSuppress(it.text) }
    }
    val hasTiming = result.isSynced && !result.isInstrumental &&
        LyricsRepository.hasSyncTimestamps(sanitized)
    val lines = if (hasTiming) {
        val normalized = normalizeWordSpacing(
            LyricsRepository.normalizeLyricTiming(sanitized),
        )
        // Only line-synced lines get synthetic timings; lines that already carry
        // real syllables are returned untouched by estimateWordTimings.
        if (estimateWordByWord) {
            EstimatedWordTimings.estimateWordTimings(normalized)
        } else {
            normalized
        }
    } else {
        sanitized
    }
    val plain = LyricsSanitizer.sanitizePlain(
        result.plainLyrics?.takeIf { it.isNotBlank() }
            ?: lines.takeIf { !hasTiming && !result.isInstrumental }
                ?.joinToString("\n") { it.text },
    )
    val state = LyricsUiState.Success(
        lines = lines,
        isSynced = hasTiming,
        isWordSynced = hasTiming && (result.isWordSynced || lines.any { it.hasSyllables }),
        plainLyrics = plain,
        isInstrumental = result.isInstrumental,
        source = result.source,
        trackKey = trackKey,
    )
    return Triple(state, lines, hasTiming)
}
