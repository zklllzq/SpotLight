package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.favorite.buildFavoriteHiddenTagsExclusionHint
import com.xmankevin.lightspot.data.insight.favorite.filterFavoriteTagsExcludingHidden
class FavoriteHiddenTagsFilterTest {

    @Test
    fun filterFavoriteTagsExcludingHidden_removesHiddenOnly() {
        val filtered = filterFavoriteTagsExcludingHidden(
            listOf("科技", " 隐藏 ", "AI", "隐藏"),
            setOf("隐藏"),
        )
        assertEquals(listOf("科技", "AI"), filtered)
    }

    @Test
    fun buildFavoriteHiddenTagsExclusionHint_emptyWhenNoHidden() {
        assertEquals("", buildFavoriteHiddenTagsExclusionHint(emptySet()))
    }

    @Test
    fun buildFavoriteHiddenTagsExclusionHint_listsSortedHiddenTags() {
        val hint = buildFavoriteHiddenTagsExclusionHint(setOf("ZZ", "AA"))
        assertTrue(hint.contains("AA"))
        assertTrue(hint.contains("ZZ"))
        assertTrue(hint.contains("禁止生成"))
    }
}
