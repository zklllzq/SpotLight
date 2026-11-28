package com.xmankevin.lightspot.fakes

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyArticleDetailSnapshotRebuildDepsTest {

    @Test
    fun emptyDepsReturnNoSnapshotData() = runBlocking {
        val deps = EmptyArticleDetailSnapshotRebuildDeps()
        val item = FakeFeedItem.sample()
        assertNull(deps.getFeedItemForLink(item.link))
        assertTrue(deps.getCachedFeedItems().isEmpty())
        assertNull(deps.getArticleBlockCache(item.link))
        assertTrue(deps.getFavoriteLinks().isEmpty())
    }
}
