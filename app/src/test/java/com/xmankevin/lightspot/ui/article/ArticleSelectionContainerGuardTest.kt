package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：文章页不得用一份 [androidx.compose.foundation.text.selection.SelectionContainer]
 * 包住整个 LazyColumn。子项回收后 SelectionManager 按失效 selectableId 查表会闪退。
 *
 * 正文跨段落连选：在 `article_body_document` 这一项内部挂 SelectionContainer。
 * AI 速览 / AI 收藏正文仍须可复制：走卡片内独立 [com.xmankevin.lightspot.ui.unified.SelectableCopyText]。
 */
class ArticleSelectionContainerGuardTest {

    @Test
    fun articleBlockListMustNotWrapLazyColumnWithSelectionContainer() {
        val source = readMain("ui/article/ArticleBlockList.kt")
        val compact = source.replace(Regex("\\s+"), "")
        assertFalse(
            "禁止 SelectionContainer 包住 LazyColumn",
            compact.contains("SelectionContainer{LazyColumn"),
        )
        assertTrue(
            "正文跨段落选区须在 article_body_document 项内",
            source.hasCode("ArticleBodyDocumentItemKey"),
        )
        assertTrue(
            "文档项内须有 SelectionContainer（不得包整列）",
            compact.contains("item(key=ArticleBodyDocumentItemKey") &&
                compact.contains("SelectionContainer{"),
        )
        assertTrue(
            "获焦不得把超高正文 item 滚到 leading edge",
            source.hasCode("ArticleBodyBringIntoViewSpec"),
        )
        assertTrue(source.hasCode("LazyColumn("))
    }

    @Test
    fun articleBodyRichTextMustNotNestSelectableCopyText() {
        val renderer = readMain("ui/article/NativeArticleRenderer.kt")
        val richText = KotlinAst.functionTail(readMain("ui/article/NativeArticleRichText.kt"), "ArticleRichText")
        assertFalse(
            "正文富文本嵌套 SelectableCopyText 会截获选区，跨段落连选失效",
            richText.hasCode("SelectableCopyText"),
        )
        val title = renderer.substringAfter("fun ArticleTitleView(")
            .substringBefore("val ArticleTitleVerticalPadding")
        assertTrue(
            "标题仍为独立选区",
            title.hasCode("SelectableCopyText"),
        )
        assertTrue(
            "图/视频等须 DisableSelection，避免选区手柄落在媒体上",
            renderer.hasCode("DisableSelection"),
        )
    }

    @Test
    fun imageCaptionStaysSelectableInBodyDocument() {
        val list = readMain("ui/article/ArticleBlockList.kt")
        val excludes = list.let { KotlinAst.functionTail(it, "excludesArticleBodyTextSelection") }
        assertFalse(
            "ImageBlock 含图下描述，不得整块 DisableSelection",
            excludes.hasCode("ImageBlock"),
        )
        val renderer = readMain("ui/article/NativeArticleRenderer.kt")
        val imageView = renderer.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue("图片本体须 DisableSelection", imageView.hasCode("DisableSelection"))
        assertTrue(
            "图下描述须 DisplayText，留在正文选区文档内",
            imageView.hasCode("DisplayText(") &&
                imageView.hasCode("DisplayTextKind.Description"),
        )
        val imageBranch = renderer.substringAfter("is ArticleBlock.ImageBlock ->")
            .substringBefore("is ArticleBlock.QuoteBlock")
        assertFalse(
            "RenderBlock 不得再把整个 ImageBlockView 包进 DisableSelection",
            imageBranch.replace(Regex("\\s+"), "").contains("DisableSelection{ImageBlockView"),
        )
    }

    @Test
    fun aiInsightAndFavoriteBodyRemainCopyableWithoutSelectingTags() {
        val insight = readMain("ui/business/UnifiedInsightComponents.kt")
        val card = insight.let { KotlinAst.functionTail(it, "UnifiedInsightCard") }
        assertTrue(
            "AI 速览 / AI 收藏正文须 SelectableCopyText",
            card.hasCode("SelectableCopyText"),
        )
        assertTrue(
            "标题行标签不得进入选区 registrar",
            card.hasCode("DisableSelection"),
        )
        assertTrue(
            "收藏标签 footer 须 DisableSelection，避免 chip 进出组合打乱 selectableId",
            card.hasCode("footer?.let { DisableSelection { it() } }"),
        )
        val blockList = readMain("ui/article/ArticleBlockList.kt")
        assertTrue(blockList.hasCode("UnifiedAiInsightCard("))
        assertTrue(blockList.hasCode("AiCapability.FAVORITE_SUMMARY.displayName"))
        assertTrue(blockList.hasCode("buildMergedArticleInsightDisplay("))
    }

    @Test
    fun selectableCopyTextDocumentsLazyColumnBan() {
        val source = SourceGuard.readRaw("ui/unified/SelectableCopyText.kt")
        assertTrue(source.contains("禁止"))
        assertTrue(source.contains("LazyColumn"))
        assertTrue(source.contains("SelectionContainer"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
