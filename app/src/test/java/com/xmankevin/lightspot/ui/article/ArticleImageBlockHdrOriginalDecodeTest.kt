package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleImageBlockHdrOriginalDecodeTest {

    @Test
    fun hdr_overlay_uses_original_size_and_heif_decoder() {
        val root = File("").absoluteFile
        val src = root.walkTopDown()
            .first { it.name == "ArticleBodyImage.kt" }
            .readCode()
        assertTrue(
            "正文 HDR 须走保 gainmap 的原件解码，禁止再按 Size.ORIGINAL 软解一遍",
            src.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"),
        )
        assertFalse(src.hasCode("Size.ORIGINAL"))
    }
}
