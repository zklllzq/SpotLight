package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 父子级双窗格仅折叠屏大屏与平板。直板机横屏宽边在 Android 17 可达 Medium/Expanded，
 * 不得因此切到横屏父子级。
 */
class LightSpotAdaptiveInfoTest {

    @Test
    fun candybarPhoneLandscape_expandedWidth_doesNotUseDoublePane() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Expanded,
                isLandscape = true,
                shortestWindowDp = 412,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun candybarPhoneLandscape_mediumWidth_doesNotUseDoublePane() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Medium,
                isLandscape = true,
                shortestWindowDp = 360,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun candybarPhonePortrait_neverUsesDoublePane() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Compact,
                isLandscape = false,
                shortestWindowDp = 412,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun tabletLandscape_mediumWidth_usesDoublePane() {
        assertTrue(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Medium,
                isLandscape = true,
                shortestWindowDp = 800,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun tabletPortrait_expandedWidth_doesNotUseDoublePane() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Expanded,
                isLandscape = false,
                shortestWindowDp = 800,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun tabletPortrait_mediumWidth_doesNotUseDoublePane() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Medium,
                isLandscape = false,
                shortestWindowDp = 800,
                isHingeSeparating = false,
            ),
        )
    }

    @Test
    fun candybarPhoneLandscape_forceFlag_usesDoublePane() {
        assertTrue(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Compact,
                isLandscape = true,
                shortestWindowDp = 412,
                isHingeSeparating = false,
                forceCandybarLandscapeUi = true,
            ),
        )
    }

    @Test
    fun candybarPhonePortrait_forceFlag_doesNotUseDoublePaneUntilLandscape() {
        assertFalse(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Compact,
                isLandscape = false,
                shortestWindowDp = 412,
                isHingeSeparating = false,
                forceCandybarLandscapeUi = true,
            ),
        )
    }

    @Test
    fun candybarPhoneLandscape_forceFlag_usesTabletPaneWidthCategory() {
        val phoneLandscape = LightSpotAdaptiveInfo(
            windowSizeClass = windowSizeClass(900, 412),
            isLandscape = true,
            foldingFeature = null,
            shortestWindowDp = 412,
            forceCandybarLandscapeUi = true,
        )
        assertEquals(
            AdaptivePaneLayoutCategory.TABLET_LANDSCAPE,
            resolveAdaptivePaneLayoutCategory(phoneLandscape),
        )
    }

    @Test
    fun hingeSeparating_forcesDoublePaneEvenIfPhoneSizedShortEdge() {
        assertTrue(
            computeCanUseDoublePane(
                widthSizeClass = WindowWidthSizeClass.Compact,
                isLandscape = false,
                shortestWindowDp = 360,
                isHingeSeparating = true,
            ),
        )
    }

    @Test
    fun candybarPhoneLandscape_doesNotUseTabletPaneWidthCategory() {
        val phoneLandscape = LightSpotAdaptiveInfo(
            windowSizeClass = windowSizeClass(900, 412),
            isLandscape = true,
            foldingFeature = null,
            shortestWindowDp = 412,
        )
        assertEquals(
            AdaptivePaneLayoutCategory.DEFAULT,
            resolveAdaptivePaneLayoutCategory(phoneLandscape),
        )
    }

    @Test
    fun tabletLandscape_usesTabletPaneWidthCategory() {
        val tabletLandscape = LightSpotAdaptiveInfo(
            windowSizeClass = windowSizeClass(1280, 800),
            isLandscape = true,
            foldingFeature = null,
            shortestWindowDp = 800,
        )
        assertEquals(
            AdaptivePaneLayoutCategory.TABLET_LANDSCAPE,
            resolveAdaptivePaneLayoutCategory(tabletLandscape),
        )
    }

    @Test
    fun rememberAdaptiveInfo_passesShortestWindowDpIntoDoublePaneGate() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/LightSpotAdaptiveInfo.kt")
        assertTrue(
            "须用窗口短边 min(宽,高)，避免直板机横屏长边冒充大屏",
            source.hasCode("LocalWindowInfo.current.containerSize") &&
                source.hasCode("minOf(containerSize.width.toDp().value, containerSize.height.toDp().value)"),
        )
        assertTrue(
            "canUseDoublePane 须走 computeCanUseDoublePane，并传入 shortestWindowDp",
            source.hasCode("shortestWindowDp = shortestWindowDp"),
        )
        assertFalse(
            "禁止仅凭 Medium && isLandscape 启用双窗格（直板机横屏会误入）",
            source.substringAfter("val canUseDoublePane")
                .substringBefore("val recommendedColumns")
                .hasCode("WindowWidthSizeClass.Medium && isLandscape"),
        )
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun windowSizeClass(widthDp: Int, heightDp: Int) =
        WindowSizeClass.calculateFromSize(DpSize(widthDp.dp, heightDp.dp))

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }
}
