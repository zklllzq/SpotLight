package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedSectionLabelMenuTest {

    @Test
    fun sectionLabel_supportsSingleSelectMenuTrailing() {
        val src = SourceGuard.read("ui/unified/UnifiedSectionLabel.kt")
        assertTrue(src.hasCode("trailingMenuLabel"))
        assertTrue(src.hasCode("UnifiedMenu("))
        assertTrue(src.hasCode("UnifiedMenuItem("))
        assertTrue(src.hasCode("Icons.Default.FilterList"))
        assertFalse(src.hasCode("Icons.Default.ExpandMore"))
        assertFalse(src.hasCode("rememberLayerBackdrop"))
        assertFalse(src.hasCode("popupAlignment"))
        assertTrue(src.hasCode("trailingMenuLoading"))
        assertTrue(src.hasCode("Icons.Default.Refresh"))
        assertTrue(src.hasCode("rememberPullRefreshSpinDegrees"))
        assertTrue(src.hasCode("AppIconStore as Icons"))
        assertFalse(src.hasCode("import androidx.compose.material.icons"))
    }

    @Test
    fun insightSection_usesSectionLabelMenu() {
        val insight = SourceGuard.read("ui/screens/MyAiProfileInsightItems.kt")
        assertTrue(insight.hasCode("trailingMenuLabel"))
        assertTrue(insight.hasCode("UnifiedSectionLabelItem("))
    }

    @Test
    fun triageSection_keepsTextActionTrailing() {
        val home = SourceGuard.read("ui/screens/HomeScreenHeapsAndFeed.kt")
        assertTrue(home.hasCode("trailingText"))
        assertTrue(home.hasCode("onTrailingClick"))
        assertFalse(home.hasCode("trailingMenuLabel"))
    }

    @Test
    fun menu_doesNotForkByScreen() {
        val insight = KotlinAst.parseMain("ui/screens/MyAiProfileInsightItems.kt")
        assertEquals(0, KotlinAst.callCount(insight, "UnifiedMenu"))
        val label = KotlinAst.parseMain("ui/unified/UnifiedSectionLabel.kt")
        assertTrue(KotlinAst.callCount(label, "UnifiedMenu") >= 1)
    }
}
