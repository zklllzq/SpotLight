package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeClipEscapeState
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeState
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeOverlays
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeTouchOverlay
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeTapGestures
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagOwnsClipEscapeVisual
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTagShouldPublishClipEscape
/**
 * Task 5.3-5.4 — Tag/Button 内联积木与 Host 编排语义等价性锁。
 *
 * mem-086 警告：Tag 按压裁切/无回弹/横滑被改坏上百轮回归。
 * 本 change 已扩展 Host 支持 clipEscape/hitSize/visualSize（5.1-5.2），
 * 但 Tag/Button 物理改调 Host 推后续 change（避免本 change 触按压回归）。
 *
 * 本测锁：Tag/Button 内联使用与 Host 相同的底层积木
 * （unifiedInteractiveChromeOuterTransform / UnifiedInteractiveChromeOverlays / unifiedInteractiveChromeTapGestures），
 * 语义等价；物理改调后须保持积木不变。
 */
class TagButtonHostEquivalenceContractTest {

    private val tagFile = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt")
        .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt") }
    private val buttonFile = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt")
        .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt") }

    @Test
    fun tagUsesSameChromePrimitivesAsHost() {
        val text = tagFile.readCode()
        assertTrue("Tag 须用 unifiedInteractiveChromeOuterTransform", text.hasCode("unifiedInteractiveChromeOuterTransform"))
        assertTrue("Tag 须用 UnifiedInteractiveChromeOverlays", text.hasCode("UnifiedInteractiveChromeOverlays"))
        assertTrue("Tag 须用 unifiedInteractiveChromeTapGestures", text.hasCode("unifiedInteractiveChromeTapGestures"))
    }

    @Test
    fun buttonUsesSameChromePrimitivesAsHost() {
        val text = buttonFile.readCode()
        // Button 用 TouchOverlay + TapGestures（与 Host 同积木）；transform 是自建 graphicsLayer（等价 OuterTransform）
        assertTrue("Button 须用 UnifiedInteractiveChromeTouchOverlay 或 unifiedInteractiveChromeTapGestures",
            text.hasCode("UnifiedInteractiveChromeTouchOverlay") || text.hasCode("unifiedInteractiveChromeTapGestures"))
    }

    @Test
    fun tagNotUsingPopup() {
        val text = tagFile.readCode()
        assertTrue("Tag 须禁止挂 InteractiveChipPressPopup（mem-079）", !text.hasCode("InteractiveChipPressPopup("))
    }

    @Test
    fun tagClipEscapeUsesHostState() {
        val text = tagFile.readCode()
        assertTrue("Tag ClipEscape 须用 LocalUnifiedInteractiveChromeClipEscapeState", text.hasCode("LocalUnifiedInteractiveChromeClipEscapeState"))
        assertTrue(
            "Tag ClipEscape 须用所有权助手（禁 elevated 即 hideVisual）",
            text.hasCode("unifiedTagOwnsClipEscapeVisual") &&
                text.hasCode("unifiedTagShouldPublishClipEscape"),
        )
    }

    @Test
    fun hostAvailableForFutureWiring() {
        val text = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue("Host 须支持 clipEscape 参数（5.1）", text.hasCode("clipEscape: UnifiedInteractiveChromeClipEscapeState?"))
        assertTrue("Host 须支持 hitSize/visualSize 参数（5.2）", text.hasCode("hitSize: Dp?") && text.hasCode("visualSize: Dp?"))
    }
}
