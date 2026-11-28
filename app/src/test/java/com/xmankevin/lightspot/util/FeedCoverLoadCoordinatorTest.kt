package com.xmankevin.lightspot.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
class FeedCoverLoadCoordinatorTest {

    @After
    fun tearDown() {
        FeedCoverLoadCoordinator.resetForTest()
    }

    @Test
    fun notifyCoverFailed_thenAvailable_clearsFailedAndBumpsEpoch() {
        val url = "https://cdn.example/cover.jpg"
        FeedCoverLoadCoordinator.notifyCoverFailed(url)
        var snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(FeedCoverLoadCoordinator.isFailed(url, snap))

        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        snap = FeedCoverLoadCoordinator.snapshot.value
        assertFalse(FeedCoverLoadCoordinator.isFailed(url, snap))
        assertEquals(1L, snap.urlRevisions[url])
        assertEquals(1L, FeedCoverLoadCoordinator.loadEpoch(url, snap))
    }

    @Test
    fun notifyFeedRefreshCompleted_clearsFailedAndBumpsUrlRevisionsOnly() {
        FeedCoverLoadCoordinator.notifyCoverFailed("https://a.example/1.jpg")
        FeedCoverLoadCoordinator.notifyCoverFailed("https://b.example/2.jpg")
        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted(
            newCoverUrls = setOf("https://c.example/new.jpg"),
        )
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(snap.failedStates.isEmpty())
        assertTrue(snap.permanentlyFailedUrls.isEmpty())
        assertEquals(0L, snap.refreshEpoch)
        assertEquals(1L, snap.urlRevisions["https://a.example/1.jpg"])
        assertEquals(1L, snap.urlRevisions["https://b.example/2.jpg"])
        assertEquals(1L, snap.urlRevisions["https://c.example/new.jpg"])
    }

    @Test
    fun notifyCoverAvailable_onNeverFailed_addsAvailableWithoutBump() {
        val url = "https://c.example/x.jpg"
        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(FeedCoverLoadCoordinator.isCoverAvailable(url, snap))
        assertEquals(0L, FeedCoverLoadCoordinator.loadEpoch(url, snap))
    }

    @Test
    fun loadEpoch_combinesRefreshAndUrlRevision() {
        val url = "https://c.example/x.jpg"
        FeedCoverLoadCoordinator.notifyCoverFailed(url)
        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertEquals(1L, FeedCoverLoadCoordinator.loadEpoch(url, snap))
    }

    @Test
    fun notifyFeedRefreshCompleted_bumpsOnlyFailedAndNewUrls_perUrlRefresh() {
        val failed = "https://a.example/failed.jpg"
        val untouched = "https://b.example/ok.jpg"
        val newCover = "https://c.example/new.jpg"

        FeedCoverLoadCoordinator.notifyCoverFailed(failed)
        FeedCoverLoadCoordinator.notifyCoverAvailable(untouched)

        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted(newCoverUrls = setOf(newCover))

        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertEquals(0L, snap.refreshEpoch)
        assertEquals(1L, snap.urlRevisions[failed])
        assertFalse(snap.urlRevisions.containsKey(untouched))
        assertEquals(1L, snap.urlRevisions[newCover])
        assertTrue(FeedCoverLoadCoordinator.isCoverAvailable(untouched, snap))
    }

    @Test
    fun notifyFeedRefreshCompleted_noTargets_keepsUrlRevisionsUnchanged() {
        val url = "https://d.example/stable.jpg"
        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted()
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertEquals(0L, snap.refreshEpoch)
        assertFalse(snap.urlRevisions.containsKey(url))
        assertTrue(FeedCoverLoadCoordinator.isCoverAvailable(url, snap))
    }

    @Test
    fun backoffDelayMs_doublesUntilCap() {
        assertEquals(30_000L, FeedCoverLoadCoordinator.backoffDelayMs(1))
        assertEquals(60_000L, FeedCoverLoadCoordinator.backoffDelayMs(2))
        assertEquals(120_000L, FeedCoverLoadCoordinator.backoffDelayMs(3))
        assertEquals(300_000L, FeedCoverLoadCoordinator.backoffDelayMs(10))
    }

    @Test
    fun notifyCoverFailed_maxAttempts_marksPermanentUntilFeedRefresh() {
        val url = "https://fail.example/cover.jpg"
        val base = 1_000_000L
        repeat(FeedCoverLoadCoordinator.MAX_NETWORK_FAILURES) { i ->
            FeedCoverLoadCoordinator.notifyCoverFailed(url, nowMs = base + i)
        }
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(FeedCoverLoadCoordinator.isPermanentlyFailed(url, snap))
        assertFalse(FeedCoverLoadCoordinator.onCoverVisible(url, nowMs = base + 999_999L))
        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted()
        val after = FeedCoverLoadCoordinator.snapshot.value
        assertFalse(FeedCoverLoadCoordinator.isFailed(url, after))
    }

