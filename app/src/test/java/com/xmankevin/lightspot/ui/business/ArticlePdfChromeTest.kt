package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.ui.unified.scrollChromeTarget
import org.jetbrains.kotlin.psi.KtCallExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticlePdfChromeTest {
    @Test
    fun bothSurfacesUseTheSameHalfLuminanceThresholdAndThemeFallback() {
        assertEquals(Color.White, scrollChromeTarget(0.499f, Color.Red))
        assertEquals(Color.Black, scrollChromeTarget(0.5f, Color.Red))
        assertEquals(Color.Black, scrollChromeTarget(1f, Color.Red))
        assertEquals(Color.Red, scrollChromeTarget(Float.NaN, Color.Red))
    }

    @Test
    fun eitherVisibleSurfaceKeepsTheSingleSamplerActive() {
        val chrome = ArticlePdfChromeStore(mutableStateOf(Color.Black))
        assertFalse(chrome.visible)
        chrome.favoriteBottomInWindow = 460
        assertTrue(chrome.visible)
        chrome.setIndicatorWidth(280)
        assertTrue(chrome.visible)
        chrome.setIndicatorWidth(0)
        assertTrue(chrome.visible)
        chrome.favoriteBottomInWindow = 0
        assertFalse(chrome.visible)
        chrome.setIndicatorWidth(280)
        assertTrue(chrome.visible)
    }

    @Test
    fun pixelCopyExcludesTheWholeCardAndMovingIndicatorEvenInShortPanes() {
        for (rtl in listOf(true, false)) {
            val area = requireNotNull(pdfChromeSampleArea(420, 330, 270, 20, 260, rtl))
            assertTrue(area.top >= 270 && area.bottom <= 310)
            assertTrue(area.left >= 0 && area.right <= 420)
            assertTrue(if (rtl) area.left >= 260 else area.right <= 160)
            assertTrue(area.width in 1..96 && area.height in 1..72)
        }
        assertNull(pdfChromeSampleArea(420, 330, 315, 20, 260, false))
        assertNull(pdfChromeSampleArea(420, 330, 60, 20, 420, true))
    }

    @Test
    fun hidingTheThumbDoesNotMoveTheSampleOnWidePages() {
        val steady = pdfChromeSampleArea(1080, 1920, 320, 80, 0, false)
        assertEquals(steady, pdfChromeSampleArea(1080, 1920, 320, 80, 400, false))
        assertEquals(96, requireNotNull(steady).width)
        assertEquals(72, steady.height)
    }

    @Test
    fun onlyTheActiveEditionSuppliesOneAnimatedForegroundToBothOverlays() {
        val screen = KotlinAst.parseMain("ui/screens/ArticleScreen.kt")
        assertEquals(1, KotlinAst.callCount(screen, "rememberArticlePdfChrome"))
        for (name in listOf("ArticlePdfFastScroller", "ArticlePdfFavoriteOverlay")) {
            val call = KotlinAst.collect<KtCallExpression>(screen).single { it.calleeExpression?.text == name }
            assertTrue(call.text.hasCode("chrome = pdfChrome"))
        }
        val owner = KotlinAst.parseMain("ui/business/ArticlePdfChrome.kt")
        val host = KotlinAst.parseMain("ui/business/ArticlePdfViewerHost.kt")
        val overlay = KotlinAst.parseMain("ui/business/ArticlePdfFavoriteOverlay.kt")
        val indicator = KotlinAst.parseMain("ui/unified/UnifiedScrollIndicator.kt")
        val sampler = KotlinAst.function(owner, "rememberArticlePdfChrome")
        assertTrue(sampler.text.hasCode("val edition = session.activeEdition"))
        assertTrue(sampler.text.hasCode("LocalPaneActive.current && edition.firstContentDrawn"))
        assertTrue(sampler.text.hasCode("LaunchedEffect(edition, window, lifecycle, rtl)"))
        assertTrue(sampler.text.hasCode("edition.samplePdfViewLuminance("))
        assertEquals(1, listOf(owner, host, overlay).sumOf { KotlinAst.callCount(it, "samplePdfViewLuminance") })
        assertEquals(1, KotlinAst.callCount(sampler, "rememberScrollChromeColor"))
        assertEquals(1, KotlinAst.callCount(indicator, "animateColorAsState"))
        assertTrue(host.text.hasCode("chromeColor = chrome.foreground.value"))
        assertTrue(indicator.text.hasCode("textColor = chromeColor"))
        assertTrue(overlay.text.hasCode("val foreground by chrome.foreground"))
        for (name in listOf("UnifiedExpandableGlassCard", "FavoriteInsightTagsFooter")) {
            val call = KotlinAst.collect<KtCallExpression>(overlay).single { it.calleeExpression?.text == name }
            assertTrue(call.valueArguments.any { it.text.hasCode("contentColor = foreground") })
        }
        val footer = KotlinAst.parseMain("ui/article/ArticleFavoriteInsightTagsFooter.kt")
        assertTrue(footer.text.hasCode("displayOnly = contentColor != null"))
        assertTrue(footer.text.hasCode("contentColor = foreground"))
    }

    @Test
    fun oneStationaryStarIsIndependentOfPreviewAndExpandedLayers() {
        val visual = KotlinAst.parseMain("ui/unified/UnifiedExpandableGlassCard.kt")
        val card = KotlinAst.function(visual, "UnifiedExpandableGlassCard")
        val viewport = KotlinAst.collect<KtCallExpression>(card)
            .single { it.calleeExpression?.text == "UnifiedExpandableViewport" }
        assertEquals(1, KotlinAst.callCount(visual, "UnifiedIcon"))
        assertEquals(1, KotlinAst.callCount(card, "UnifiedIcon"))
        assertEquals(0, KotlinAst.callCount(viewport, "UnifiedIcon"))
        val article = KotlinAst.function(KotlinAst.parseMain("ui/business/UnifiedInsightComponents.kt"), "UnifiedInsightCard")
        for ((owner, icon) in listOf(card to "icon", article to "titleIcon")) {
            val mark = KotlinAst.collect<KtCallExpression>(owner).single { call ->
                call.calleeExpression?.text == "UnifiedIcon" && call.valueArguments.any { it.text.hasCode("image = $icon") }
            }
            assertEquals("MaterialTheme.colorScheme.primary", mark.valueArguments.single {
                it.getArgumentName()?.asName?.asString() == "tint"
            }.getArgumentExpression()?.text)
        }
        assertTrue(card.text.hasCode("iconTint = contentColor"))
        assertTrue(card.text.hasCode("color = contentColor"))
        assertTrue(KotlinAst.function(visual, "GlassCardHeading").text.hasCode("color = contentColor"))
    }
}
