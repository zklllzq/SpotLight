package com.xmankevin.lightspot.util.video

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppEmbeddedVideoBackgroundPauseTest {

    @Before
    fun setUp() {
        AppEmbeddedVideoBackgroundPause.resetForTest()
    }

    @After
    fun tearDown() {
        AppEmbeddedVideoBackgroundPause.resetForTest()
    }

    @Test
    fun onUserLeaveHostActivity_releasesActiveOwner() {
        var released = false
        ActiveVideoPlayerCoordinator.acquire("block-inline") { released = true }

        AppEmbeddedVideoBackgroundPause.onUserLeaveHostActivity()

        assertTrue(released)
        assertFalse(ActiveVideoPlayerCoordinator.isOwnerOf("block-inline"))
    }

    @Test
    fun duplicatePauseRequests_onlyReleaseOnce() {
        var releaseCount = 0
        ActiveVideoPlayerCoordinator.acquire("block-inline") { releaseCount++ }

        AppEmbeddedVideoBackgroundPause.onUserLeaveHostActivity()
        AppEmbeddedVideoBackgroundPause.onUserLeaveHostActivity()

        assertEquals(1, releaseCount)
    }
}