    @Test
    fun onCoverVisible_afterBackoff_bumpsUrlRevision() {
        val url = "https://retry.example/cover.jpg"
        FeedCoverLoadCoordinator.notifyCoverFailed(url, nowMs = 0L)
        assertFalse(FeedCoverLoadCoordinator.onCoverVisible(url, nowMs = 10_000L))
        assertTrue(FeedCoverLoadCoordinator.onCoverVisible(url, nowMs = 30_000L))
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertEquals(1L, snap.urlRevisions[url])
    }

    @Test
    fun shouldSkipCoverCrossfade_whenAvailableOrLogo() {
        val url = "https://e.example/cover.jpg"
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(
            FeedCoverLoadCoordinator.shouldSkipCoverCrossfade(url, useLogoAsPrimary = true, snapshot = snap),
        )
        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        val after = FeedCoverLoadCoordinator.snapshot.value
        assertTrue(
            FeedCoverLoadCoordinator.shouldSkipCoverCrossfade(url, useLogoAsPrimary = false, snapshot = after),
        )
    }

    @Test
    fun notifyFeedRefreshCompleted_clearsAvailableForRetriedUrls() {
        val url = "https://f.example/retry.jpg"
        FeedCoverLoadCoordinator.notifyCoverAvailable(url)
        FeedCoverLoadCoordinator.notifyCoverFailed(url)
        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted()
        val snap = FeedCoverLoadCoordinator.snapshot.value
        assertFalse(FeedCoverLoadCoordinator.isCoverAvailable(url, snap))
    }

    @Test
    fun resolveCoverModelAsync_dataUriMapsToHttpUrlAndMarksRepositoryCached() = kotlinx.coroutines.test.runTest {
        val url = "https://c.example/cached.jpg"
        val dataUri = "data:image/jpeg;base64,abc"
        val first = FeedCoverLoadCoordinator.resolveCoverModelAsync(url) { dataUri }
        assertEquals(url, first)
        assertEquals(url, FeedCoverLoadCoordinator.peekL1ResolvedModel(url))
        val ui = FeedCoverLoadCoordinator.coverUrlUiState(url)
        assertTrue(ui.repositoryCached)
        var resolveCalls = 0
        val second = FeedCoverLoadCoordinator.resolveCoverModelAsync(url) {
            resolveCalls += 1
            dataUri
        }
        assertEquals(url, second)
        assertEquals(0, resolveCalls)
    }

    @Test
    fun notifyFeedRefreshCompleted_evictsL1ForRetriedUrls() = kotlinx.coroutines.test.runTest {
        val url = "https://f.example/retry.jpg"
        FeedCoverLoadCoordinator.resolveCoverModelAsync(url) { "data:image/jpeg;base64,x" }
        assertTrue(FeedCoverLoadCoordinator.coverUrlUiState(url).repositoryCached)
        FeedCoverLoadCoordinator.notifyCoverFailed(url)
        FeedCoverLoadCoordinator.notifyFeedRefreshCompleted()
        assertFalse(FeedCoverLoadCoordinator.coverUrlUiState(url).repositoryCached)
        assertNull(FeedCoverLoadCoordinator.peekL1ResolvedModel(url))
    }

    @Test
    fun coverUrlUiState_otherUrlAvailable_doesNotChangeUnrelatedState() {
        val urlA = "https://a.example/cover.jpg"
        val urlB = "https://b.example/cover.jpg"
        val before = FeedCoverLoadCoordinator.coverUrlUiState(urlA)
        FeedCoverLoadCoordinator.notifyCoverAvailable(urlB)
        val after = FeedCoverLoadCoordinator.coverUrlUiState(urlA)
        assertEquals(before, after)
    }

    @Test
    fun resolveInitialCoverModel_ignoresRepositoryDataUriOnUiThread() {
        val url = "https://cdn.example.com/cover.jpg"
        val dataUri = "data:image/jpeg;base64,coverbytes"
        val first = FeedCoverLoadCoordinator.resolveInitialCoverModel(url, dataUri)
        assertEquals(url, first)
        assertNull(FeedCoverLoadCoordinator.peekL1ResolvedModel(url))
        assertFalse(FeedCoverLoadCoordinator.coverUrlUiState(url).repositoryCached)
        val second = FeedCoverLoadCoordinator.resolveInitialCoverModel(url, null)
        assertEquals(url, second)
    }

    @Test
    fun notifyRepositoryCoverWarmed_seedsHttpL1AndMarksCached() {
        val url = "https://cdn.example.com/warmed.jpg"
        FeedCoverLoadCoordinator.notifyRepositoryCoverWarmed(url)
        assertEquals(url, FeedCoverLoadCoordinator.peekL1ResolvedModel(url))
        assertTrue(FeedCoverLoadCoordinator.coverUrlUiState(url).repositoryCached)
        assertEquals(url, FeedCoverLoadCoordinator.resolveInitialCoverModel(url, null))
    }

    @Test
    fun resolveInitialCoverModel_withoutRepository_returnsHttpUrl() {
        val url = "https://cdn.example.com/miss.jpg"
        assertEquals(url, FeedCoverLoadCoordinator.resolveInitialCoverModel(url, null))
        assertNull(FeedCoverLoadCoordinator.peekL1ResolvedModel(url))
        assertFalse(FeedCoverLoadCoordinator.coverUrlUiState(url).repositoryCached)
    }
}
