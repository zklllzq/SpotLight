package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class LandscapeSplitHdrScrollSurfaceRegressionTest {

    @Test
    fun listScrollSession_refcount_twoPanesDoNotClobber() {
        val src = locate("ListScrollSession.kt").readCode()
        assertTrue(src.hasCode("fun acquire()") && src.hasCode("fun release()"))
        assertFalse("禁止布尔 setInProgress", src.hasCode("fun setInProgress"))
        val field = ListScrollSession::class.java.getDeclaredField("activeCount")
        field.isAccessible = true
        val counter = field.get(ListScrollSession) as AtomicInteger
        counter.set(0)
        ListScrollSession.acquire()
        ListScrollSession.acquire()
        assertTrue(ListScrollSession.inProgress())
        ListScrollSession.release()
        assertTrue(ListScrollSession.inProgress())
        ListScrollSession.release()
        assertFalse(ListScrollSession.inProgress())
    }

    @Test
    fun hdrGlass_liveDrawNotFrozenSnapshot_slotsPublishOnScroll() {
        val bridge = locateHdr("HdrGlassSampleBridge.kt").readCode()
        assertFalse(
            "禁止 remember(slots) 冻构造期槽位",
            bridge.hasCode("remember(base, slots)"),
        )
        assertFalse(
            "禁止拆分 publishLayout/publishBitmap 停几何",
            bridge.hasCode("publishLayout") || bridge.hasCode("publishBitmapIfPresent"),
        )
        assertFalse(
            "禁止 remember(structuralGeneration) 换 HDR 包装身份（pop 期全树 invalidate → SIGSEGV）",
            bridge.hasCode("remember(base, registry, registry.structuralGeneration)"),
        )
        assertTrue(
            "HDR 包装身份仅随 base/registry 稳定",
            bridge.hasCode("remember(base, registry)") &&
                bridge.hasCode("HdrAugmentedBackdrop"),
        )
        assertTrue(
            "自采样熔断须穿透 HDR 包装",
            bridge.hasCode("backdropSamplingIdentity") ||
                locate("LiquidGlassBackdrop.kt").readCode().hasCode("backdropSamplingIdentity"),
        )
        assertTrue(
            "backdrop 绘时读 live slots",
            bridge.hasCode("for (slot in registry.slots)") &&
                bridge.hasCode("HdrAugmentedBackdrop"),
        )
        assertTrue(
            "layoutGeometry 供 offset/layout 跟手",
            bridge.hasCode("layoutGeometry") && bridge.hasCode("layoutSlot"),
        )
        assertTrue(
            "onGloballyPositioned 滚动期仍 publish",
            bridge.hasCode("onGloballyPositioned") &&
                bridge.hasCode("publish(coords, bitmap)"),
        )
    }

    @Test
    fun hdrSurface_stabilizerOnlyHostScrollNotGlobalSession() {
        val safety = locateHdr("HdrGlSurfaceSafety.kt").readCode()
        assertTrue(safety.hasCode("hostListScrollInProgress.get()"))
        assertFalse(
            "禁止全局 ListScrollSession 推迟邻栏 Surface setFixedSize",
            safety.hasCode("ListScrollSession.inProgress()"),
        )
    }

    private fun locate(name: String): File =
        SourceGuard.locate(
            if (name.contains("/")) name else if (name == "MainActivity.kt") name else "ui/unified/$name",
        )

    private fun locateHdr(name: String): File = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/$name"),
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/$name"),
    ).first { it.isFile }
}
