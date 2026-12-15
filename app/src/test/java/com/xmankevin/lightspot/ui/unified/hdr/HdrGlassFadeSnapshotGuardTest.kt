package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浮层（菜单 / 弹窗）在 HDR 图上淡入淡出时，玻璃采样不得带页内 SurfaceView 挖洞：
 * 采样层合成时挖洞重放会把半透明玻璃整块擦空（只剩直角框）。真机逐帧对照已证实。
 */
class HdrGlassFadeSnapshotGuardTest {

    private val bridge = SourceGuard.repoFile(
        "app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlassSampleBridge.kt",
    ).readCode()

    @Test
    fun fadingHost_drawsPageSnapshotInsteadOfLiveHolePunchedSample() {
        assertTrue("淡入淡出期须走页快照底图", bridge.hasCode("drawFadeSnapshotBase(glassRoot, layerBlock)"))
        assertTrue("页快照须来自采样源图层", bridge.hasCode("pageBackdrop.graphicsLayer.toImageBitmap()"))
        assertTrue("完全展开后须重拍，供收起首帧", bridge.hasCode("snapshotTakenWhileVisible = true"))
        assertTrue(
            "宿主可见度读自统一宿主透明度，常驻 chrome 不拍快照",
            bridge.hasCode("LocalUnifiedInteractiveChromeHostAlpha.current.takeUnless { it === FullyVisibleHostAlpha }"),
        )
    }

    /** 完全展开时实时页采样同样带挖洞：玻璃层按外接矩形重放，菜单圆角外露出直角框。 */
    @Test
    fun fullyVisibleHost_overHdrSurface_keepsPageSnapshot() {
        assertTrue("页里有 HDR 槽位时视为带挖洞", bridge.hasCode("val livePageHasHdrHole = registry.slots.isNotEmpty()"))
        assertTrue(
            "完全展开且带挖洞时仍画页快照",
            bridge.hasCode("if (livePageHasHdrHole && fadeSnapshot != null) {"),
        )
    }

    @Test
    fun pageSampleHosts_reportBackdropOrigin() {
        for (path in listOf(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt",
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/PortraitForegroundPageCaptureHost.kt",
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/glass/TopBarFrostedBackdrop.kt",
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/ArticleFullscreenImageOverlay.kt",
        )) {
            val src = SourceGuard.repoFile(path).readCode()
            assertTrue("$path 录制采样源须上报根坐标原点", src.hasCode(".reportHdrSampleBackdropOrigin("))
        }
    }
}
