package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class HomeSnapshotDrawModeTest {

    @Test
    fun normalScroll_isDirectDraw() {
        assertEquals(
            HomeSnapshotDrawMode.DirectDraw,
            resolveHomeSnapshotDrawMode(
                wantBlit = false,
                layerMatches = true,
                wasWantBlit = false,
            ),
        )
        assertEquals(
            HomeSnapshotDrawMode.DirectDraw,
            resolveHomeSnapshotDrawMode(
                wantBlit = false,
                layerMatches = false,
                wasWantBlit = true,
            ),
        )
    }

    @Test
    fun enterFreeze_seedsEvenIfLayerAlreadySized() {
        assertEquals(
            HomeSnapshotDrawMode.RecordThenBlit,
            resolveHomeSnapshotDrawMode(
                wantBlit = true,
                layerMatches = true,
                wasWantBlit = false,
            ),
        )
    }

    @Test
    fun freezeWindow_blitsWithoutRerecord() {
        assertEquals(
            HomeSnapshotDrawMode.BlitOnly,
            resolveHomeSnapshotDrawMode(
                wantBlit = true,
                layerMatches = true,
                wasWantBlit = true,
            ),
        )
    }

    @Test
    fun sizeMismatchDuringFreeze_reseeds() {
        assertEquals(
            HomeSnapshotDrawMode.RecordThenBlit,
            resolveHomeSnapshotDrawMode(
                wantBlit = true,
                layerMatches = false,
                wasWantBlit = true,
            ),
        )
    }

    @Test
    fun articleCloseStart_reseedsOnceInsideFreeze() {
        assertEquals(
            HomeSnapshotDrawMode.RecordThenBlit,
            resolveHomeSnapshotDrawMode(
                wantBlit = true,
                layerMatches = true,
                wasWantBlit = true,
                reseed = true,
            ),
        )
        assertEquals(
            HomeSnapshotDrawMode.DirectDraw,
            resolveHomeSnapshotDrawMode(
                wantBlit = false,
                layerMatches = true,
                wasWantBlit = true,
                reseed = true,
            ),
        )
    }

    @Test
    fun mainActivity_reseedsHomeSnapshotWhenArticleStartsClosing() {
        val source = readMain("MainActivity.kt")
        assertTrueContains(source, "rememberHomeSnapshotReseedGate(portraitArticleExitOnTab, articleDetailCoversHome)")
        assertTrueContains(source, "reseed = homeSnapshotReseed.pending()")
    }

    @Test
    fun reseedGate_firesOncePerRequest() {
        val gate = HomeSnapshotReseedGate()
        org.junit.Assert.assertFalse(gate.pending())
        gate.request()
        org.junit.Assert.assertTrue(gate.pending())
        gate.consume()
        org.junit.Assert.assertFalse(gate.pending())
    }

    @Test
    fun mainActivity_usesDirectDrawForIdleScroll() {
        val source = readMain("MainActivity.kt")
        assertTrueContains(source, "Home.direct.draw")
        assertTrueContains(source, "resolveHomeSnapshotDrawMode(")
        assertTrueContains(source, "HomeSnapshotDrawMode.DirectDraw")
        assertFalseContains(
            source,
            "Home.snapshot.record",
        )
    }

    @Test
    fun mainActivity_overlayFreezeUsesSessionNotFirstBlurStep() {
        val source = readMain("MainActivity.kt")
        assertTrueContains(source, "overlaySessionActiveState.value")
        assertFalseContains(source, "overlayBackdropIntensityForGate")
        assertFalseContains(source, "overlayBackdropIntensity > 0f")
    }

    private fun assertTrueContains(source: String, needle: String) {
        org.junit.Assert.assertTrue("须含 $needle", source.contains(needle))
    }

    private fun assertFalseContains(source: String, needle: String) {
        org.junit.Assert.assertFalse("不得含 $needle", source.contains(needle))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
