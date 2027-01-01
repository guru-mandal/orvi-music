package com.orvimusic.guru.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orvimusic.guru.data.local.AccentMode
import com.orvimusic.guru.data.repository.ThemeRepository
import com.orvimusic.guru.data.skin.SkinStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    skinStore: SkinStore,
) : ViewModel() {

    val uiState = themeRepository.uiState
    val skins = skinStore.active

    init {
        // Running this long with the skin on clears the skin crash guard's count.
        viewModelScope.launch {
            delay(SKIN_STABLE_AFTER_MS)
            skinStore.markStable()
        }
    }

    fun setManualAccent(color: Color) = viewModelScope.launch {
        themeRepository.setManualAccent(color)
    }

    fun setMode(mode: AccentMode) = viewModelScope.launch {
        themeRepository.setMode(mode)
    }

    fun setAmoled(enabled: Boolean) = viewModelScope.launch {
        themeRepository.setAmoled(enabled)
    }

    fun setThemeMode(mode: com.orvimusic.guru.data.local.ThemeMode) = viewModelScope.launch {
        themeRepository.setThemeMode(mode)
    }

    fun setOrviMusicTheme(enabled: Boolean) = viewModelScope.launch {
        themeRepository.setOrviMusicTheme(enabled)
    }

    fun setPredictiveBackGestures(enabled: Boolean) = viewModelScope.launch {
        themeRepository.setPredictiveBackGestures(enabled)
    }
}

private const val SKIN_STABLE_AFTER_MS = 10_000L
