package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryTaskPolicy
class FavoriteSummaryTaskPolicyTest {

    @Test
    fun leavingArticleDoesNotCancelFavorite() {
        assertFalse(FavoriteSummaryTaskPolicy.shouldCancelFavoriteOnArticleClose())
    }

    @Test
    fun otherLinkFinishDoesNotClearCurrentGenerating() {
        val afterB = FavoriteSummaryTaskPolicy.applyLinkGenerating(setOf("A", "B"), "B", false)
        assertTrue(afterB.contains("A"))
        assertTrue(FavoriteSummaryTaskPolicy.uiGenerating(afterB, "A"))
        assertFalse(FavoriteSummaryTaskPolicy.uiGenerating(afterB, "B"))
    }

    @Test
    fun articleHelperDoesNotCancelFavoriteJobs() {
        val src = locate("ArticleSessionCoordinator.kt")
        assertFalse(src.hasCode("cancelFavoriteSummaryTaskForLink"))
        assertFalse(src.hasCode("favoriteSummaryJobs"))
    }

    @Test
    fun homeViewModelUsesPerLinkGenerating() {
        val src = locateVm()
        assertTrue(src.hasCode("FavoriteSummaryTaskPolicy"))
        assertTrue(src.hasCode("applyLinkGenerating") || src.hasCode("uiGenerating"))
    }

    private fun locate(name: String): String = SourceGuard.read(
        if (name == "ArticleSessionCoordinator.kt") "data/article/$name" else "ui/screens/$name",
    )

    private fun locateVm(): String = locate("HomeViewModel.kt")
}
