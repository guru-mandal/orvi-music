package com.orvimusic.guru.data.repository

import com.google.common.truth.Truth.assertThat
import com.orvimusic.guru.data.local.SessionData
import com.orvimusic.guru.data.local.SessionPreferences
import com.orvimusic.guru.data.network.LastFmApiService
import com.orvimusic.guru.data.network.LastFmErrors
import com.orvimusic.guru.data.network.LastFmRateGuard
import com.orvimusic.guru.data.scrobbler.ExtraScrobblers
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.Response

class ScrobbleRepositoryHttpErrorTest {
    private val session = MutableStateFlow(
        SessionData(
            apiKey = "key",
            apiSecret = "secret",
            sessionKey = "sk",
            username = "me",
            isLoaded = true,
        )
    )
    private val preferences = mockk<SessionPreferences>()
    init {
        every { preferences.session } returns session
    }
    private val api = mockk<LastFmApiService>()
    private val rateGuard = mockk<LastFmRateGuard>(relaxed = true).apply {
        coEvery { suspendAwaitClearance(any()) } returns true
    }
    private val extras = mockk<ExtraScrobblers>(relaxUnitFun = true)
    private val history = mockk<com.orvimusic.guru.data.local.db.ListeningHistoryDao>(relaxed = true)
    private val repository = ScrobbleRepository(api, preferences, rateGuard, extras, history)

    @Test
    fun signedWriteSurfacesErrorBodyOnNon2xx() = runTest {
        coEvery { api.post(any()) } answers {
            Response.error(403, """{"error":26,"message":"Suspended API key"}""".toResponseBody())
        }

        val result = repository.updateNowPlaying("Artist", "Song", null)

        assertThat(result).isEqualTo(
            ScrobbleRepository.Result.Failed(LastFmErrors.friendlyMessage(26, null))
        )
    }

    @Test
    fun rateLimitErrorInErrorBodyIsRetryableAndArmsCooldown() = runTest {
        coEvery { api.post(any()) } answers {
            Response.error(403, """{"error":29,"message":"Rate limit exceeded"}""".toResponseBody())
        }

        val result = repository.scrobble("Artist", "Song", "Album", 123L)

        assertThat(result).isEqualTo(
            ScrobbleRepository.Result.Failed("Last.fm rate limited (error 29)", retryable = true)
        )
        verify(exactly = 1) { rateGuard.onRequestLimited() }
    }

    @Test
    fun malformedSuccessBodyIsNotReportedAsSuccess() = runTest {
        coEvery { api.post(any()) } answers {
            Response.success("<html>login page</html>".toResponseBody())
        }

        val result = repository.updateNowPlaying("Artist", "Song", null)

        assertThat(result).isEqualTo(
            ScrobbleRepository.Result.Failed("Last.fm returned an unexpected response")
        )
        verify(exactly = 0) { rateGuard.onRequestSucceeded() }
    }

    @Test
    fun nonJsonErrorBodyFallsBackToHttpStatus() = runTest {
        coEvery { api.post(any()) } answers {
            Response.error(503, "<html>Service Unavailable</html>".toResponseBody())
        }

        val result = repository.updateNowPlaying("Artist", "Song", null)

        assertThat(result).isEqualTo(ScrobbleRepository.Result.Failed("Last.fm HTTP 503"))
    }
}
