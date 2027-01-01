package com.orvimusic.guru.ui.skin

import com.google.common.truth.Truth.assertThat
import com.orvimusic.guru.playback.MusicPlayerState
import com.orvimusic.guru.playback.QualitySwitch
import org.junit.Test

class SkinQualityTokenTest {
    private fun token(name: String, state: MusicPlayerState) = stateToken(name, state) { null }

    @Test fun theBadgeReadsAsInTheAppsOwnPlayer() {
        val hiRes = MusicPlayerState(audioCodec = "FLAC", isLossless = true, samplingRateKHz = 96.0, bitDepth = 24)
        assertThat(token("quality", hiRes)).isEqualTo("Hi-Res Lossless \u2022 24/96kHz")
        assertThat(token("qualityname", hiRes)).isEqualTo("Hi-Res Lossless")
        assertThat(token("qualityformat", hiRes.copy(isCrossfading = true))).isEqualTo("24/96kHz")
    }

    @Test fun nothingIsSaidTwiceAndASwitchIsNamed() {
        assertThat(token("quality", MusicPlayerState())).isEqualTo("Audio")
        val switching = MusicPlayerState(audioCodec = "AAC", qualitySwitch = QualitySwitch(true, "Lossless"))
        assertThat(token("quality", switching)).isEqualTo("Upgrading to Lossless")
    }
}
