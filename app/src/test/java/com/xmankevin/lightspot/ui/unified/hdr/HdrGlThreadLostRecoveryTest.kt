package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.components.unifiedPanelMaxSheetHeightPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 面板高度形变时光晕 Surface 不得跟着改尺寸；GL 线程被 SurfaceControl release 竞态弄死后必须重建，
 * 不能只吞异常（吞掉后 Looper 已退出，此后按压永远没有光晕）。
 */
class HdrGlThreadLostRecoveryTest {

    private fun runOnFreshThread(previous: Thread.UncaughtExceptionHandler?, body: () -> Unit) {
        val thread = Thread { body() }
        if (previous != null) thread.uncaughtExceptionHandler = previous
        thread.start()
        thread.join(5_000)
    }

    @Test
    fun releaseRace_swallowed_andReportsThreadLost() {
        val lost = AtomicInteger(0)
        val forwarded = AtomicReference<Throwable?>(null)
        runOnFreshThread(previous = { _, e -> forwarded.set(e) }) {
            HdrGlSurfaceSafety.installGlThreadReleaseRaceHandler(onThreadLost = { lost.incrementAndGet() })
            throw NullPointerException(
                "mNativeObject of Surface(name=<released>)/@0x38bdc4 is null. Have you called release() already?",
            )
        }
        assertEquals("竞态吞掉后必须通知所属 View 重建 GL", 1, lost.get())
        assertEquals("竞态不得再转交原处理器", null, forwarded.get())
    }

    @Test
    fun otherErrors_forwardedToPrevious_withoutThreadLost() {
        val lost = AtomicInteger(0)
        val forwarded = AtomicReference<Throwable?>(null)
        val boom = IllegalStateException("boom")
        runOnFreshThread(previous = { _, e -> forwarded.set(e) }) {
            HdrGlSurfaceSafety.installGlThreadReleaseRaceHandler(onThreadLost = { lost.incrementAndGet() })
            throw boom
        }
        assertEquals(0, lost.get())
        assertSame(boom, forwarded.get())
    }

    @Test
    fun glSurfaceViews_rebuildPipelineWhenGlThreadLost() {
        val installWithRecovery = Regex(
            """installGlThreadReleaseRaceHandler\(\s*onThreadLost\s*=\s*\{\s*post\s*\{\s*recoverAfterGlThreadLost\(\s*generation\s*\)""",
        )
        for (file in listOf("ui/unified/hdr/HdrGlowGLSurfaceView.kt", "ui/unified/hdr/UltraHdrGLSurfaceView.kt")) {
            val src = SourceGuard.read(file)
            assertTrue("$file 须带 onThreadLost 安装竞态处理器", installWithRecovery.containsMatchIn(src))
            val recover = src.substringAfter("private fun recoverAfterGlThreadLost(").substringBefore("\n    }\n")
            assertTrue("$file 旧代回调不得拆新管线", recover.hasCode("generation != glGeneration"))
            assertTrue("$file 须拆死管线并重建", recover.hasCode("teardown()") && recover.hasCode("setup()"))
            assertTrue("$file setup 须推进代数", src.substringAfter("private fun setup()").hasCode("glGeneration += 1"))
        }
    }

    @Test
    fun unifiedPanelGlowSurface_heightPinned_notFollowingContentMorph() {
        val panel = SourceGuard.read("ui/components/UnifiedPanel.kt")
        val glowBlock = panel.substringAfter("val glowSurfaceHeightPx").substringBefore("SideEffect {")
        assertTrue(
            "光晕 Surface 高度须取面板 sheet 最大高度",
            glowBlock.hasCode("unifiedPanelMaxSheetHeightPx(") &&
                glowBlock.hasCode("maxHeightFraction = maxHeightFraction") &&
                glowBlock.hasCode("UnifiedPanelDragHandleRowHeight") &&
                glowBlock.hasCode("UnifiedPanelMinContentHeight"),
        )
        assertTrue(
            "面板光晕 Surface 须钉高，禁止只 matchParentSize 跟着面板高度形变",
            Regex("""HdrGlowOverlayRoot\([\s\S]*?\.hdrGlowSurfaceStableHeight\(\s*glowSurfaceHeightPx\s*\)""")
                .containsMatchIn(glowBlock),
        )
    }

    @Test
    fun panelMaxSheetHeight_coversHandlePlusContentCap_andMinHeight() {
        // 3168 × 0.75 = 2376，把手行 18dp@2.625 ≈ 47.25 → 2423.25 向上取整
        assertEquals(
            2424,
            unifiedPanelMaxSheetHeightPx(
                containerHeightPx = 3168f,
                maxHeightFraction = 0.75f,
                handleRowHeightPx = 47.25f,
                minSheetHeightPx = 525f,
            ),
        )
        // 内容上限很小时不得低于面板最小高度
        assertEquals(
            525,
            unifiedPanelMaxSheetHeightPx(
                containerHeightPx = 400f,
                maxHeightFraction = 0.75f,
                handleRowHeightPx = 47.25f,
                minSheetHeightPx = 525f,
            ),
        )
    }

    @Test
    fun stableHeightModifier_neverClipsTallerHost() {
        val src = SourceGuard.read("ui/unified/hdr/HdrGlowOverlayRoot.kt")
        val body = src.substringAfter("fun Modifier.hdrGlowSurfaceStableHeight(").substringBefore("\n}\n")
        assertTrue(
            "宿主比钉高还高时须跟宿主走，禁止截断底部光晕",
            body.hasCode("maxOf(heightPx, boundedParentHeight, constraints.minHeight)"),
        )
    }
}
