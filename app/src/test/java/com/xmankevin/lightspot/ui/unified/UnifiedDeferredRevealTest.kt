package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedDeferredRevealTest {

    @Test
    fun notReadyBeforeSkipWindow_staysHidden() {
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Hidden,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 199, ready = false, loadingShownAtMs = null),
        )
    }

    @Test
    fun readyBeforeSkipWindow_revealsWithoutLoading() {
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Revealed,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 199, ready = true, loadingShownAtMs = null),
        )
    }

    @Test
    fun atSkipWindow_showsLoadingEvenWhenReady() {
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Loading,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 200, ready = true, loadingShownAtMs = null),
        )
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Loading,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 200, ready = false, loadingShownAtMs = null),
        )
    }

    @Test
    fun loadingStaysUntilMinimumPresentation() {
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Loading,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 699, ready = true, loadingShownAtMs = 200),
        )
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Revealed,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 700, ready = true, loadingShownAtMs = 200),
        )
    }

    @Test
    fun minimumPresentationDoesNotRevealBeforeResult() {
        assertEquals(
            UnifiedDeferredRevealPolicy.Phase.Loading,
            UnifiedDeferredRevealPolicy.phase(elapsedMs = 900, ready = false, loadingShownAtMs = 200),
        )
    }
}
