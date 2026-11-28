package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class FeedCacheWarmupCoordinatorTest {

    @Test
    fun publish_updatesWarmedSnapshotAndMeta() {
        val coordinator = FeedCacheWarmupCoordinator()
        val items = listOf(
            FeedItem(title = "a", link = "https://a", description = "", pubDate = "2026-01-01", source = "s"),
        )
        coordinator.publish(items, revision = 42L)
        assertEquals(items, coordinator.warmedSnapshot())
        assertEquals(42L, coordinator.meta.value.revision)
        assertNotNull(coordinator.meta.value.signature)
    }

    @Test
    fun buildSignature_stableForSameItems() {
        val items = listOf(
            FeedItem(title = "a", link = "https://a", description = "", pubDate = "2026-01-01", source = "s"),
            FeedItem(title = "b", link = "https://b", description = "", pubDate = "2026-01-02", source = "s"),
        )
        assertEquals(
            FeedCacheWarmupCoordinator.buildSignature(items),
            FeedCacheWarmupCoordinator.buildSignature(items),
        )
    }

    @Test
    fun publish_updatesWhenVisibleFieldsChangeEvenIfLinksSame() {
        val coordinator = FeedCacheWarmupCoordinator()
        val first = listOf(
            FeedItem(title = "old", link = "https://a", description = "", pubDate = "2026-01-01", source = "s"),
        )
        coordinator.publish(first, revision = 1L)
        val second = listOf(
            FeedItem(title = "new", link = "https://a", description = "", pubDate = "2026-01-01", source = "s"),
        )
        coordinator.publish(second, revision = 2L)
        assertEquals("new", coordinator.warmedSnapshot()?.single()?.title)
        assertEquals(2L, coordinator.meta.value.revision)
    }

    @Test
    fun clear_dropsWarmedSnapshot() {
        val coordinator = FeedCacheWarmupCoordinator()
        coordinator.publish(
            listOf(FeedItem(title = "a", link = "https://a", description = "", pubDate = "2026-01-01", source = "s")),
            revision = 9L,
        )
        coordinator.clear()
        assertEquals(null, coordinator.warmedSnapshot())
        assertEquals(0L, coordinator.meta.value.revision)
        assertEquals("0", coordinator.meta.value.signature)
    }

    @Test
    fun publish_updatesWhenNewLinkAppears() {
        val coordinator = FeedCacheWarmupCoordinator()
        coordinator.publish(
            listOf(FeedItem(title = "a", link = "https://a", description = "", pubDate = "2026-01-01", source = "s")),
            revision = 1L,
        )
        coordinator.publish(
            listOf(
                FeedItem(title = "a", link = "https://a", description = "", pubDate = "2026-01-01", source = "s"),
                FeedItem(title = "b", link = "https://b", description = "", pubDate = "2026-01-02", source = "s"),
            ),
            revision = 2L,
        )
        assertEquals(2, coordinator.warmedSnapshot()?.size)
        assertEquals(2L, coordinator.meta.value.revision)
    }
}
