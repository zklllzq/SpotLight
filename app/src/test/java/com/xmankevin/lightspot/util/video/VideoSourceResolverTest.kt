package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSourceResolverTest {

    // ---- DirectStream ----

    @Test fun resolve_mp4_directStream() {
        val src = VideoSourceResolver.resolve("https://cdn.example.com/a/b.mp4")
        assertTrue(src is VideoSource.DirectStream)
        src as VideoSource.DirectStream
        assertEquals(VideoSource.DirectStream.Container.Mp4, src.container)
        assertEquals("video/mp4", src.mimeHint)
    }

    @Test fun resolve_hls_directStream() {
        val src = VideoSourceResolver.resolve("https://live.example.com/x.m3u8?token=xx")
        assertTrue(src is VideoSource.DirectStream)
        assertEquals(VideoSource.DirectStream.Container.Hls, (src as VideoSource.DirectStream).container)
    }

    @Test fun resolve_webm_directStream() {
        val src = VideoSourceResolver.resolve("https://files.example.com/clip.webm#frag")
        assertTrue(src is VideoSource.DirectStream)
        assertEquals(VideoSource.DirectStream.Container.Webm, (src as VideoSource.DirectStream).container)
    }

    @Test fun resolve_dash_directStream() {
        val src = VideoSourceResolver.resolve("https://cdn.example.com/stream.mpd")
        assertTrue(src is VideoSource.DirectStream)
        assertEquals(VideoSource.DirectStream.Container.Dash, (src as VideoSource.DirectStream).container)
    }

    // ---- YouTube ----

    @Test fun resolve_youtubeWatch() {
        val src = VideoSourceResolver.resolve("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(src is VideoSource.YoutubeEmbed)
        assertEquals("dQw4w9WgXcQ", (src as VideoSource.YoutubeEmbed).videoId)
    }

    @Test fun resolve_youtubeShortUrl() {
        val src = VideoSourceResolver.resolve("https://youtu.be/dQw4w9WgXcQ?t=42")
        assertTrue(src is VideoSource.YoutubeEmbed)
        assertEquals("dQw4w9WgXcQ", (src as VideoSource.YoutubeEmbed).videoId)
    }

    @Test fun resolve_youtubeEmbed() {
        val src = VideoSourceResolver.resolve("https://www.youtube.com/embed/dQw4w9WgXcQ")
        assertTrue(src is VideoSource.YoutubeEmbed)
    }

    @Test fun resolve_youtubeShorts() {
        val src = VideoSourceResolver.resolve("https://www.youtube.com/shorts/abc_XYZ-123")
        assertTrue(src is VideoSource.YoutubeEmbed)
        assertEquals("abc_XYZ-123", (src as VideoSource.YoutubeEmbed).videoId)
    }

    @Test fun resolve_youtubeMusic() {
        val src = VideoSourceResolver.resolve("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD")
        assertTrue(src is VideoSource.YoutubeEmbed)
    }

    // ---- Vimeo ----

    @Test fun resolve_vimeoPage() {
        val src = VideoSourceResolver.resolve("https://vimeo.com/76979871")
        assertTrue(src is VideoSource.VimeoEmbed)
        assertEquals("76979871", (src as VideoSource.VimeoEmbed).videoId)
    }

    @Test fun resolve_vimeoPlayer() {
        val src = VideoSourceResolver.resolve("https://player.vimeo.com/video/76979871")
        assertTrue(src is VideoSource.VimeoEmbed)
        assertEquals("76979871", (src as VideoSource.VimeoEmbed).videoId)
    }

    @Test fun resolve_vimeoChannels() {
        val src = VideoSourceResolver.resolve("https://vimeo.com/channels/staffpicks/76979871")
        assertTrue(src is VideoSource.VimeoEmbed)
        assertEquals("76979871", (src as VideoSource.VimeoEmbed).videoId)
    }

    // ---- Bilibili ----

    @Test fun resolve_bilibiliBvid() {
        val src = VideoSourceResolver.resolve("https://www.bilibili.com/video/BV1xx411c7mD")
        assertTrue(src is VideoSource.BilibiliEmbed)
        src as VideoSource.BilibiliEmbed
        assertEquals("BV1xx411c7mD", src.bvid)
        assertNull(src.aid)
        assertNull(src.cid)
    }

    @Test fun resolve_bilibiliAvid() {
        val src = VideoSourceResolver.resolve("https://www.bilibili.com/video/av12345")
        assertTrue(src is VideoSource.BilibiliEmbed)
        src as VideoSource.BilibiliEmbed
        assertNull(src.bvid)
        assertEquals("12345", src.aid)
    }

    @Test fun resolve_bilibiliPlayerIframe() {
        val src = VideoSourceResolver.resolve(
            "https://player.bilibili.com/player.html?bvid=BV1xx411c7mD&aid=111&cid=222&page=1"
        )
        assertTrue(src is VideoSource.BilibiliEmbed)
        src as VideoSource.BilibiliEmbed
        assertEquals("BV1xx411c7mD", src.bvid)
        assertEquals("111", src.aid)
        assertEquals("222", src.cid)
    }

    @Test fun resolve_bilibiliPlayerIframe_aidOnly() {
        val src = VideoSourceResolver.resolve("https://player.bilibili.com/player.html?aid=999")
        assertTrue(src is VideoSource.BilibiliEmbed)
        assertEquals("999", (src as VideoSource.BilibiliEmbed).aid)
    }

    @Test fun resolve_bilibiliPlayerIframe_noIds_unsupported() {
        val src = VideoSourceResolver.resolve("https://player.bilibili.com/player.html?autoplay=1")
        // 无 bvid/aid/cid → 不应构成合法 BilibiliEmbed，走通用 iframe 兜底（含 player.）
        assertTrue(src is VideoSource.GenericIframe)
    }

    // ---- Tencent Video ----

    @Test fun resolve_tencentPageVid() {
        val src = VideoSourceResolver.resolve("https://v.qq.com/x/page/p4100abc123.html")
        assertTrue(src is VideoSource.TencentVideoEmbed)
        src as VideoSource.TencentVideoEmbed
        assertEquals("p4100abc123", src.videoId)
        assertNull(src.coverId)
    }

    @Test fun resolve_tencentCoverWithVid() {
        val src = VideoSourceResolver.resolve("https://v.qq.com/x/cover/mzc00200abcde/p4100abc123.html")
        assertTrue(src is VideoSource.TencentVideoEmbed)
        src as VideoSource.TencentVideoEmbed
        assertEquals("p4100abc123", src.videoId)
        assertEquals("mzc00200abcde", src.coverId)
    }

    @Test fun resolve_tencentIframeQuery() {
        val src = VideoSourceResolver.resolve(
            "https://v.qq.com/txp/iframe/player.html?cid=mzc00200abcde&vid=p4100abc123"
        )
        assertTrue(src is VideoSource.TencentVideoEmbed)
        src as VideoSource.TencentVideoEmbed
        assertEquals("p4100abc123", src.videoId)
        assertEquals("mzc00200abcde", src.coverId)
    }

    @Test fun resolve_tencentCoverOnly() {
        val src = VideoSourceResolver.resolve("https://v.qq.com/x/cover/mzc00200abcde.html")
        assertTrue(src is VideoSource.TencentVideoEmbed)
        src as VideoSource.TencentVideoEmbed
        assertNull(src.videoId)
        assertEquals("mzc00200abcde", src.coverId)
    }

    // ---- Generic iframe & unsupported ----

    @Test fun resolve_genericIframe_playerSubdomain() {
        val src = VideoSourceResolver.resolve("https://player.dailymotion.com/embed/video/xyz")
        assertTrue(src is VideoSource.GenericIframe)
    }

    @Test fun resolve_genericIframe_embedPath() {
        val src = VideoSourceResolver.resolve("https://cdn.example.com/embed/12345")
        assertTrue(src is VideoSource.GenericIframe)
    }

    @Test fun resolve_weiboTv_genericIframe() {
        val src = VideoSourceResolver.resolve("https://weibo.com/tv/show/1034:4920554148742217")
        assertTrue(src is VideoSource.GenericIframe)
        src as VideoSource.GenericIframe
        assertEquals("https://weibo.com/tv/show/1034:4920554148742217", src.embedUrl)
    }

    @Test fun resolve_videoWeibo_genericIframe() {
        val src = VideoSourceResolver.resolve("https://video.weibo.com/show?fid=1034:4920554148742217")
        assertTrue(src is VideoSource.GenericIframe)
    }

    @Test fun resolve_h5VideoWeibo_genericIframe() {
        val src = VideoSourceResolver.resolve("https://h5.video.weibo.com/show/1034:4920554148742217")
        assertTrue(src is VideoSource.GenericIframe)
    }

    @Test fun resolve_mWeiboVideo_genericIframe() {
        val src = VideoSourceResolver.resolve("https://m.weibo.cn/s/video/index?object_id=1034:4920554148742217")
        assertTrue(src is VideoSource.GenericIframe)
    }

    @Test fun resolve_weiboStatus_staysUnsupported() {
        val src = VideoSourceResolver.resolve("https://weibo.com/4073292684/RgPj1jnKv")
        assertTrue(src is VideoSource.Unsupported)
        assertEquals(VideoSource.Unsupported.Reason.UnknownProvider, (src as VideoSource.Unsupported).reason)
    }

    @Test fun resolve_unknownProvider_unsupported() {
        val src = VideoSourceResolver.resolve("https://news.example.com/article/1")
        assertTrue(src is VideoSource.Unsupported)
        assertEquals(VideoSource.Unsupported.Reason.UnknownProvider, (src as VideoSource.Unsupported).reason)
    }

    @Test fun resolve_cleartextHttp_unsupported() {
        val src = VideoSourceResolver.resolve("http://foo.example.com/page")
        assertTrue(src is VideoSource.Unsupported)
        assertEquals(VideoSource.Unsupported.Reason.CleartextBlocked, (src as VideoSource.Unsupported).reason)
    }

    @Test fun resolve_blank_malformed() {
        val src = VideoSourceResolver.resolve("   ")
        assertTrue(src is VideoSource.Unsupported)
        assertEquals(VideoSource.Unsupported.Reason.Malformed, (src as VideoSource.Unsupported).reason)
    }

    // ---- 直链 vs 站内页优先级 ----

    @Test fun resolve_directStream_beatsProviderHint() {
        // 即使 URL 含 youtube.com 片段，只要是直链应优先识别为 DirectStream
        val src = VideoSourceResolver.resolve(
            "https://cdn.example.com/youtube.com/x.mp4",
            providerHint = "youtube"
        )
        assertTrue(src is VideoSource.DirectStream)
    }

    @Test fun resolve_bvidCaseSensitive_BV_match() {
        // 真实 BV 号是区分大小写的（"BV" 前缀保留大写）
        val src = VideoSourceResolver.resolve("https://www.bilibili.com/video/BV1GJ411x7h7")
        assertTrue(src is VideoSource.BilibiliEmbed)
        assertEquals("BV1GJ411x7h7", (src as VideoSource.BilibiliEmbed).bvid)
    }
}
