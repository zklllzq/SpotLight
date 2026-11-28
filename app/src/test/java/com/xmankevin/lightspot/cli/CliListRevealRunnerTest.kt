package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.KotlinAst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliListRevealRunnerTest {
    private val landscapeLane = CliHitTargets.Box(200f, 485f, 1100f, 1440f)

    @Test
    fun rowUnderTopBar_doesNotFit_andShiftsContentDown() {
        // 实测：横屏卡 0..357 压在顶栏下，空档 485..1440。
        val row = CliHitTargets.Box(200f, 0f, 1100f, 357f)
        assertFalse(CliRowLanePolicy.fits(row, landscapeLane))
        val shift = CliRowLanePolicy.shift(row, landscapeLane)
        assertTrue("卡在空档上方，内容须往下挪 shift=$shift", shift < 0f)
        assertEquals(178.5f - 962.5f, shift, 0.1f)
    }

    @Test
    fun rowInsideLane_fits() {
        val row = CliHitTargets.Box(200f, 600f, 1100f, 957f)
        assertTrue(CliRowLanePolicy.fits(row, landscapeLane))
    }

    @Test
    fun rowCutByBottomBar_doesNotFit_andShiftsContentUp() {
        val row = CliHitTargets.Box(200f, 1300f, 1100f, 1657f)
        assertFalse(CliRowLanePolicy.fits(row, landscapeLane))
        assertTrue(CliRowLanePolicy.shift(row, landscapeLane) > 0f)
    }

    @Test
    fun rowTallerThanLane_fitsWhenCoveringLane_andAlignsTop() {
        val tall = CliHitTargets.Box(200f, 400f, 1100f, 1600f)
        assertTrue(CliRowLanePolicy.fits(tall, landscapeLane))
        val low = CliHitTargets.Box(200f, 700f, 1100f, 1900f)
        assertFalse(CliRowLanePolicy.fits(low, landscapeLane))
        assertEquals(700f - 485f, CliRowLanePolicy.shift(low, landscapeLane), 0.1f)
    }

    @Test
    fun backToTop_firstRowShowing_dragsExactlyRemainingOffset() {
        assertEquals(180f, CliRowLanePolicy.backToTopDistance(0, 180, 955f, 0.4f), 0.01f)
        assertEquals(382f, CliRowLanePolicy.backToTopDistance(8, 180, 955f, 0.4f), 0.01f)
    }

    @Test
    fun visibilityClassifiesByVisibleArea() {
        val raw = CliHitTargets.Box(0f, 0f, 100f, 100f)
        assertEquals(CliHitVisibilityPolicy.Full, CliHitVisibilityPolicy.classify(raw, CliHitTargets.Box(0f, 1f, 100f, 100f)))
        assertEquals(CliHitVisibilityPolicy.Partial, CliHitVisibilityPolicy.classify(raw, CliHitTargets.Box(0f, 40f, 100f, 100f)))
    }

    @Test
    fun revealAndRefresh_useSlowDragNotFling() {
        val reveal = KotlinAst.parseMain("cli/CliListRevealRunner.kt")
        assertTrue("露出须慢拖", KotlinAst.callCount(reveal, "injectDrag") > 0)
        assertEquals("露出不得甩", 0, KotlinAst.callCount(reveal, "injectFling"))
        assertEquals("露出不得走一次性甩页", 0, KotlinAst.callCount(reveal, "page"))
        val refresh = KotlinAst.parseMain("cli/CliHomeRefreshRunner.kt")
        assertTrue("下拉前须回顶", KotlinAst.callCount(refresh, "backToTop") > 0)
        assertTrue("须核对刷新已发起", KotlinAst.callCount(refresh, "counter") > 0)
    }
}
