package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏换栏「平移中」只有一个判断：位移精确回 0、淡变走完才算停稳。
 * 带回弹的换栏曲线按阈值判会在冲过 0 点时误判停稳，HDR 表面边移边挂。
 */
class FluxColumnTravelingGuardTest {

    @Test
    fun settledOnlyWhenOffsetExactlyZeroAndFadeComplete() {
        assertFalse(isFluxColumnTraveling(offset = 0f, fade = 1f))
        assertTrue(isFluxColumnTraveling(offset = 0.001f, fade = 1f))
        assertTrue(isFluxColumnTraveling(offset = -0.01f, fade = 1f))
        assertTrue(isFluxColumnTraveling(offset = 0f, fade = 0.999f))
    }

    @Test
    fun allTabLayers_useTheSingleTravelingJudgement() {
        for (path in listOf("ui/LightSpotHomeTabPagerLayers.kt", "ui/LightSpotPodcastTabLayer.kt")) {
            val src = SourceGuard.readExact(path)
            assertTrue("$path 须经 rememberFluxColumnTraveling 判断平移中", src.hasCode("rememberFluxColumnTraveling("))
            assertFalse("$path 不得手写平移判断", src.hasCode("!= 0f ||"))
            assertFalse("$path 不得按阈值判停稳", src.hasCode("0.02f"))
        }
    }

    /**
     * 离场停帧期间表面必须撤下，且和盖图同一帧。
     * - 直接对表面发隐藏事务不可靠：栏目一动 SurfaceView 重做表面事务又显示出来（2026-12-15 真机）。
     * - 设成不可见会当场销毁表面，盖图还没上屏，弹窗 / 换页 / 切栏各闪一帧黑（2026-12-15 20:30 会话日志）。
     * 正解：盖图期间宿主不画这块 View，渲染线程随同一帧撤下表面。
     */
    @Test
    fun detachHold_hidesSurfaceBySkippingDraw_sameFrameAsCover() {
        val image = SourceGuard.readExact("ui/unified/hdr/HdrImageSurfaceView.kt")
        assertTrue(image.hasCode("view.setHiddenForDetach(forceCover)"))
        assertTrue(image.hasCode("drawWithContent { if (!forceCover) drawContent() }"))
        val hide = KotlinAst.functionTail(
            SourceGuard.readExact("ui/unified/hdr/UltraHdrGLSurfaceView.kt"),
            "setHiddenForDetach",
        )
        assertFalse(hide.hasCode("View.INVISIBLE"))
        assertFalse(hide.hasCode("visibility ="))
        assertFalse(hide.hasCode("applyTransactionOnDraw"))
        assertFalse(hide.hasCode(".setVisibility(sc"))
        assertTrue("撤下期间缓冲仍在，重画出来须补报首帧，盖图才会渐隐", hide.hasCode("onFirstFrameShown?.invoke()"))
    }
}
