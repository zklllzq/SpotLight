package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.prefs.FAV_AUTO_FAIL_EMPTY_OUTPUT
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticlePdfFavoriteOverlayTest {
    @Test
    fun absentOrEmptyPayloadDoesNotShowAnEmptyCard() {
        assertNull(pdfFavoriteOverlayContent(null))
        assertNull(pdfFavoriteOverlayContent(FavoriteAutoSummaryEntry("", emptyList(), 0L, FAV_AUTO_FAIL_EMPTY_OUTPUT)))
        assertNull(pdfFavoriteOverlayContent(FavoriteAutoSummaryEntry("（字数：0）", listOf("  "), 0L)))
    }

    @Test
    fun summaryHasPreviewPriorityAndAllTagsRemainAvailableWhenExpanded() {
        val entry = FavoriteAutoSummaryEntry(" 论文摘要（字数：4）", listOf(" 研究", "", "方法", "研究"), 0L)
        val content = requireNotNull(pdfFavoriteOverlayContent(entry))
        assertEquals("论文摘要", content.summary)
        assertEquals(content.summary, content.preview)
        assertEquals(listOf("研究", "方法"), content.tags)
        assertEquals("研究 · 方法", pdfFavoriteOverlayContent(entry.copy(oneLineSummary = " "))?.preview)
        assertEquals("论文摘要", pdfFavoriteOverlayContent(entry.copy(tags = emptyList()))?.preview)
    }

    @Test
    fun upwardTravelAccumulatesPastSlopEvenOnALaterPage() {
        val gesture = PdfFavoriteFoldPolicy(touchSlop = 8f)
        val atRest = PdfFavoriteScrollSample(5, -500f, 1f, interacting = false)
        assertFalse(gesture.shouldFold(atRest))
        val drag = atRest.copy(interacting = true)
        assertFalse(gesture.shouldFold(drag))
        assertFalse(gesture.shouldFold(drag.copy(pageTopPx = -504f)))
        assertFalse(gesture.shouldFold(drag.copy(pageTopPx = -508f)))
        assertTrue(gesture.shouldFold(drag.copy(pageTopPx = -509f)))
    }

    @Test
    fun reopeningDuringFlingOnlyFoldsOnAnotherUpwardGesture() {
        val reopened = PdfFavoriteFoldPolicy(touchSlop = 8f)
        val resting = PdfFavoriteScrollSample(3, -800f, 1f, interacting = false)
        assertFalse(reopened.shouldFold(resting))
        assertFalse(reopened.shouldFold(resting.copy(page = 4)))
        assertFalse(reopened.shouldFold(resting.copy(page = 0, pageTopPx = 120f)))
        assertFalse(reopened.shouldFold(resting.copy(page = 9)))
        val drag = resting.copy(page = 9, interacting = true)
        assertFalse(reopened.shouldFold(drag))
        assertFalse(reopened.shouldFold(drag.copy(pageTopPx = -300f)))
        assertTrue(reopened.shouldFold(drag.copy(pageTopPx = -340f)))
    }

    @Test
    fun pageCrossingUsesPageDirectionNotResetOffset() {
        val gesture = PdfFavoriteFoldPolicy(touchSlop = 8f)
        val drag = PdfFavoriteScrollSample(3, 20f, 1f, interacting = true)
        assertFalse(gesture.shouldFold(drag))
        assertFalse(gesture.shouldFold(drag.copy(page = 2, pageTopPx = -950f)))
        assertTrue(gesture.shouldFold(drag))
    }

    @Test
    fun zoomDoesNotFoldUntilANewGesture() {
        val gesture = PdfFavoriteFoldPolicy(touchSlop = 8f)
        val start = PdfFavoriteScrollSample(0, 100f, 1f, interacting = false)
        val pinch = start.copy(zoom = 2f, pageTopPx = -400f, interacting = true)
        assertFalse(gesture.shouldFold(start))
        assertFalse(gesture.shouldFold(pinch))
        assertFalse(gesture.shouldFold(pinch.copy(page = 1)))
        assertFalse(gesture.shouldFold(pinch.copy(interacting = false)))
        assertTrue(gesture.shouldFold(pinch.copy(pageTopPx = -440f)))
    }

    @Test
    fun usesOneLiveBottomBarPlateAroundTheSummaryViewportAndOneToggle() {
        val business = KotlinAst.parseMain("ui/business/ArticlePdfFavoriteOverlay.kt")
        val overlay = KotlinAst.function(business, "ArticlePdfFavoriteOverlay")
        assertTrue(overlay.text.hasCode("mutableStateOf(true)"))
        assertTrue(overlay.text.hasCode("expanded = !expanded"))
        assertTrue(overlay.text.hasCode("val edition = scrollStore.activeEdition"))
        assertTrue(overlay.text.hasCode("LaunchedEffect(edition, slop)"))
        assertTrue(overlay.text.hasText("article.pdf.favorite.toggle"))
        assertEquals(1, KotlinAst.callCount(overlay, "FavoriteInsightTagsFooter"))
        assertEquals(1, KotlinAst.callCount(overlay, "UnifiedExpandableGlassCard"))
        val visual = KotlinAst.parseMain("ui/unified/UnifiedExpandableGlassCard.kt")
        val card = KotlinAst.function(visual, "UnifiedExpandableGlassCard")
        assertEquals(1, KotlinAst.callCount(card, "UnifiedExpandableViewport"))
        assertEquals(1, KotlinAst.callCount(card, "UnifiedCircleButton"))
        assertEquals(1, KotlinAst.callCount(card, "FrostedBarBackgroundLayer"))
        assertTrue(card.text.hasCode("backdrop = resolveGlassSampleBackdrop(GlassSampleRole.TopBarList)"))
        assertTrue(card.text.hasCode("style = LiquidGlassSolutionCStyle.BottomBar"))
        assertTrue(card.text.hasCode("cliId = cliId"))
        for (file in listOf(business, visual)) {
            assertEquals(0, KotlinAst.callCount(file, "rememberLayerBackdrop"))
            assertEquals(0, KotlinAst.callCount(file, "layerBackdrop"))
        }
    }

    @Test
    fun screenTakesTheEntryFromTheSessionViewModelInsteadOfDecidingItself() {
        val screen = KotlinAst.parseMain("ui/screens/ArticleScreen.kt")
        assertTrue(screen.text.hasCode("articleSession.pdfFavoriteSummary.collectAsStateWithLifecycle()"))
        assertTrue(screen.text.hasCode("entry = pdfFavoriteSummary,"))
        assertFalse(screen.text.hasCode("fromPdf"))
        val vm = KotlinAst.parseMain("ui/article/ArticleSessionViewModel.kt")
        val observe = KotlinAst.function(vm, "observePdfFavoriteSummary")
        assertTrue(observe.text.hasCode("it.fromPdf && link != null && link in favorites"))
    }
}
