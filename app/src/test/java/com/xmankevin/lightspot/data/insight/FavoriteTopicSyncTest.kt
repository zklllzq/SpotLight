package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.favorite.FavoriteTopicSync
class FavoriteTopicSyncTest {

    private val summaries = mapOf(
        "a" to listOf("AI", "芯片"),
        "b" to listOf("汽车"),
    )
    private val favorites = setOf("a")

    @Test
    fun computeReferencedTagsInFavorites_includesHidden() {
        val ref = FavoriteTopicSync.computeReferencedTagsInFavorites(summaries, favorites)
        assertEquals(setOf("AI", "芯片"), ref)
    }

    @Test
    fun computeLiveFavoriteTagUniverse_excludesHiddenAndUnfavorited() {
        val live = FavoriteTopicSync.computeLiveFavoriteTagUniverse(
            summaryTagsByLink = summaries,
            favoriteLinks = favorites,
            hiddenTags = setOf("芯片"),
        )
        assertEquals(setOf("AI"), live)
    }

    @Test
    fun collectTagsForClassification_sortedExcludesHidden() {
        val tags = FavoriteTopicSync.collectTagsForClassification(
            summaryTagsByLink = mapOf("a" to listOf("芯片", "AI")),
            favoriteLinks = setOf("a"),
            hiddenTags = setOf("芯片"),
        )
        assertEquals(listOf("AI"), tags)
    }

    @Test
    fun pruneTagToTopic_keepsHiddenReferencedOrphans() {
        val pruned = FavoriteTopicSync.pruneTagToTopic(
            tagToTopic = mapOf("芯片" to "科技", "孤儿" to "汽车"),
            referencedTags = setOf("芯片"),
        )
        assertEquals(mapOf("芯片" to "科技"), pruned)
    }

    @Test
    fun preserveHiddenTagMappingsOnReclassify_onlyHidden() {
        val preserved = FavoriteTopicSync.preserveHiddenTagMappingsOnReclassify(
            tagToTopic = mapOf(
                "隐藏标" to "自定义主题",
                "可见标" to "科技",
            ),
            hiddenTags = setOf("隐藏标"),
        )
        assertEquals(mapOf("隐藏标" to "自定义主题"), preserved)
    }

    @Test
    fun computeRemovalImpact_prunesOrphanTagMappings() {
        val impact = FavoriteTopicSync.computeRemovalImpact(
            removedLinkTags = setOf("孤儿"),
            tagToTopic = mapOf("孤儿" to "科技", "仍活" to "汽车"),
            referencedTags = setOf("仍活"),
        )
        assertTrue(impact.tagToTopicChanged)
        assertEquals(mapOf("仍活" to "汽车"), impact.prunedTagToTopic)
        assertEquals(setOf("孤儿"), impact.removedTags)
    }

    @Test
    fun planRename_updatesTagsAndRemovesOldMapping() {
        val result = FavoriteTopicSync.planRename(
            oldTag = "芯片",
            newTag = "半导体",
            summaryTagsByLink = summaries,
            favoriteLinks = favorites,
            tagToTopic = mapOf("芯片" to "科技", "汽车" to "出行"),
            hiddenTags = emptySet(),
        )
        requireNotNull(result)
        assertEquals(listOf("AI", "半导体"), result.updatedSummaryTagsByLink["a"])
        assertEquals(mapOf("汽车" to "出行"), result.updatedTagToTopic)
        assertEquals(mapOf("芯片" to "半导体"), result.updatedTagRenameAliases)
        assertTrue(result.shouldRunClassification)
    }

    @Test
    fun planRename_mergeExistingTag_skipsClassification() {
        val result = FavoriteTopicSync.planRename(
            oldTag = "芯片",
            newTag = "AI",
            summaryTagsByLink = summaries,
            favoriteLinks = favorites,
            tagToTopic = mapOf("芯片" to "科技", "AI" to "科技"),
            hiddenTags = emptySet(),
        )
        requireNotNull(result)
        assertEquals(listOf("AI"), result.updatedSummaryTagsByLink["a"])
        assertFalse(result.shouldRunClassification)
    }

    @Test
    fun planRename_rejectsHiddenTag() {
        assertEquals(
            null,
            FavoriteTopicSync.planRename(
                oldTag = "芯片",
                newTag = "半导体",
                summaryTagsByLink = summaries,
                favoriteLinks = favorites,
                tagToTopic = emptyMap(),
                hiddenTags = setOf("芯片"),
            ),
        )
    }

    @Test
    fun computeRemovalImpact_noChangeWhenTagStillReferenced() {
        val impact = FavoriteTopicSync.computeRemovalImpact(
            removedLinkTags = setOf("共享"),
            tagToTopic = mapOf("共享" to "科技"),
            referencedTags = setOf("共享"),
        )
        assertFalse(impact.tagToTopicChanged)
    }

    @Test
    fun applyTagRenameAliases_mapsOldNameToCanonical() {
        val aliases = mapOf("芯片" to "半导体", "IC" to "半导体")
        assertEquals(
            listOf("半导体", "AI"),
            FavoriteTopicSync.applyTagRenameAliases(listOf("芯片", "AI"), aliases),
        )
        assertEquals(
            listOf("半导体"),
            FavoriteTopicSync.applyTagRenameAliases(listOf("IC", "芯片"), aliases),
        )
    }

    @Test
    fun planRenameAliasUpdate_followsChainRename() {
        val afterFirst = FavoriteTopicSync.planRenameAliasUpdate("芯片", "半导体", emptyMap())
        val afterSecond = FavoriteTopicSync.planRenameAliasUpdate("半导体", "集成电路", afterFirst)
        assertEquals(mapOf("芯片" to "集成电路", "半导体" to "集成电路"), afterSecond)
        assertEquals(
            "集成电路",
            FavoriteTopicSync.resolveRenamedTag("芯片", afterSecond),
        )
    }
}
