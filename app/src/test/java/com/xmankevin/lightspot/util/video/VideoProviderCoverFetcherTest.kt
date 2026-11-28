package com.xmankevin.lightspot.util.video

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VideoProviderCoverFetcherTest {

    private val fakeBilibiliOk = """{"code":0,"data":{"pic":"http://i2.hdslb.com/bfs/archive/abc.jpg"}}"""
    private val fakeBilibiliFail = """{"code":-404,"data":null}"""
    private val fakeVimeoOk = """{"thumbnail_url":"https://i.vimeocdn.com/video/12345_640.jpg"}"""
    private val fakeOgImagePage =
        """<html><head><meta property="og:image" content="https://img.example.com/cover.jpg"/></head></html>"""
    private val fakeOgImagePageSwapped =
        """<html><head><meta content="https://img.example.com/alt.jpg" property="og:image"/></head></html>"""

    private lateinit var calls: MutableList<String>

    @Before fun setUp() {
        VideoProviderCoverFetcher.clearCacheForTest()
        calls = mutableListOf()
    }

    @After fun tearDown() {
        VideoProviderCoverFetcher.clearCacheForTest()
        VideoProviderCoverFetcher.executor = stub()
    }

    // ---- posterHint 短路 ----

    @Test fun posterHint_shortCircuits_andRewritesHttp() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(-1, null)
        }
        val result = VideoProviderCoverFetcher.fetchCoverUrl(
            source = VideoSource.YoutubeEmbed("vidXYZ", "https://youtu.be/vidXYZ"),
            posterHint = "http://thumbs.example.com/x.jpg"
        )
        assertEquals("https://thumbs.example.com/x.jpg", result)
        assertTrue("posterHint 命中时不应发起网络请求", calls.isEmpty())
    }

    // ---- YouTube ----

    @Test fun youtube_maxres_ok() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(200, "")
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.YoutubeEmbed("abcd12345_-", "https://youtu.be/abcd12345_-")
        )
        assertEquals("https://img.youtube.com/vi/abcd12345_-/maxresdefault.jpg", cover)
        assertEquals(1, calls.size)
        assertTrue(calls[0].endsWith("/maxresdefault.jpg"))
    }

    @Test fun youtube_maxresMissing_fallsBackToHq() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { _, _ ->
            VideoProviderCoverFetcher.FetchResult(404, null)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.YoutubeEmbed("abcd", "https://youtu.be/abcd")
        )
        assertEquals("https://img.youtube.com/vi/abcd/hqdefault.jpg", cover)
    }

    @Test fun youtube_immediateGuess_returnsHqdefault() {
        val guess = VideoProviderCoverFetcher.immediateGuessCoverUrl(
            VideoSource.YoutubeEmbed("xyz", "https://youtu.be/xyz")
        )
        assertEquals("https://img.youtube.com/vi/xyz/hqdefault.jpg", guess)
    }

    // ---- Vimeo ----

    @Test fun vimeo_parsesThumbnailUrl() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(200, fakeVimeoOk)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.VimeoEmbed("76979871", "https://vimeo.com/76979871")
        )
        assertEquals("https://i.vimeocdn.com/video/12345_640.jpg", cover)
        assertTrue(calls[0].startsWith("https://vimeo.com/api/oembed.json"))
    }

    @Test fun vimeo_apiError_returnsNull() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { _, _ ->
            VideoProviderCoverFetcher.FetchResult(500, null)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.VimeoEmbed("0", "https://vimeo.com/0")
        )
        assertNull(cover)
    }

    // ---- Bilibili ----

    @Test fun bilibili_bvid_rewritesHttpToHttps() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(200, fakeBilibiliOk)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.BilibiliEmbed(
                bvid = "BV1xx",
                aid = null,
                cid = null,
                originalUrl = "https://www.bilibili.com/video/BV1xx"
            )
        )
        assertEquals("https://i2.hdslb.com/bfs/archive/abc.jpg", cover)
        assertTrue(calls[0].contains("bvid=BV1xx"))
    }

    @Test fun bilibili_aidFallback() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(200, fakeBilibiliOk)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.BilibiliEmbed(
                bvid = null,
                aid = "12345",
                cid = null,
                originalUrl = "https://www.bilibili.com/video/av12345"
            )
        )
        assertNotNull(cover)
        assertTrue(calls[0].contains("aid=12345"))
    }

    @Test fun bilibili_apiCodeNonZero_fallsBackToOgImage() = runBlocking {
        var step = 0
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            step++
            when (step) {
                1 -> VideoProviderCoverFetcher.FetchResult(200, fakeBilibiliFail)
                else -> VideoProviderCoverFetcher.FetchResult(200, fakeOgImagePage)
            }
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.BilibiliEmbed(
                bvid = "BV1zz",
                aid = null,
                cid = null,
                originalUrl = "https://www.bilibili.com/video/BV1zz"
            )
        )
        assertEquals("https://img.example.com/cover.jpg", cover)
    }

    // ---- Tencent Video ----

    @Test fun tencent_immediateGuess_usesVpicCover() {
        val guess = VideoProviderCoverFetcher.immediateGuessCoverUrl(
            VideoSource.TencentVideoEmbed(
                videoId = "p4100abc123",
                coverId = "mzc00200abcde",
                originalUrl = "https://v.qq.com/x/cover/mzc00200abcde/p4100abc123.html",
            )
        )
        assertEquals("https://puui.qpic.cn/vpic_cover/p4100abc123/p4100abc123_hz.jpg/1280", guess)
    }

    @Test fun tencent_firstCandidateOk_returnsVpicCover() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { url, _ ->
            calls += url
            VideoProviderCoverFetcher.FetchResult(200, "")
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.TencentVideoEmbed(
                videoId = "p4100abc123",
                coverId = "mzc00200abcde",
                originalUrl = "https://v.qq.com/x/cover/mzc00200abcde/p4100abc123.html",
            )
        )
        assertEquals("https://puui.qpic.cn/vpic_cover/p4100abc123/p4100abc123_hz.jpg/1280", cover)
        assertEquals(1, calls.size)
    }

    @Test fun tencent_candidatesFail_fallsBackToOgImage() = runBlocking {
        var step = 0
        VideoProviderCoverFetcher.executor = stub { _, acceptHtml ->
            step++
            if (acceptHtml) {
                VideoProviderCoverFetcher.FetchResult(200, fakeOgImagePage)
            } else {
                VideoProviderCoverFetcher.FetchResult(404, null)
            }
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.TencentVideoEmbed(
                videoId = "p4100abc123",
                coverId = null,
                originalUrl = "https://v.qq.com/x/page/p4100abc123.html",
            )
        )
        assertEquals("https://img.example.com/cover.jpg", cover)
        assertEquals(4, step)
    }

    // ---- og:image ----

    @Test fun genericIframe_ogImage_parsed() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { _, _ ->
            VideoProviderCoverFetcher.FetchResult(200, fakeOgImagePage)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.GenericIframe(
                embedUrl = "https://example.com/embed/1",
                originalUrl = "https://example.com/embed/1"
            )
        )
        assertEquals("https://img.example.com/cover.jpg", cover)
    }

    @Test fun genericIframe_ogImage_attributeOrderSwapped() = runBlocking {
        VideoProviderCoverFetcher.executor = stub { _, _ ->
            VideoProviderCoverFetcher.FetchResult(200, fakeOgImagePageSwapped)
        }
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.GenericIframe("https://a.com/e", "https://a.com/e")
        )
        assertEquals("https://img.example.com/alt.jpg", cover)
    }

    // ---- 缓存 ----

    @Test fun lruCaches_repeatedCalls() = runBlocking {
        var hits = 0
        VideoProviderCoverFetcher.executor = stub { _, _ ->
            hits++
            VideoProviderCoverFetcher.FetchResult(200, fakeVimeoOk)
        }
        val source = VideoSource.VimeoEmbed("999", "https://vimeo.com/999")
        VideoProviderCoverFetcher.fetchCoverUrl(source)
        VideoProviderCoverFetcher.fetchCoverUrl(source)
        VideoProviderCoverFetcher.fetchCoverUrl(source)
        assertEquals("LRU 应复用第一次结果", 1, hits)
    }

    // ---- DirectStream/Unsupported 不解析 ----

    @Test fun directStream_returnsNull() = runBlocking {
        val cover = VideoProviderCoverFetcher.fetchCoverUrl(
            VideoSource.DirectStream(
                url = "https://x.com/y.mp4",
                container = VideoSource.DirectStream.Container.Mp4
            )
        )
        assertNull(cover)
    }

    // ---- helpers ----

    private fun stub(block: (String, Boolean) -> VideoProviderCoverFetcher.FetchResult =
                        { _, _ -> VideoProviderCoverFetcher.FetchResult(-1, null) }
    ): VideoProviderCoverFetcher.Executor =
        VideoProviderCoverFetcher.Executor { url, acceptHtml -> block(url, acceptHtml) }
}
