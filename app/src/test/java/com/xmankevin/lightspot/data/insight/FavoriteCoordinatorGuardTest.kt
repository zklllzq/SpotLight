package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteCoordinatorGuardTest {
    @Test
    fun favoriteCoordinators_liveInDataInsight_noAppContainer_noHomeViewModel() {
        for (rel in listOf(
            "data/insight/favorite/FavoriteActionsCoordinator.kt",
            "data/insight/favorite/FavoriteSummaryCoordinator.kt",
            "data/insight/favorite/FavoriteMutationService.kt",
            "data/insight/topic/TopicCoordinator.kt",
        )) {
            val src = SourceGuard.read(rel)
            assertFalse("$rel AppContainer", src.hasCode("AppContainer."))
            assertFalse("$rel ui import", src.hasCode("com.xmankevin.lightspot.ui."))
            assertFalse("$rel HomeViewModel", src.hasCode("HomeViewModel"))
            assertFalse("$rel HomeUiState", src.hasCode("HomeUiState"))
        }
        assertTrue(
            SourceGuard.read("data/insight/favorite/FavoriteMutationService.kt")
                .hasCode("suspend fun toggleFavorite(link: String)"),
        )
        assertTrue(
            SourceGuard.read("data/insight/favorite/FavoriteActionsCoordinator.kt")
                .hasCode("mutations.toggleFavorite(link)"),
        )
        assertTrue(
            SourceGuard.read("data/insight/favorite/FavoriteSummaryCoordinator.kt")
                .hasCode("class FavoriteSummaryCoordinator("),
        )
    }

    @Test
    fun toggleFavorite_singleMutationDefinition_readLaterDoesNotWriteFavoritesDataStore() {
        val mutation = SourceGuard.read("data/insight/favorite/FavoriteMutationService.kt")
        val actions = SourceGuard.read("data/insight/favorite/FavoriteActionsCoordinator.kt")
        val readLater = SourceGuard.read("ui/screens/ReadLaterViewModel.kt")
        assertEquals(
            1,
            Regex("""suspend fun toggleFavorite\(link: String\)""").findAll(mutation).count(),
        )
        assertFalse(actions.hasCode("favoritesDataStore.addFavorite"))
        assertFalse(actions.hasCode("favoritesDataStore.removeFavorite"))
        assertFalse(readLater.hasCode("favoritesDataStore.addFavorite"))
        assertFalse(readLater.hasCode("favoritesDataStore.removeFavorite"))
        assertTrue(readLater.hasCode("favoriteMutations.setFavorite"))
    }
}
