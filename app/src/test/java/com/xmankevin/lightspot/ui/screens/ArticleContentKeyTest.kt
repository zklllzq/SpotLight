package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentKeyTest {

    @Test
    fun `翻译待加载时应返回 translation_pending`() {
        val link = "https://example.com/a"
        val key = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = true,
            blocks = null,
            usingTranslatedBody = false
        )
        assertEquals("translation_pending_${link.hashCode()}", key)
    }

    @Test
    fun `磁盘译文未合并时应返回 loading 以占位`() {
        val link = "https://example.com/hydr"
        val key = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = listOf(
                ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "x")))
            ),
            usingTranslatedBody = true,
            translationDiskHydrationPending = true,
        )
        assertEquals("loading_${link.hashCode()}", key)
    }

    @Test
    fun `同链接同译文态时不同列表实例应得到相同 key`() {
        val link = "https://example.com/b"
        val blocksA = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(SpanSegment.TextSpan(text = "same content"))
            )
        )
        val blocksB = listOf(
            ArticleBlock.ParagraphBlock(
                spans = listOf(SpanSegment.TextSpan(text = "same content"))
            )
        )

        val keyA = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocksA,
            usingTranslatedBody = false
        )
        val keyB = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocksB,
            usingTranslatedBody = false
        )

        assertEquals(keyA, keyB)
    }

    @Test
    fun `不同 blocks 数量应得到相同 key，避免 Crossfade 闪烁`() {
        val link = "https://example.com/d"
        val smallBlocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "a")))
        )
        val largeBlocks = List(25) {
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "block $it")))
        }

        val keySmall = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = smallBlocks,
            usingTranslatedBody = false
        )
        val keyLarge = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = largeBlocks,
            usingTranslatedBody = false
        )

        assertEquals(keySmall, keyLarge)
    }

    @Test
    fun `摘要阶段与全文就绪阶段应得到相同 blocks key 以原地 diff`() {
        val link = "https://example.com/fullflip"
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "x")))
        )
        val keyPartial = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false,
            isFullTextBody = false,
        )
        val keyFull = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false,
            isFullTextBody = true,
        )
        assertEquals(keyPartial, keyFull)
    }

    @Test
    fun `译文态切换应改变 blocks key`() {
        val link = "https://example.com/c"
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = "x")))
        )
        val keyOrig = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = false
        )
        val keyTranslated = buildArticleContentKey(
            articleLink = link,
            nativeArticleEnabled = true,
            translationPending = false,
            blocks = blocks,
            usingTranslatedBody = true
        )
        assertNotEquals(keyOrig, keyTranslated)
    }

    @Test
    fun `仅预览与全文后缀互换时应视为 preview full swap`() {
        val h = 42
        val pv = "blocks_${h}_false_pv"
        val ft = "blocks_${h}_false_ft"
        assertTrue(isArticlePreviewFullBodyKeySwap(pv, ft))
        assertTrue(isArticlePreviewFullBodyKeySwap(ft, pv))
    }

    @Test
    fun `译文态或链接不同不应误判为 preview full swap`() {
        assertFalse(isArticlePreviewFullBodyKeySwap("blocks_1_false_pv", "blocks_1_true_ft"))
        assertFalse(isArticlePreviewFullBodyKeySwap("blocks_1_false_pv", "blocks_2_false_ft"))
    }
}
