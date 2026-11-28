package com.xmankevin.lightspot.util.display

import com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayCopyCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayCopyGatewayResolveArticleBlocksTest {

    private val rawBlocks = listOf(
        ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("Hello"))),
    )
    private val rawFingerprint = ArticleBlockFingerprint.ofRawBlocks(rawBlocks)

    @Test
    fun sidecarHit_withMatchingFingerprint_reusesSidecar() = runBlocking {
        val sidecarBlocks = DisplayCopyGateway.articleBlocksForDisplay(rawBlocks)
        val entry = ArticleDisplayCopySidecarStore.StoredEntry(
            link = "https://example.com/a",
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            blockJson = ArticleBlockJson.toJson(sidecarBlocks),
            rawBlocksFingerprint = rawFingerprint,
            savedAt = 0L,
        )
        var persisted = false
        val result = DisplayCopyGateway.resolveArticleBlocksForUi(
            rawBlocks = rawBlocks,
            sidecarEntry = entry,
            persistSidecar = { _, _ -> persisted = true },
        )
        assertEquals(sidecarBlocks, result)
        assertTrue(!persisted)
    }

    @Test
    fun legacySidecar_withoutFingerprint_recomputesAndPersists() = runBlocking {
        val sidecarBlocks = DisplayCopyGateway.articleBlocksForDisplay(rawBlocks)
        val entry = ArticleDisplayCopySidecarStore.StoredEntry(
            link = "https://example.com/a",
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            blockJson = ArticleBlockJson.toJson(sidecarBlocks),
            rawBlocksFingerprint = null,
            savedAt = 0L,
        )
        var persistedFingerprint: String? = null
        val result = DisplayCopyGateway.resolveArticleBlocksForUi(
            rawBlocks = rawBlocks,
            sidecarEntry = entry,
            persistSidecar = { _, fp -> persistedFingerprint = fp },
        )
        assertEquals(sidecarBlocks, result)
        assertEquals(rawFingerprint, persistedFingerprint)
    }

    @Test
    fun fingerprintMismatch_recomputesAndPersists() = runBlocking {
        val sidecarBlocks = DisplayCopyGateway.articleBlocksForDisplay(rawBlocks)
        val entry = ArticleDisplayCopySidecarStore.StoredEntry(
            link = "https://example.com/a",
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            blockJson = ArticleBlockJson.toJson(sidecarBlocks),
            rawBlocksFingerprint = "deadbeef",
            savedAt = 0L,
        )
        var persisted = false
        DisplayCopyGateway.resolveArticleBlocksForUi(
            rawBlocks = rawBlocks,
            sidecarEntry = entry,
            persistSidecar = { _, _ -> persisted = true },
        )
        assertTrue(persisted)
    }

    @Test
    fun staleFlatSidecar_withTableRaw_recomputesDespiteFingerprint() = runBlocking {
        val rawWithTable = listOf(
            ArticleBlock.TableBlock(rows = emptyList()),
        )
        val flatSidecar = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan("flat"))),
        )
        val entry = ArticleDisplayCopySidecarStore.StoredEntry(
            link = "https://example.com/t",
            formatterVersion = DisplayCopyCache.FORMATTER_VERSION,
            blockJson = ArticleBlockJson.toJson(flatSidecar),
            rawBlocksFingerprint = ArticleBlockFingerprint.ofRawBlocks(rawWithTable),
            savedAt = 0L,
        )
        var persisted = false
        val result = DisplayCopyGateway.resolveArticleBlocksForUi(
            rawBlocks = rawWithTable,
            sidecarEntry = entry,
            persistSidecar = { _, _ -> persisted = true },
        )
        assertEquals(DisplayCopyGateway.articleBlocksForDisplay(rawWithTable), result)
        assertTrue(persisted)
    }
}
