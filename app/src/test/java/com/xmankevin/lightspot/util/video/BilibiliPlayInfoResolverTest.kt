package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BilibiliPlayInfoResolverTest {

    @Test
    fun parseViewResponse_extractsAidAndPageCid() {
        val body = """
            {"code":0,"data":{
              "bvid":"BV1SWDKBZETg",
              "aid":116344741758155,
              "cid":999,
              "pages":[{"page":1,"cid":37228642837}]
            }}
        """.trimIndent()
        val parsed = BilibiliPlayInfoResolver.parseViewResponse(body, page = 1)
        assertEquals("BV1SWDKBZETg", parsed?.bvid)
        assertEquals("116344741758155", parsed?.aid)
        assertEquals("37228642837", parsed?.cid)
    }

    @Test
    fun parseViewResponse_nonZeroCode_returnsNull() {
        assertNull(BilibiliPlayInfoResolver.parseViewResponse("""{"code":-404}""", page = 1))
    }

    @Test
    fun enrich_keepsExistingAidCid() = kotlinx.coroutines.test.runTest {
        val source = VideoSource.BilibiliEmbed(
            bvid = "BV1xx",
            aid = "1",
            cid = "2",
            originalUrl = "https://player.bilibili.com/player.html?bvid=BV1xx&aid=1&cid=2"
        )
        val out = BilibiliPlayInfoResolver.enrich(source)
        assertEquals("1", out.aid)
        assertEquals("2", out.cid)
    }
}
