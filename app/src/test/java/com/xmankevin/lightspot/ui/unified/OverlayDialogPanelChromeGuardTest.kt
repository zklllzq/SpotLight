package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore
/**
 * 弹窗 / 面板内层：输入框与可选中标签须走统一默认，禁止弹窗单独改色 / chrome。
 */
class OverlayDialogPanelChromeGuardTest {

    @Test
    fun columnTabIcons_filledOutlinedPair() {
        assertNotEquals(AppIconStore.HearFilled, AppIconStore.HearOutline)
        assertNotEquals(AppIconStore.StudyFilled, AppIconStore.StudyOutline)
        val icons = read("ui/unified/icon/AppIconStore.kt")
        assertTrue(icons.hasCode("val HearFilled = TabHearFilledIcon"))
        assertTrue(icons.hasCode("val HearOutline = TabHearOutlineIcon"))
        val tabs = read("ui/business/BottomToolbarTabRow.kt")
        assertTrue(tabs.hasCode("selectedIcon = Icons.HearFilled"))
        assertTrue(tabs.hasCode("unselectedIcon = Icons.HearOutline"))
        assertTrue(tabs.hasCode("selectedIcon = Icons.StudyFilled"))
        assertTrue(tabs.hasCode("unselectedIcon = Icons.StudyOutline"))
        assertFalse(tabs.hasCode("PodcastIcons"))
    }

    @Test
    fun overlayFormField_ignoresSolidContainerAndForcedBorderOff() {
        val page = resolveOverlayFormFieldChrome(
            overlayChromeHost = false,
            containerColor = Color.Red,
            borderColor = Color.Blue,
            topBarBorder = false,
            topBarAligned = false,
        )
        assertEquals(Color.Red, page.containerColor)
        assertEquals(Color.Blue, page.borderColor)
        assertFalse(page.topBarBorder)
        assertFalse(page.topBarAligned)

        val overlay = resolveOverlayFormFieldChrome(
            overlayChromeHost = true,
            containerColor = Color.Red,
            borderColor = Color.Blue,
            topBarBorder = false,
            topBarAligned = false,
        )
        assertNull(overlay.containerColor)
        assertNull(overlay.borderColor)
        assertTrue(overlay.topBarBorder)
        assertTrue(overlay.topBarAligned)
    }

    @Test
    fun overlayTags_skipFrostedChrome_sourceLock() {
        val tag = read("ui/unified/UnifiedTag.kt")
        val fn = tag.let { KotlinAst.functionTail(it, "unifiedTagUsesFrostedChrome") }
        assertTrue(fn.hasCode("LocalOverlayChromeHost.current"))
        assertFalse(fn.hasCode("filterLargeTag"))
        assertTrue(tag.hasCode("fun unifiedTopBarFilterLargeTagColors(selected: Boolean)"))
        assertTrue(tag.hasCode("selected: Boolean? = null"))
        assertTrue(tag.hasCode("isTopBarFilterLargeTag"))
        assertTrue(tag.hasCode("filterLargeSolidChrome"))
        assertTrue(tag.hasCode("TopBarHomeSearchRowHeight"))
        assertTrue(tag.hasCode("frostedChromeBarColor()"))
        assertTrue(tag.hasCode("overlayFilterLarge"))
        val glass = read("ui/unified/glass/UnifiedGlassSurface.kt")
        assertFalse(glass.hasCode("keepFilterTint"))
    }

    @Test
    fun overlayFormField_resolvesChromeInCompactField_sourceLock() {
        val field = read("ui/unified/UnifiedTextField.kt")
        assertTrue(field.hasCode("fun resolveOverlayFormFieldChrome("))
        assertTrue(field.hasCode("LocalOverlayChromeHost.current"))
        assertTrue(field.hasCode("overlayChrome.topBarAligned"))
        assertTrue(field.hasCode("overlayChrome.topBarBorder"))
    }

    @Test
    fun topBarFilterTagRow_usesSelectedNotLocalColors() {
        val row = read("ui/unified/UnifiedTopBarFilterTagRow.kt")
        assertTrue(row.hasCode("selected = item.selected"))
        assertFalse(row.hasCode("containerColor"))
        assertFalse(row.hasCode("contentColor"))
    }

    @Test
    fun notInterestedDialog_usesDefaultUnifiedTagAndFormField() {
        val dialog = read("ui/business/NotInterestedConfirmDialog.kt")
        assertTrue(dialog.hasCode("UnifiedTag("))
        assertTrue(dialog.hasCode("size = UnifiedTagSize.Large"))
        assertTrue(dialog.hasCode("selected = selected"))
        assertFalse(dialog.hasCode("UnifiedSelectableLargeTag("))
        assertFalse(dialog.hasCode("containerColor"))
        assertFalse(dialog.hasCode("contentColor"))
        assertFalse(dialog.hasCode("elevated"))
        assertFalse(dialog.hasCode("topBarBorder"))
        assertFalse(dialog.hasCode("label ="))
        assertTrue(dialog.hasCode("UnifiedFormField("))
        assertTrue(dialog.hasCode("modifier = Modifier.fillMaxWidth()"))
    }

    @Test
    fun articleMoreMenu_generatePodcastUsesOutlinedIcon() {
        val article = read("ui/screens/ArticleScreen.kt")
        val block = article.substringAfter("DisplayText(\"生成播客\"").let {
            article.substring(0, article.indexOf("DisplayText(\"生成播客\""))
                .substringAfterLast("UnifiedMenuItem(")
        }
        assertTrue(block.hasCode("Icons.HearOutline"))
        assertFalse(block.hasCode("Icons.HearFilled"))
    }

    private fun read(relative: String): String = SourceGuard.readFamily(relative)
}
