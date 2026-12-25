package com.dotwave.music

import com.dotwave.music.music.YouTubeNewPipeSource
import com.dotwave.music.utils.NetClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeVideoPipelineTest {

    @Test
    fun testResolveAndStreamMultipleTracks() {
        val cases = listOf(
            "Kesariya (From \"Brahmastra\")" to "Pritam, Arijit Singh, Amitabh Bhattacharya",
            "Apna Bana Le" to "Sachin-Jigar, Arijit Singh",
            "Blinding Lights" to "The Weeknd"
        )
        for ((title, artist) in cases) {
            val opts = YouTubeNewPipeSource.resolvePlayableVideoForTrack(title, artist, "")
            println("=== $title | $artist -> ${opts.size} options ===")
            assertTrue("Expected video options for $title", opts.isNotEmpty())
            val pick = opts.firstOrNull { it.height in 480..720 } ?: opts.first()
            val vHdrs = YouTubeNewPipeSource.mediaHeadersForUrl(pick.videoUrl)
            val vReq = Request.Builder().url(pick.videoUrl).header("Range", "bytes=0-65535").apply {
                vHdrs.forEach { (k, v) -> header(k, v) }
            }.build()
            val vCode = NetClient.videoClient.newCall(vReq).execute().use { resp ->
                val bytes = resp.body?.bytes()?.size ?: 0
                println("  Video ${pick.height}p HTTP=${resp.code} bytes=$bytes")
                resp.code
            }
            assertTrue("Video HTTP failed for $title: $vCode", vCode in 200..299)
        }
    }
}
