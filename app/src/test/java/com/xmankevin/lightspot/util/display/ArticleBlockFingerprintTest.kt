package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ArticleBlockFingerprintTest {

    @Test
    fun sameRawBlocks_produceSameFingerprint() {
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Hello"))),
        )
        assertEquals(
            ArticleBlockFingerprint.ofRawBlocks(blocks),
            ArticleBlockFingerprint.ofRawBlockJson(ArticleBlockJson.toJson(blocks)),
        )
    }

    @Test
    fun differentRawBlocks_produceDifferentFingerprint() {
        val a = listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("A"))))
        val b = listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("B"))))
        assertNotEquals(
            ArticleBlockFingerprint.ofRawBlocks(a),
            ArticleBlockFingerprint.ofRawBlocks(b),
        )
    }
}
