package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs
import com.xmankevin.lightspot.ui.unified.chrome.glowReleaseProgressAfterElapsed
class GlowReleaseClockTest {

    @Test
    fun smoothFrame_advancesByElapsed() {
        val next = glowReleaseProgressAfterElapsed(
            fromProgress = 0f,
            durationMs = UnifiedInteractiveChromeGlowReleaseMs,
            elapsedMs = 16f,
        )
        assertEquals(16f / 640f, next, 0.0001f)
    }

    @Test
    fun hitchFrame_doesNotEatTheWholeRelease() {
        val next = glowReleaseProgressAfterElapsed(
            fromProgress = 0f,
            durationMs = UnifiedInteractiveChromeGlowReleaseMs,
            elapsedMs = 400f,
        )
        assertEquals(16f / 640f, next, 0.0001f)
        assertTrue(next < 0.05f)
    }

    @Test
    fun physics_usesCappedClockNotWallTween() {
        val physics = SourceGuard.read("ui/unified/chrome/UnifiedInteractiveChromePhysics.kt")
        assertTrue(physics.hasCode("glowReleaseProgressAfterElapsed"))
        assertTrue(physics.hasCode("withFrameNanos"))
        assertFalse(
            physics.hasCode("easing = LinearEasing") &&
                physics.hasCode("durationMillis = durationMs"),
        )
    }
}
