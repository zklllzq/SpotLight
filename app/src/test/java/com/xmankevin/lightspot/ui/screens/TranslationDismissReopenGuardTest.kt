package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.data.llm.translate.canonicalTranslationOrNull
import com.xmankevin.lightspot.data.llm.translate.isCompleteDiskTranslation
import com.xmankevin.lightspot.data.llm.translate.shouldApplyTranslationResultToOpenArticleUi
import com.xmankevin.lightspot.data.llm.translate.shouldReuseDiskTranslation
import com.xmankevin.lightspot.data.llm.translate.shouldToggleBackToCachedTranslation
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationDismissReopenGuardTest {

    @Test
    fun shouldApplyTranslationResultToOpenArticleUi_onlyWhenSameLinkAndNotClosing() {
        assertTrue(
            shouldApplyTranslationResultToOpenArticleUi(
                selectedLink = "https://a",
                isArticleClosing = false,
                translatedLink = "https://a",
            ),
        )
        assertFalse(
            shouldApplyTranslationResultToOpenArticleUi(
                selectedLink = null,
                isArticleClosing = false,
                translatedLink = "https://a",
            ),
        )
        assertFalse(
            shouldApplyTranslationResultToOpenArticleUi(
                selectedLink = "https://a",
                isArticleClosing = true,
                translatedLink = "https://a",
            ),
        )
        assertFalse(
            shouldApplyTranslationResultToOpenArticleUi(
                selectedLink = "https://b",
                isArticleClosing = false,
                translatedLink = "https://a",
            ),
        )
    }

    @Test
    fun shouldReuseDiskTranslation_ignoresMemoryOnlyStaleSnapshot() {
        assertFalse(shouldReuseDiskTranslation(disk = null, sourcePlain = "a".repeat(200)))
        val disk = TranslationCacheEntry(
            translatedTitle = "标题",
            translatedBody = "译".repeat(80),
            generatedAt = 1L,
        )
        assertTrue(shouldReuseDiskTranslation(disk, sourcePlain = "a".repeat(200)))
    }

    @Test
    fun shouldReuseDiskTranslation_doesNotRejectDenseZhAgainstLongEn() {
        // 英→中可见字长常 < 原文 0.36，不得因此拒绝复用
        val disk = TranslationCacheEntry(
            translatedTitle = "标题",
            translatedBody = "译".repeat(40),
            generatedAt = 1L,
        )
        assertTrue(shouldReuseDiskTranslation(disk, sourcePlain = "word ".repeat(80).trim()))
    }

    @Test
    fun shouldToggleBackToCachedTranslation_whenViewingOriginalWithMemoryHit() {
        assertTrue(
            shouldToggleBackToCachedTranslation(
                isTranslating = false,
                showOriginal = true,
                translatedTitle = "标题",
                translatedBody = "正文",
            ),
        )
        assertFalse(
            shouldToggleBackToCachedTranslation(
                isTranslating = false,
                showOriginal = false,
                translatedTitle = "标题",
                translatedBody = "正文",
            ),
        )
        assertFalse(
            shouldToggleBackToCachedTranslation(
                isTranslating = false,
                showOriginal = true,
                translatedTitle = "",
                translatedBody = "正文",
            ),
        )
    }

    @Test
    fun isCompleteDiskTranslation_rejectsPartial() {
        val partial = TranslationCacheEntry(
            translatedTitle = "标题",
            translatedBody = "部分译文",
            generatedAt = 1L,
            partialSuccess = true,
        )
        assertTrue(shouldReuseDiskTranslation(partial, sourcePlain = "a".repeat(200)))
        assertFalse(isCompleteDiskTranslation(partial))
        val full = TranslationCacheEntry("标题", "全文译文", 1L)
        assertTrue(isCompleteDiskTranslation(full))
    }

    @Test
    fun canonicalTranslationOrNull_requiresTitleAndBody() {
        assertEquals(null, canonicalTranslationOrNull(null))
        assertEquals(
            null,
            canonicalTranslationOrNull(TranslationCacheEntry("标题", "", 1L)),
        )
        val ok = TranslationCacheEntry("标题", "正文", 1L)
        assertEquals(ok, canonicalTranslationOrNull(ok))
    }

    @Test
    fun openArticle_firstFrameBodyState_readsBodyPreferenceNotTitleListPreference() {
        // 首帧正文态只能读正文偏好内存 map（ShowOriginalDataStore 水合）；
        // 列表标题偏好 map 会被关闭瞬态回写污染，曾导致已译文章「先原文后译文」
        val helper = readMain("data/article/ArticleSessionCoordinator.kt")
        assertTrue(
            helper.hasCode("rememberedShowOriginalInMemory = current.article.itemBodyShowOriginal[item.link]"),
        )
        assertFalse(
            helper.hasCode("rememberedShowOriginalInMemory = current.article.itemTitleShowOriginal[item.link]"),
        )
    }

    @Test
    fun resolveArticleDisplayTitle_singleResolverForAllRenderPoints() {
        // 唯一解析入口：显示原文态或无译文标题 → 原文；否则译文
        assertEquals("原文题", resolveArticleDisplayTitle(showOriginal = true, translatedTitle = "译文题", originalTitle = "原文题"))
        assertEquals("原文题", resolveArticleDisplayTitle(showOriginal = false, translatedTitle = "", originalTitle = "原文题"))
        assertEquals("译文题", resolveArticleDisplayTitle(showOriginal = false, translatedTitle = "译文题", originalTitle = "原文题"))
        // 顶栏与正文标题必须同源。加载、空态和失败页只收状态，不再接收文章标题。
        val screen = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreen.kt"), "ArticleScreen")
        val bar = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenState.kt"), "ArticleTopBarTitle")
        val body = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenAnimatedBody.kt"), "ArticleScreenAnimatedBody")
        val page = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenPlaceholders.kt"), "articleEmptyPage")
        assertEquals(1, KotlinAst.callCount(bar, "resolveArticleDisplayTitle"))
        assertTrue(bar.text.hasCode("text = displayTitle"))
        assertTrue(screen.text.hasCode("val displayedTitleForBody = resolveArticleDisplayTitle("))
        assertTrue(screen.text.hasCode("displayedTitleForBody = displayedTitleForBody"))
        assertTrue(body.text.hasCode("displayTitle = displayedTitleForBody"))
        val overlay = KotlinAst.function(KotlinAst.parseMain("ui/screens/ArticleScreenAnimatedBody.kt"), "ArticleEmptyPageOverlay")
        assertEquals(1, KotlinAst.callCount(body, "ArticleEmptyPageOverlay"))
        assertEquals(1, KotlinAst.callCount(overlay, "UnifiedEmptyStateOverlay"))
        assertEquals(1, KotlinAst.callCount(overlay, "articleEmptyPage"))
        assertFalse(body.text.hasCode("title = article.title"))
        assertEquals(listOf("contentKey", "fileBody", "firstPdfContentDrawn", "pdfOpenFailed", "browserRemainingSeconds", "clientRender"),
            page.valueParameters.map { it.name })
        assertEquals(0, KotlinAst.referenceCount(page, "title"))
    }

    @Test
    fun openArticle_firstFrame_alignsWithListDisplayCopyWhenMemoryTranslationMissing() {
        // 内存译文未水合时，首帧标题/译文态须与列表所见（DCS formattedTitles）对齐，
        // 禁止默认回退原文标题造成「先原文后译文」
        // ArticleSessionCoordinator 经 host.formattedTitle 读列表 DCS（不再直读 HomeUiState.displayCopy）
        val helper = readMain("data/article/ArticleSessionCoordinator.kt")
        assertTrue(helper.hasCode("host.formattedTitle(item.link)"))
        assertTrue(helper.hasCode("listShowingTranslatedTitle"))
        assertTrue(helper.hasCode("memTrans == null -> !listShowingTranslatedTitle"))
    }

    @Test
    fun closeArticle_writebackGatedOnHydratedDisplayState() {
        // 关闭时只有显示态已水合稳定才回写偏好，禁止把水合前的原文瞬态固化
        val helper = readMain("data/article/ArticleSessionCoordinator.kt")
        val closeStart = helper.indexOf("fun closeArticle(")
        val closeEnd = helper.indexOf("fun finalizeCloseArticle", closeStart)
        val window = helper.substring(closeStart, closeEnd)
        assertTrue(window.hasCode("translationHydratedFromDisk"))
        assertTrue(window.hasCode("displayStateSettled"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
