package com.xmankevin.lightspot.util.video

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.coroutines.Dispatchers

class ActiveVideoPlayerCoordinatorTest {

    @Before fun setUp() {
        ActiveVideoPlayerCoordinator.clearAllPositions()
        ActiveVideoPlayerCoordinator.forceReleaseCurrent()
    }

    @After fun tearDown() {
        ActiveVideoPlayerCoordinator.clearAllPositions()
        ActiveVideoPlayerCoordinator.forceReleaseCurrent()
    }

    @Test fun firstAcquire_noPriorOwner_doesNotCallback() {
        var calls = 0
        ActiveVideoPlayerCoordinator.acquire("block-A") { calls++ }
        assertEquals(0, calls)
        assertTrue(ActiveVideoPlayerCoordinator.isOwnerOf("block-A"))
    }

    @Test fun secondAcquire_differentBlock_releasesPrior() {
        var releasedA = false
        ActiveVideoPlayerCoordinator.acquire("block-A") { releasedA = true }

        var releasedB = false
        ActiveVideoPlayerCoordinator.acquire("block-B") { releasedB = true }

        assertTrue("A 的 release 回调应被触发", releasedA)
        assertFalse(releasedB)
        assertTrue(ActiveVideoPlayerCoordinator.isOwnerOf("block-B"))
        assertFalse(ActiveVideoPlayerCoordinator.isOwnerOf("block-A"))
    }

    @Test fun reAcquireSameBlock_updatesCallback_doesNotRelease() {
        var firstCallbackTriggered = false
        ActiveVideoPlayerCoordinator.acquire("block-A") { firstCallbackTriggered = true }

        ActiveVideoPlayerCoordinator.acquire("block-A") { /* new callback */ }
        assertFalse("同 block 重入不应触发自身 release 回调", firstCallbackTriggered)
        assertTrue(ActiveVideoPlayerCoordinator.isOwnerOf("block-A"))
    }

    @Test fun release_savesPositionAndClearsOwner() {
        ActiveVideoPlayerCoordinator.acquire("block-A") { /* no-op */ }
        ActiveVideoPlayerCoordinator.release("block-A", positionMs = 12345L)
        assertEquals(12345L, ActiveVideoPlayerCoordinator.savedPositionMs("block-A"))
        assertFalse(ActiveVideoPlayerCoordinator.isOwnerOf("block-A"))
    }

    @Test fun release_whenNotOwner_stillPersistsPosition() {
        ActiveVideoPlayerCoordinator.acquire("block-A") { /* no-op */ }
        ActiveVideoPlayerCoordinator.acquire("block-B") { /* no-op */ }
        // A 已不是 owner，但其位置应当可以被保存（供续播）
        ActiveVideoPlayerCoordinator.release("block-A", positionMs = 999L)
        assertEquals(999L, ActiveVideoPlayerCoordinator.savedPositionMs("block-A"))
        assertTrue(ActiveVideoPlayerCoordinator.isOwnerOf("block-B"))
    }

    @Test fun release_negativePosition_clampedToZero() {
        ActiveVideoPlayerCoordinator.acquire("block-A") { /* no-op */ }
        ActiveVideoPlayerCoordinator.release("block-A", positionMs = -50L)
        assertEquals(0L, ActiveVideoPlayerCoordinator.savedPositionMs("block-A"))
    }

    @Test fun forceReleaseCurrent_triggersOwnerCallbackAndClears() {
        var released = false
        ActiveVideoPlayerCoordinator.acquire("block-A") { released = true }
        ActiveVideoPlayerCoordinator.forceReleaseCurrent()
        assertTrue(released)
        assertFalse(ActiveVideoPlayerCoordinator.isOwnerOf("block-A"))
    }

    @Test fun savedPositionMs_unknownBlock_returnsZero() {
        assertEquals(0L, ActiveVideoPlayerCoordinator.savedPositionMs("never-seen"))
    }

    @Test fun clearAllPositions_wipesAll() {
        ActiveVideoPlayerCoordinator.acquire("block-A") { /* no-op */ }
        ActiveVideoPlayerCoordinator.release("block-A", 111L)
        ActiveVideoPlayerCoordinator.acquire("block-B") { /* no-op */ }
        ActiveVideoPlayerCoordinator.release("block-B", 222L)
        ActiveVideoPlayerCoordinator.clearAllPositions()
        assertEquals(0L, ActiveVideoPlayerCoordinator.savedPositionMs("block-A"))
        assertEquals(0L, ActiveVideoPlayerCoordinator.savedPositionMs("block-B"))
    }

    @Test fun threeWayHandoff_onlyLastIsOwner() {
        val releases = mutableListOf<String>()
        ActiveVideoPlayerCoordinator.acquire("A") { releases += "A" }
        ActiveVideoPlayerCoordinator.acquire("B") { releases += "B" }
        ActiveVideoPlayerCoordinator.acquire("C") { releases += "C" }

        assertEquals(listOf("A", "B"), releases)
        assertTrue(ActiveVideoPlayerCoordinator.isOwnerOf("C"))
    }

    @Test fun resolveScopeDispatcher_whenMainUnavailable_fallsBackToDefault() {
        val dispatcher = ActiveVideoPlayerCoordinator.resolveScopeDispatcher {
            throw IllegalStateException("no main dispatcher in pure jvm")
        }
        assertTrue(dispatcher === Dispatchers.Default)
    }
}
