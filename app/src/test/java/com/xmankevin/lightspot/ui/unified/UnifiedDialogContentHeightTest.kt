package com.xmankevin.lightspot.ui.unified

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedDialogContentHeightTest {

    @Test
    fun openingFrameUsesMeasuredHeight() {
        val motion = DialogContentHeightPolicy(
            animatedPx = 0,
            useMeasured = true,
            target = mutableIntStateOf(0),
            settled = mutableStateOf(false),
        )
        assertEquals(420, motion.viewport(desiredPx = 420, maxPx = 800))
    }

    @Test
    fun afterSettleViewportFollowsAnimationAndStaysWithinMax() {
        val motion = DialogContentHeightPolicy(
            animatedPx = 900,
            useMeasured = false,
            target = mutableIntStateOf(420),
            settled = mutableStateOf(true),
        )
        assertEquals(800, motion.viewport(desiredPx = 900, maxPx = 800))
    }
}
