package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleSnapshotBackfill
import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleSnapshotBackfillTest {

    @Test
    fun `selectLinks 仅返回 feed 内有 block 无 snapshot 的 link 并截断上限`() {
        val feed = listOf("a", "b", "c", "d", "e")
        val blockCached = setOf("a", "b", "c", "d")
        val snapshotExisting = setOf("a", "c")

        val selected = ArticleSnapshotBackfill.selectLinks(
            feedLinks = feed,
            blockCachedLinks = blockCached,
            snapshotExistingLinks = snapshotExisting,
            maxCount = 2,
        )

        assertEquals(listOf("b", "d"), selected)
    }

    @Test
    fun `selectLinks 无候选时返回空列表`() {
        val selected = ArticleSnapshotBackfill.selectLinks(
            feedLinks = listOf("x", "y"),
            blockCachedLinks = emptySet(),
            snapshotExistingLinks = emptySet(),
        )
        assertEquals(emptyList<String>(), selected)
    }
}
