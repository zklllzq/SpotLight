package com.xmankevin.lightspot.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe
/**
 * 锁住限频比例的分母语义。
 *
 * 曾用 `cpuinfo_max_freq`（硬件峰值）当分母，导致 SM8845P 平板空闲时算出 58.6%、
 * 被热控退让逻辑误判为需要退让。分母必须是该核观察到的常态基线。
 */
@RunWith(RobolectricTestRunner::class)
class CpuFrequencyCapProbeTest {

    @After
    fun tearDown() {
        CpuFrequencyCapProbe.resetForTest()
    }

    @Test
    fun `基线未知时视作未限频`() {
        assertEquals(1.0, CpuFrequencyCapProbe.ratioAgainstBaseline(1_651_200L, 0L), 0.001)
        assertEquals(1.0, CpuFrequencyCapProbe.ratioAgainstBaseline(1_651_200L, -1L), 0.001)
    }

    @Test
    fun `当前值等于基线时为满比例`() {
        assertEquals(1.0, CpuFrequencyCapProbe.ratioAgainstBaseline(2_227_200L, 2_227_200L), 0.001)
    }

    @Test
    fun `比例不得超过 1`() {
        // 基线上调有滞后，当前值可能短暂高于旧基线；比例须夹到 1 以免出现「负限频」
        assertEquals(1.0, CpuFrequencyCapProbe.ratioAgainstBaseline(3_000_000L, 2_227_200L), 0.001)
    }

    @Test
    fun `平板实测值换算到基线口径不触发退让`() {
        // OPD2515/SM8845P：cpu6 硬件峰值 3.80GHz、常态基线 2.23GHz、跑推理时 1.65GHz
        val ratio = CpuFrequencyCapProbe.ratioAgainstBaseline(1_651_200L, 2_227_200L)
        assertEquals(0.741, ratio, 0.005)
        // 同一读数按硬件峰值算只有 43.4%，那正是此前误判 HOT 的原因
        val hardwareRatio = 1_651_200.0 / 3_801_600.0
        assertTrue("硬件峰值口径应显著低于基线口径", hardwareRatio < ratio - 0.25)
    }

    @Test
    fun `手机热控高档换算后仍是低比例`() {
        // PMA120/SM8850：基线取观察到的最高 scaling_max（83.6% 档），gearVal=9 时降到 40.4% 档
        val baseline = 836_000L
        val ratio = CpuFrequencyCapProbe.ratioAgainstBaseline(404_000L, baseline)
        assertEquals(0.483, ratio, 0.005)
        assertTrue("手机热控高档必须落在 HOT 区间内", ratio < 0.50)
    }

    @Test
    fun `真机读取不崩溃且比例在合法区间`() {
        // JVM 单测环境没有 sysfs，应返回 null 而不是抛异常
        val snapshot = CpuFrequencyCapProbe.current()
        if (snapshot != null) {
            assertTrue(snapshot.worstRatio in 0.0..1.0)
            assertTrue(snapshot.avgRatio in 0.0..1.0)
            assertTrue(snapshot.cores > 0)
        }
    }
}
