package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiantvPlayInfoResolverTest {

    private val sampleDirectUrl =
        "https://diantv.tmtpost.com/uploads/video/2026/07/20260703174054361_small.mp4?e=1783135582&token=sb3xOUuep04B8lV9S3o53TO-Rp54JEQ_j85EqLpn:c-sB4mARKEuCr6uhdCFoa-sN3fs="

    private val samplePlayerUrl = "https://diantv.tmtpost.com/3.0/play.html?vid=20260703174054361"

    @Test
    fun parseDirectUrlFromHtml_extractsMp4DirectUrlFromVideoSrc() {
        val html = """
            <!DOCTYPE html><html><head><title>player</title></head>
            <body><video controls autoplay src="$sampleDirectUrl"></video></body></html>
        """.trimIndent()
        val out = DiantvPlayInfoResolver.parseDirectUrlFromHtml(html)
        assertEquals(sampleDirectUrl, out)
    }

    @Test
    fun parseDirectUrlFromHtml_extractsMp4DirectUrlFromJsVar() {
        val html = """
            <script>window.videoUrl = "$sampleDirectUrl";</script>
        """.trimIndent()
        val out = DiantvPlayInfoResolver.parseDirectUrlFromHtml(html)
        assertEquals(sampleDirectUrl, out)
    }

    @Test
    fun parseDirectUrlFromHtml_unescapesHtmlEntitiesInUrl() {
        val html = """
            <video src="https://diantv.tmtpost.com/uploads/video/2026/07/x_small.mp4?e=1783135582&amp;token=abc:def-ghi="></video>
        """.trimIndent()
        val out = DiantvPlayInfoResolver.parseDirectUrlFromHtml(html)
        assertEquals(
            "https://diantv.tmtpost.com/uploads/video/2026/07/x_small.mp4?e=1783135582&token=abc:def-ghi=",
            out
        )
    }

    @Test
    fun parseDirectUrlFromHtml_noMp4_returnsNull() {
        val html = "<html><body>no video here</body></html>"
        assertNull(DiantvPlayInfoResolver.parseDirectUrlFromHtml(html))
    }

    @Test
    fun enrich_keepsExistingDirectUrl() = kotlinx.coroutines.test.runTest {
        val source = VideoSource.DiantvEmbed(
            playerUrl = samplePlayerUrl,
            directUrl = sampleDirectUrl,
            originalUrl = samplePlayerUrl
        )
        val out = DiantvPlayInfoResolver.enrich(source)
        assertEquals(sampleDirectUrl, out.directUrl)
    }

    @Test
    fun enrich_fetcherReturnsHtml_extractsDirectUrl() = kotlinx.coroutines.test.runTest {
        DiantvPlayInfoResolver.fetcher = DiantvPlayInfoResolver.Fetcher { _ ->
            DiantvPlayInfoResolver.FetchResult(200, """
                <video src="$sampleDirectUrl"></video>
            """.trimIndent())
        }
        val source = VideoSource.DiantvEmbed(
            playerUrl = samplePlayerUrl,
            directUrl = null,
            originalUrl = samplePlayerUrl
        )
        val out = DiantvPlayInfoResolver.enrich(source)
        assertEquals(sampleDirectUrl, out.directUrl)
    }

    @Test
    fun enrich_fetcherReturnsNullBody_fallbackDirectUrlNull() = kotlinx.coroutines.test.runTest {
        DiantvPlayInfoResolver.fetcher = DiantvPlayInfoResolver.Fetcher { _ -> DiantvPlayInfoResolver.FetchResult(200, null) }
        val source = VideoSource.DiantvEmbed(
            playerUrl = samplePlayerUrl,
            directUrl = null,
            originalUrl = samplePlayerUrl
        )
        val out = DiantvPlayInfoResolver.enrich(source)
        assertNull(out.directUrl)
    }

    @Test
    fun enrich_fetcherReturnsHtmlWithoutMp4_fallbackDirectUrlNull() = kotlinx.coroutines.test.runTest {
        DiantvPlayInfoResolver.fetcher = DiantvPlayInfoResolver.Fetcher { _ ->
            DiantvPlayInfoResolver.FetchResult(200, "<html>no video</html>")
        }
        val source = VideoSource.DiantvEmbed(
            playerUrl = samplePlayerUrl,
            directUrl = null,
            originalUrl = samplePlayerUrl
        )
        val out = DiantvPlayInfoResolver.enrich(source)
        assertNull(out.directUrl)
    }
}
