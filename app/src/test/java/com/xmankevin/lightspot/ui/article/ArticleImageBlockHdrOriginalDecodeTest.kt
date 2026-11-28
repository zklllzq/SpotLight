package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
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
            "正文 HDR 叠层须 Size.ORIGINAL",
            src.hasCode("Size.ORIGINAL"),
        )
        assertTrue(
            "正文 HDR 须先走 HdrStillBitmapDecoder",
            src.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap"),
        )
        assertTrue(
            "HDR 须 allowHardware(false)",
            src.hasCode(".allowHardware(false)"),
        )
    }
}
