package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePanelHitRegistry
import com.xmankevin.lightspot.ui.unified.chrome.updateInteractiveChromePanelFingerState
class UnifiedInteractiveChromePanelHitRegistryTest {

    @Test
    fun updateZone_replacesOnActivateWithLatestCallback() {
        val registry = UnifiedInteractiveChromePanelHitRegistry()
        var activated = 0
        val rect = Rect(0f, 0f, 100f, 100f)
        registry.updateZone("delete", rect) { activated = 1 }
        registry.updateZone("delete", rect) { activated = 2 }
        registry.hitTest(Offset(50f, 50f))?.invoke()
        assertEquals(2, activated)
    }

    @Test
    fun removeZone_clearsHit() {
        val registry = UnifiedInteractiveChromePanelHitRegistry()
        val rect = Rect(0f, 0f, 100f, 100f)
        registry.updateZone("delete", rect) { }
        registry.removeZone("delete")
        assertNull(registry.hitTest(Offset(50f, 50f)))
    }

    @Test
    fun hitTest_prefersLastOverlappingZone() {
        val registry = UnifiedInteractiveChromePanelHitRegistry()
        var which = ""
        val rect = Rect(0f, 0f, 100f, 100f)
        registry.updateZone("a", rect) { which = "a" }
        registry.updateZone("b", rect) { which = "b" }
        registry.hitTest(Offset(10f, 10f))?.invoke()
        assertEquals("b", which)
        assertTrue(registry.hitTestKey(Offset(10f, 10f)) == "b")
    }

    @Test
    fun panelPointerTracker_activatesBeforeClearPreview() {
        // 非当前 TAB：若先 clearPreview 再 activate，图标色会 预选→未选闪→选中，叠松手光晕像抖两下。
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val tracker = chrome
            .let { KotlinAst.functionTail(it, "unifiedInteractiveChromePanelPointerTracker") }
        val activateAt = tracker.indexOf("activate?.invoke()")
        val clearAt = tracker.indexOf("hitRegistry?.clearPreview()")
        assertTrue("须存在 activate", activateAt >= 0)
        assertTrue("须存在 clearPreview", clearAt >= 0)
        assertTrue(
            "松手须先 activate（选中态到位）再 clearPreview",
            activateAt < clearAt,
        )
        assertTrue(
            SourceGuard.readRaw("ui/unified/chrome/UnifiedInteractiveChromeGestures.kt")
                .let { KotlinAst.functionTail(it, "unifiedInteractiveChromePanelPointerTracker") }
                .contains("须先 activate"),
        )
    }
}
