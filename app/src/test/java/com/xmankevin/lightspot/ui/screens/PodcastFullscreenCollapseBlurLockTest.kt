package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFullscreenCollapseBlurLockTest {
    @Test
    fun collapseStaysVisibleForMostOfTheSlide_andNonHighlightBlurs() {
        val slide = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastFullScreenSlideLayer.kt",
        ).readCode()
        val page = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastFullScreen.kt",
        ).readCode()
        // 进出场与迷你播放器长出同一条 PODCAST_GROW_MS；淡出晚 40ms 开始、与位移同时结束，大半段仍看得见。
        assertTrue(slide.hasCode("slideInVertically") && slide.hasCode("tween(FluxFrameMotionPolicy.PODCAST_GROW_MS)"))
        assertTrue(slide.hasCode("slideOutVertically") && slide.hasCode("animationSpec = tween(FluxFrameMotionPolicy.PODCAST_GROW_MS)"))
        assertTrue(slide.hasCode("fadeOut(tween(durationMillis = FluxFrameMotionPolicy.PODCAST_GROW_MS - 40, delayMillis = 40))"))
        assertTrue(page.hasCode("if (isCurrent) 0.dp else 0.6.dp"))
        assertTrue(page.hasCode("Modifier.blur(blurRadius)"))
        assertTrue(page.hasCode("SubtitleHighlightColorDurationMs"))
        assertFalse(slide.hasCode("hazeEffect") || page.hasCode("hazeEffect"))
        assertFalse(page.hasCode("dev.chrisbanes.haze"))
    }
}
