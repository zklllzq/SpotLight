package com.xmankevin.lightspot.util.video

import org.junit.Assert.assertTrue
import org.junit.Test

class BilibiliPlayerTapFixTest {

    @Test
    fun installScript_targetsPausedResumeOnly() {
        val script = BilibiliPlayerTapFix.installScript
        assertTrue(script.contains("video.paused"))
        assertTrue(script.contains("video.play"))
        assertTrue(script.contains("bpx-player-ctrl-btn"))
        assertTrue(script.contains("__lightspotBiliTapFix"))
    }
}
