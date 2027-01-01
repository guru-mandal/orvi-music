package com.orvimusic.guru.ui.theme

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OrviMusicThemeTest {

    @Test
    fun orviMusicDarkScheme_usesBrandColors() {
        val scheme = Md3SchemeBuilder.buildOrviMusicDarkScheme(amoled = false)

        assertThat(scheme.primary).isEqualTo(Color(0xFFA855F7))
        assertThat(scheme.secondary).isEqualTo(Color(0xFF22D3EE))
        assertThat(scheme.tertiary).isEqualTo(Color(0xFFFF2E5B))
        assertThat(scheme.onPrimary).isEqualTo(Color.White)
        assertThat(scheme.surface).isEqualTo(Color(0xFF110E1F))
        assertThat(scheme.background).isEqualTo(Color(0xFF090A12))
    }

    @Test
    fun orviMusicDarkScheme_amoled_pureBlackSurfaces() {
        val scheme = Md3SchemeBuilder.buildOrviMusicDarkScheme(amoled = true)

        assertThat(scheme.primary).isEqualTo(Color(0xFFA855F7))
        assertThat(scheme.onPrimary).isEqualTo(Color.White)
        assertThat(scheme.background).isEqualTo(Color.Black)
        assertThat(scheme.surface).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLowest).isEqualTo(Color.Black)
        assertThat(scheme.surfaceContainerLow).isEqualTo(Color.Black)
    }

    @Test
    fun orviMusicLightScheme_usesBrandHighlights() {
        val scheme = Md3SchemeBuilder.buildOrviMusicLightScheme()

        assertThat(scheme.primary).isEqualTo(Color(0xFF7C3AED))
        assertThat(scheme.onPrimaryContainer).isEqualTo(Color(0xFF2E1065))
        assertThat(scheme.inversePrimary).isEqualTo(Color(0xFFA855F7))
        assertThat(scheme.inverseSurface).isEqualTo(Color(0xFF090A12))
    }
}
