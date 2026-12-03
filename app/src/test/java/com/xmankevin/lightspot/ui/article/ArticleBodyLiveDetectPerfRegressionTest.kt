package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 正文多图进页：禁止对普通静图常驻原字节 / 8 次重试整文件实况扫描。
 */
class ArticleBodyLiveDetectPerfRegressionTest {

    private fun readSrc(relative: String): String {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return roots.first { it.exists() }.readCode()
    }

    @Test
    fun body_image_live_detect_uses_detect_cache_and_limits_retries() {
        val src = readSrc("ui/article/ArticleBodyImage.kt")
        // 单次原图过一遍同时做检测和解码：先查检测缓存，检测结果回写缓存，不再按次数重试。
        assertTrue(src.hasCode("LivePhotoArticleDetectCache.peek(url)"))
        assertTrue(src.hasCode("LivePhotoArticleDetectCache.put(url, detected)"))
        assertTrue(src.hasCode("LivePhotoDetector.detect(still, url)"))
        assertFalse(src.hasCode("repeat("))
        assertTrue(src.hasCode("detected.isLive || detected.isHeifStill"))
    }

    @Test
    fun detector_prefers_xmp_before_ftyp_and_avoids_head_to_eof_scan_comment() {
        val src = readSrc("data/media/LivePhotoDetector.kt")
        assertTrue(src.hasCode("parseMicroVideoOffset(bytes, hay) ?: findEmbeddedMp4Offset"))
        assertTrue(src.hasCode("EmbeddedMp4TailSearchMaxBytes"))
        assertTrue(src.hasCode("findFirstJpegEoiEndExclusive"))
        assertTrue(src.hasCode("findFtypBoxStart"))
    }
}
