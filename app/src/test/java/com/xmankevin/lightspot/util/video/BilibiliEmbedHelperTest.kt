package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BilibiliEmbedHelperTest {

    @Test
    fun buildPlayerQuery_bvidOnly_includesPageAndAutoplay() {
        val q = BilibiliEmbedHelper.buildPlayerQuery(
            VideoSource.BilibiliEmbed(
                bvid = "BV1GJ411x7h7",
                aid = null,
                cid = null,
                originalUrl = "https://www.bilibili.com/video/BV1GJ411x7h7"
            )
        )
        assertTrue(q.contains("isOutside=true"))
        assertTrue(q.contains("bvid=BV1GJ411x7h7"))
        assertTrue(q.contains("page=1"))
        assertTrue(q.contains("autoplay=1"))
    }

    @Test
    fun buildPlayerQuery_normalizesLowercaseBvPrefix() {
        val q = BilibiliEmbedHelper.buildPlayerQuery(
            VideoSource.BilibiliEmbed(
                bvid = "bv1SWDKBZETg",
                aid = null,
                cid = null,
                originalUrl = "https://player.bilibili.com/player.html?bvid=bv1SWDKBZETg"
            )
        )
        assertTrue(q.contains("bvid=BV1SWDKBZETg"))
    }

    @Test
    fun buildPlayerQuery_preservesAidAndCidFromIframe() {
        val url = BilibiliEmbedHelper.buildPlayerPageUrl(
            VideoSource.BilibiliEmbed(
                bvid = "BV1xx411c7mD",
                aid = "111",
                cid = "222",
                originalUrl = "https://player.bilibili.com/player.html?bvid=BV1xx411c7mD&aid=111&cid=222"
            )
        )
        assertEquals(
            "https://player.bilibili.com/player.html?" +
                "isOutside=true&bvid=BV1xx411c7mD&aid=111&cid=222&page=1&high_quality=1&autoplay=1&muted=0&danmaku=0",
            url
        )
    }
}
