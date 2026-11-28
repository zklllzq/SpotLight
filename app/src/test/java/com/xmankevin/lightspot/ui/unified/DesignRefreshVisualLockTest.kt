package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.ui.components.UnifiedPanelExpandAnimationDurationMs
import com.xmankevin.lightspot.ui.components.UnifiedPanelTabletWidthDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignRefreshVisualLockTest {

    @Test
    fun menu_usesSpringEnterAndStagger() {
        assertEquals(420, MenuEnterSpringDurationMs)
        assertEquals(28, MenuItemStaggerMs)
        val menu = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedMenu.kt",
        ).readCode()
        assertTrue(menu.hasCode("spring(dampingRatio = 0.86f, stiffness = MenuEnterSpringDurationMs.toFloat())"))
    }

    @Test
    fun panel_durationIs380_tabletWidth440() {
        assertEquals(380L, UnifiedPanelExpandAnimationDurationMs)
        assertEquals(440, UnifiedPanelTabletWidthDp)
    }

    @Test
    fun checkbox_is24() {
        assertEquals(24, UnifiedCheckboxSizeDp)
    }

    @Test
    fun segmented_is40_withPadding4() {
        assertEquals(40, UnifiedSegmentedControlHeightDp)
        assertEquals(4, UnifiedSegmentedControlPaddingDp)
    }

    @Test
    fun filterCapsule_swapsFullHeight() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedFilterDropdownBar.kt",
        ).readCode()
        assertTrue(source.hasCode("fullHeightLabelSwap = true"))
    }

    @Test
    fun focusedField_usesThemeColor() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTextField.kt",
        ).readCode()
        assertTrue(source.hasCode("focused -> scheme.primary"))
    }
}
