package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoPairedAssetResolverTest {

    @Test
    fun resolver_file_exists_and_reads_sidecar() {
        val root = File("").absoluteFile
        val src = root.walkTopDown()
            .first { it.name == "LivePhotoPairedAssetResolver.kt" }
            .readCode()
        assertTrue(src.hasCode("peekArticleMediaSidecarEntry"))
        assertTrue(src.hasCode("pairedVideoUrl"))
        assertTrue(src.hasCode("LivePhotoOriginalBytes"))
    }

    @Test
    fun articleBodyImage_wires_paired_resolver() {
        val root = File("").absoluteFile
        val src = root.walkTopDown()
            .first { it.name == "ArticleBodyImage.kt" }
            .readCode()
        assertTrue(src.hasCode("LivePhotoPairedAssetResolver.resolveVideoBytes"))
    }
}
