package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.video.VideoUrlParser
class VideoUrlParserTest {

    @Test
    fun tencentCoverWithVid_returnsCoverHint() {
        val info = VideoUrlParser.parse("https://v.qq.com/x/cover/mzc00200abcde/p4100abc123.html")

        assertEquals("腾讯视频", info?.siteName)
        assertEquals(
            "https://puui.qpic.cn/vpic_cover/p4100abc123/p4100abc123_hz.jpg/1280",
            info?.coverUrl,
        )
    }

    @Test
    fun tencentPageVid_returnsCoverHint() {
        val info = VideoUrlParser.parse("https://v.qq.com/x/page/p4100abc123.html")

        assertEquals(
            "https://puui.qpic.cn/vpic_cover/p4100abc123/p4100abc123_hz.jpg/1280",
            info?.coverUrl,
        )
    }

    @Test
    fun likelyVideoUrl_weiboVideoPagesOnly() {
        assertTrue(VideoUrlParser.isLikelyVideoUrl("https://weibo.com/tv/show/1034:1"))
        assertTrue(VideoUrlParser.isLikelyVideoUrl("https://video.weibo.com/show?fid=1034:1"))
        assertTrue(VideoUrlParser.isLikelyVideoUrl("https://h5.video.weibo.com/show/1034:1"))
        assertTrue(VideoUrlParser.isLikelyVideoUrl("https://m.weibo.cn/s/video/index?object_id=1034:1"))
        assertFalse(VideoUrlParser.isLikelyVideoUrl("https://weibo.com/4073292684/RgPj1jnKv"))
        assertFalse(VideoUrlParser.isLikelyVideoUrl("https://m.weibo.cn/status/RgPj1jnKv"))
    }
}
