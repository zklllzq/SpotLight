package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentChildDividerGlowTest {
    @Test
    fun centerPastDivider_hidesGlow() {
        assertTrue(glowCenterCrossedParentChildDivider(centerX = 120f, dividerWindowX = 400f))
    }

    @Test
    fun centerStillInChild_keepsGlow() {
        assertFalse(glowCenterCrossedParentChildDivider(centerX = 520f, dividerWindowX = 400f))
    }

    @Test
    fun noDivider_keepsGlow() {
        assertFalse(glowCenterCrossedParentChildDivider(centerX = 10f, dividerWindowX = null))
    }
}
