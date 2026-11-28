package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.jetbrains.kotlin.psi.KtClass
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeKeyBackToTop
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromePortal
import com.xmankevin.lightspot.ui.unified.chrome.ProvideLayerBackdropFloatingChrome
import com.xmankevin.lightspot.ui.unified.chrome.floatingChromeAnchorInHost
/**
 * 横屏回顶：Portal 按调用处父布局锚定到 Host，禁止按 TAB/页面枚举左/右栏。
 */
class BackToTopLandscapePanePositionRegressionTest {

    @Test
    fun stateList_skipsWriteWhenDataClassEquals() {
        data class Entry(val token: Any, val body: Any)
        val token = Any()
        val body = Any()
        val list = mutableStateListOf(Entry(token, body))
        var writes = 0
        Snapshot.observe(writeObserver = { writes++ }) {
            list[0] = Entry(token, body)
        }
        assertEquals(0, writes)
        class Fresh(val token: Any, val body: Any)
        val fresh = mutableStateListOf(Fresh(token, body))
        var freshWrites = 0
        Snapshot.observe(writeObserver = { freshWrites++ }) {
            fresh[0] = Fresh(token, body)
        }
        assertTrue(freshWrites > 0)
    }

    @Test
    fun floatingChromeAnchorInHost_mapsParentRectRelativeToHost() {
        val host = Rect(0f, 0f, 1000f, 800f)
        val leftPane = Rect(80f, 0f, 480f, 800f)
        val rightPane = Rect(480f, 0f, 1000f, 800f)
        val left = floatingChromeAnchorInHost(leftPane, host)
        assertNotNull(left)
        assertEquals(80f, left!!.left, 0.01f)
        assertEquals(400f, left.width, 0.01f)
        val right = floatingChromeAnchorInHost(rightPane, host)
        assertNotNull(right)
        assertEquals(480f, right!!.left, 0.01f)
        assertEquals(520f, right.width, 0.01f)
        assertNull(floatingChromeAnchorInHost(null, host))
        assertNull(floatingChromeAnchorInHost(leftPane, null))
    }

    @Test
    fun sourceLock_portalAnchorsByLayout_notPageEnum() {
        val chrome = locate("LayerBackdropFloatingChrome.kt").readCode()
        assertTrue(
            "Portal 须读父布局 boundsInRoot 做锚定",
            chrome.hasCode("parentLayoutCoordinates") &&
                chrome.hasCode("boundsInRoot") &&
                chrome.hasCode("floatingChromeAnchorInHost"),
        )
        assertFalse(
            "禁止再枚举 LandscapeParent/Child pane",
            chrome.hasCode("LandscapeParent") || chrome.hasCode("enum class LayerBackdropFloatingChromePane"),
        )
        val button = SourceGuard.readFamily("ui/unified/UnifiedButton.kt")
        val container = button.let { KotlinAst.functionTail(it, "BackToTopContainer") }
        assertTrue(container.hasCode("LayerBackdropFloatingChromePortal"))
        assertFalse(
            "BackToTopContainer 禁止再按 splitPx/pane 写死左右栏",
            container.hasCode("LocalLeftPaneSplitPx") ||
                container.hasCode("LandscapeParent") ||
                container.hasCode("LandscapeChild"),
        )
        val layers = locateUi("LightSpotHomeTabPagerLayers.kt").readCode()
        assertFalse(
            "Layers 禁止再 provides LandscapeParent/Child",
            layers.hasCode("LayerBackdropFloatingChromePane"),
        )
        assertFalse(
            "禁止再用 !hasArticlePane 关掉父级回顶",
            layers.hasCode("!hasArticlePane"),
        )
        assertTrue(
            "仍须 ProvideLayerBackdropFloatingChrome 做 TAB active 门控",
            layers.hasCode("ProvideLayerBackdropFloatingChrome("),
        )
        val stackEntry = KotlinAst.collect<KtClass>(KotlinAst.parse(locate("LayerBackdropFloatingChrome.kt")))
            .single { it.name == "StackEntry" }
        assertFalse(
            "StackEntry 禁止 data class，否则同一登记被状态列表当成没变，set 的每次写入落空",
            stackEntry.isData(),
        )
    }

    @Test
    fun backToTopPortal_rendersAllStackEntries_notSingleOwner() {
        val chrome = locate("LayerBackdropFloatingChrome.kt").readCode()
        assertTrue(
            "回顶须多实例并存（横屏左列表 + 右文章）",
            chrome.hasCode("LayerBackdropFloatingChromeKeyBackToTop"),
        )
        assertFalse(
            "回顶禁止 single-owner lastOrNull（会与子级抢栈导致父级消失）",
            Regex(
                "LayerBackdropFloatingChromeKeyBackToTop[^\\n]*lastOrNull",
                RegexOption.DOT_MATCHES_ALL,
            ).containsMatchIn(chrome),
        )
    }

    private fun locate(name: String): File =
        SourceGuard.locate(
            if (name.contains("/")) name else if (name == "MainActivity.kt") name else "ui/unified/$name",
        )

    private fun locateUi(name: String): File = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/$name"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/$name"),
    ).first { it.isFile }
}
