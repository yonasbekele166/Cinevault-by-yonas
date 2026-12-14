package com.example

import com.example.config.StreamProviders
import com.example.models.StreamQuality
import com.example.services.DownloadEngine
import com.example.services.StreamSniffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadEngineHelpersTest {

    @Test
    fun backoffAndHttpCodeClassificationAreAccurate() {
        assertEquals(600L, DownloadEngine.backoffDelayForAttemptMs(1))
        assertEquals(1200L, DownloadEngine.backoffDelayForAttemptMs(2))
        assertEquals(2400L, DownloadEngine.backoffDelayForAttemptMs(3))
        assertEquals(4000L, DownloadEngine.backoffDelayForAttemptMs(4))

        assertTrue(DownloadEngine.isExpiredHttpCode(401))
        assertTrue(DownloadEngine.isExpiredHttpCode(403))
        assertTrue(DownloadEngine.isExpiredHttpCode(404))
        assertTrue(DownloadEngine.isExpiredHttpCode(410))
        assertFalse(DownloadEngine.isExpiredHttpCode(503))

        assertTrue(DownloadEngine.isRetryableHttpCode(408))
        assertTrue(DownloadEngine.isRetryableHttpCode(429))
        assertTrue(DownloadEngine.isRetryableHttpCode(500))
        assertTrue(DownloadEngine.isRetryableHttpCode(502))
        assertTrue(DownloadEngine.isRetryableHttpCode(503))
        assertTrue(DownloadEngine.isRetryableHttpCode(504))
        assertFalse(DownloadEngine.isRetryableHttpCode(403))
    }

    @Test
    fun normalizeRequestHeadersEnforcesUserAgentAndReferer() {
        val normalized = DownloadEngine.normalizeRequestHeaders(
            headers = emptyMap(),
            targetUrl = "https://cdn.example.net/hls/seg_0001.ts",
            providerId = "cinesrc"
        )
        assertEquals(StreamSniffer.DEFAULT_BROWSER_USER_AGENT, normalized["User-Agent"])
        assertEquals("https://cinesrc.st/", normalized["Referer"])
        assertEquals("https://cinesrc.st", normalized["Origin"])
        assertEquals("*/*", normalized["Accept"])

        val caseInsensitive = DownloadEngine.normalizeRequestHeaders(
            headers = mapOf("user-agent" to "CustomUA/1.0", "referer" to "https://player.example.com/embed/1"),
            targetUrl = "https://cdn.example.net/hls/seg_0001.ts",
            providerId = "vidlink"
        )
        assertEquals("CustomUA/1.0", caseInsensitive["User-Agent"])
        assertEquals("https://player.example.com/embed/1", caseInsensitive["Referer"])
        assertEquals("https://player.example.com", caseInsensitive["Origin"])

        val switched = DownloadEngine.withOriginReferer(caseInsensitive, "https://edge2.cdn.net/stream/seg.ts")
        assertEquals("https://edge2.cdn.net/", switched["Referer"])
        assertEquals("https://edge2.cdn.net", switched["Origin"])
    }

    @Test
    fun rankHlsVariantsOrdersPreferredQualityFirstWithFallbacks() {
        val masterPlaylist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=854x480
            480p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()

        val ranked720 = DownloadEngine.rankHlsVariants(
            masterUrl = "https://cdn.cinesrc.st/hls/master.m3u8",
            masterText = masterPlaylist,
            requestedQuality = StreamQuality.Q720
        )
        assertEquals(3, ranked720.size)
        assertEquals("720p", ranked720[0].label)
        assertEquals("https://cdn.cinesrc.st/hls/720p/index.m3u8", ranked720[0].url)
        assertEquals(listOf("720p", "480p", "1080p"), ranked720.map { it.label })

        val rankedAuto = DownloadEngine.rankHlsVariants(
            masterUrl = "https://cdn.cinesrc.st/hls/master.m3u8",
            masterText = masterPlaylist,
            requestedQuality = StreamQuality.AUTO
        )
        assertEquals(listOf("1080p", "720p", "480p"), rankedAuto.map { it.label })
    }

    @Test
    fun segmentPreservationAndServerFallbackStayAccurate() {
        assertTrue(DownloadEngine.shouldPreserveExistingSegments(0, 120))
        assertTrue(DownloadEngine.shouldPreserveExistingSegments(120, 120))
        assertTrue(DownloadEngine.shouldPreserveExistingSegments(120, 121))
        assertFalse(DownloadEngine.shouldPreserveExistingSegments(120, 60))

        val tried = mutableSetOf("cinesrc")
        val next1 = StreamProviders.nextFallback("cinesrc", tried)
        assertEquals("vidlink", next1?.id)
        tried.add(next1!!.id)

        val next2 = StreamProviders.nextFallback(next1.id, tried)
        assertEquals("vidfast", next2?.id)
        tried.add(next2!!.id)

        val next3 = StreamProviders.nextFallback(next2.id, tried)
        assertEquals("vidcore", next3?.id)
        tried.add(next3!!.id)

        assertNull(StreamProviders.nextFallback(next3.id, tried))
    }
}
