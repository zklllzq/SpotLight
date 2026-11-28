package com.xmankevin.lightspot.ui.theme

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiWidthDensityScaleTest {

    private fun locate(vararg parts: String): File {
        val rel = parts.dropWhile { it != "lightspot" }.drop(1).joinToString("/")
        return SourceGuard.locate(rel.ifEmpty { parts.last() })
    }


    @Test
    fun designSw_isIdentity() {
        assertEquals(1f, uiWidthDensityScale(360), 1e-5f)
    }

    @Test
    fun largerSw_scalesDown() {
        assertEquals(360f / 411f, uiWidthDensityScale(411), 1e-5f)
    }

    @Test
    fun belowDesign_clampsToMaxOne() {
        assertEquals(1f, uiWidthDensityScale(320), 1e-5f)
    }

    @Test
    fun atLargeThreshold_stillUsesCurrentSwThenMin() {
        // sw==600 未过门槛：360/600=0.6 → Min
        assertEquals(UiWidthDensityScaleMin, uiWidthDensityScale(600), 1e-5f)
    }

    @Test
    fun aboveLargeThreshold_freezesAtMidpointBetweenAAndB() {
        val expected =
            (UiWidthDensityDesignSwDp / UiWidthDensityPhoneReferenceSwDp + UiWidthDensityScaleMax) / 2f
        assertEquals(expected, UiWidthDensityLargeSwFrozenScale, 1e-5f)
        assertEquals(expected, uiWidthDensityScale(601), 1e-5f)
        assertEquals(expected, uiWidthDensityScale(700), 1e-5f)
        assertEquals(expected, uiWidthDensityScale(800), 1e-5f)
        assertEquals(expected, uiWidthDensityScale(1000), 1e-5f)
    }

    @Test
    fun midSw_inverseProportion() {
        assertEquals(360f / 400f, uiWidthDensityScale(400), 1e-5f)
    }

    @Test
    fun invalidSw_fallsBackToOne() {
        assertEquals(1f, uiWidthDensityScale(0), 0f)
        assertEquals(1f, uiWidthDensityScale(-1), 0f)
    }

    @Test
    fun densityMatchesScale_detectsAlreadyScaled() {
        val platform = androidx.compose.ui.unit.Density(density = 2.5f, fontScale = 1f)
        assertTrue(densityMatchesScale(platform, platform, 1f))
        assertFalse(densityMatchesScale(platform, platform, 0.876f))
        assertTrue(
            densityMatchesScale(
                scaledUiWidthDensity(platform, 0.876f),
                platform,
                0.876f,
            ),
        )
    }

    @Test
    fun overlayHosts_reapplyUiWidthDensityInDialogWindow() {
        val panel = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "components", "UnifiedPanel.kt",
        ).readCode()
        val dialogOverlay = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedDialogOverlay.kt",
        ).readCode()
        val dialogWindow = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "unified", "UnifiedDialog.kt",
        ).readCode()
        val article = locate(
            "app", "src", "main", "java", "com", "xmankevin", "lightspot",
            "ui", "screens", "ArticleScreen.kt",
        ).readCode()
        assertTrue(panel.hasCode("ProvideUiWidthDensity"))
        assertTrue(dialogOverlay.hasCode("ProvideUiWidthDensity"))
        val panelSheet = panel.substringAfter("ModalBottomSheet(").substringAfter(") {")
        assertTrue(
            "面板 Dialog 内菜单须在 ProvideUiWidthDensity 子树内",
            panelSheet.indexOf("ProvideUiWidthDensity") < panelSheet.indexOf("UnifiedMenuOverlayLayer"),
        )
        assertTrue(
            "UnifiedDialog 窗口回落路径须重注入 sw density",
            dialogWindow.substringAfter("fun UnifiedDialogWindowHost").hasCode("ProvideUiWidthDensity"),
        )
        assertTrue(
            "文章页全屏视频 Dialog 须重注入 sw density",
            article.hasCode("fullScreenVideoUrl") && article.hasCode("ProvideUiWidthDensity"),
        )
    }
}
