package com.xmankevin.lightspot.ui.business.feed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedCoverRevealTargetTest {

    @Test
    fun skipCrossfade_alwaysRevealsImmediately() {
        assertTrue(feedCoverRevealTargetOnScrollSignal(skipCrossfade = true, deferResolve = true, l1Resolved = false, current = false))
        assertTrue(feedCoverRevealTargetOnScrollSignal(skipCrossfade = true, deferResolve = false, l1Resolved = false, current = false))
    }

    @Test
    fun scrollStopped_revealFollowsL1() {
        assertTrue(feedCoverRevealTargetOnScrollSignal(skipCrossfade = false, deferResolve = false, l1Resolved = true, current = false))
        assertFalse(feedCoverRevealTargetOnScrollSignal(skipCrossfade = false, deferResolve = false, l1Resolved = false, current = true))
    }

    @Test
    fun stillDeferredWithoutSkip_keepsCurrent() {
        assertTrue(feedCoverRevealTargetOnScrollSignal(skipCrossfade = false, deferResolve = true, l1Resolved = false, current = true))
        assertFalse(feedCoverRevealTargetOnScrollSignal(skipCrossfade = false, deferResolve = true, l1Resolved = true, current = false))
    }
}
