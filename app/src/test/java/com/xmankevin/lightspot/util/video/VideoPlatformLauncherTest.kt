package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlatformLauncherTest {

    @Test
    fun browserUrlFor_bilibili_original() {
        val source = VideoSource.BilibiliEmbed(
            bvid = "BV1xx411c7mD",
            aid = null,
            cid = null,
            originalUrl = "https://www.bilibili.com/video/BV1xx411c7mD",
        )
        assertEquals(source.originalUrl, VideoPlatformLauncher.browserUrlFor(source))
    }

    @Test
    fun browserUrlFor_youtube_original() {
        val source = VideoSource.YoutubeEmbed("dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ")
        assertEquals(source.originalUrl, VideoPlatformLauncher.browserUrlFor(source))
    }

    @Test
    fun tencent_app_launch_uris_prefer_video_detail_activity() {
        val uris = VideoPlatformLauncher.tencentAppLaunchUris(
            videoId = "g3284m4cq50",
            coverId = null,
            originalUrl = "https://v.qq.com/x/page/g3284m4cq50.html",
        )
        assertEquals("txvideo://v.qq.com/VideoDetailActivity?vid=g3284m4cq50", uris.first())
        assertTrue(uris.any { it.contains("action=10") && it.contains("g3284m4cq50") })
        assertTrue(uris.filter { !it.startsWith("https://") }.none { it.contains("/x/page/") })
        assertTrue(uris.none { it.startsWith("tenvideo://") })
    }

    @Test
    fun resolve_youku_page() {
        val src = VideoSourceResolver.resolve("https://v.youku.com/v_show/id_XMTc4.html")
        assertTrue(src is VideoSource.YoukuEmbed)
    }

    @Test
    fun resolve_iqiyi_embed_vid() {
        val src = VideoSourceResolver.resolve(
            "https://open.iqiyi.com/developer/player_js/coopPlayerIndex.html?vid=abc123",
        )
        assertTrue(src is VideoSource.IqiyiEmbed)
        assertEquals("abc123", (src as VideoSource.IqiyiEmbed).videoId)
    }
}
