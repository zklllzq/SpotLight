package com.xmankevin.lightspot.data.llm

import android.os.PowerManager
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor.Tier
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
/**
 * 锁住热控退让的判据与倍数。
 *
 * 比例口径是「相对该核自身常态基线」（见 CpuFrequencyCapProbe），不是相对硬件峰值——
 * 后者曾导致 SM8845P 平板空闲即被判需要退让。用两台实测设备的数据双向卡住阈值：
 * 手机热控高档必须触发退让，平板正常负载不得触发。
 */
class InferenceThermalGovernorTest {

    @Test
    fun `手机热控高档判为 HOT`() {
        // PMA120 gearVal=9（已开始压屏幕亮度与刷新率）换算到基线口径 48.3%
        assertEquals(Tier.HOT, InferenceThermalGovernor.capTierOf(0.483))
        assertEquals(Tier.HOT, InferenceThermalGovernor.capTierOf(0.499))
    }

    @Test
    fun `手机热控中档判为 WARM`() {
        // PMA120 gearVal=7 换算到基线口径 54.8%
        assertEquals(Tier.WARM, InferenceThermalGovernor.capTierOf(0.548))
        assertEquals(Tier.WARM, InferenceThermalGovernor.capTierOf(0.50))
        assertEquals(Tier.WARM, InferenceThermalGovernor.capTierOf(0.649))
    }

    @Test
    fun `平板正常负载不得触发退让`() {
        // OPD2515/SM8845P 空闲 100%、跑推理 74.1%——都属常态，不是热控压制。
        // 用硬件峰值做分母时这两个值分别是 58.6% 和 43.4%，会被误判为 WARM/HOT。
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.capTierOf(1.0))
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.capTierOf(0.741))
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.capTierOf(0.65))
    }

    @Test
    fun `限频节点读不到时不参与决策`() {
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.capTierOf(null))
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.tempTierOf(null))
        // 两项判据都不可用时不得误判为烫
        assertEquals(
            Tier.NORMAL,
            InferenceThermalGovernor.tierOf(null, null, PowerManager.THERMAL_STATUS_NONE),
        )
    }

    @Test
    fun `机身温度档位边界`() {
        assertEquals(Tier.NORMAL, InferenceThermalGovernor.tempTierOf(36.9))
        assertEquals(Tier.WARM, InferenceThermalGovernor.tempTierOf(37.0))
        assertEquals(Tier.WARM, InferenceThermalGovernor.tempTierOf(39.4))
        assertEquals(Tier.HOT, InferenceThermalGovernor.tempTierOf(39.5))
    }

    @Test
    fun `三项判据取最严者`() {
        // 限频已到 HOT，温度尚正常 —— 限频比温度灵敏，须按 HOT 处理
        assertEquals(
            Tier.HOT,
            InferenceThermalGovernor.tierOf(0.483, 30.0, PowerManager.THERMAL_STATUS_NONE),
        )
        // 温度已到 HOT，限频尚未落到 cpufreq —— 温度是先行指标，同样按 HOT
        assertEquals(
            Tier.HOT,
            InferenceThermalGovernor.tierOf(1.0, 40.0, PowerManager.THERMAL_STATUS_NONE),
        )
        // 限频 WARM、温度 NORMAL
        assertEquals(
            Tier.WARM,
            InferenceThermalGovernor.tierOf(0.60, 30.0, PowerManager.THERMAL_STATUS_NONE),
        )
    }

    @Test
    fun `平板跑推理时前台不得被额外拖慢`() {
        // 回归：SM8845P 上曾因分母用硬件峰值，前台任务每次被判 HOT 多等 1.5 倍间隔
        val tier = InferenceThermalGovernor.tierOf(0.741, 33.0, PowerManager.THERMAL_STATUS_NONE)
        assertEquals(Tier.NORMAL, tier)
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(tier, backgroundTask = false), 0.001)
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(tier, backgroundTask = true), 0.001)
    }

    @Test
    fun `标准热状态非 0 直接按最高档`() {
        assertEquals(
            Tier.HOT,
            InferenceThermalGovernor.tierOf(1.0, 20.0, PowerManager.THERMAL_STATUS_MODERATE),
        )
        assertEquals(
            Tier.HOT,
            InferenceThermalGovernor.tierOf(1.0, 20.0, PowerManager.THERMAL_STATUS_SEVERE),
        )
        // LIGHT 尚未到 MODERATE，不触发
        assertEquals(
            Tier.NORMAL,
            InferenceThermalGovernor.tierOf(1.0, 20.0, PowerManager.THERMAL_STATUS_LIGHT),
        )
    }

    @Test
    fun `前台任务在 WARM 档不额外等待`() {
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(Tier.WARM, backgroundTask = false), 0.001)
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(Tier.NORMAL, backgroundTask = false), 0.001)
    }

    @Test
    fun `后台任务退让幅度大于前台`() {
        for (tier in listOf(Tier.WARM, Tier.HOT)) {
            val background = InferenceThermalGovernor.multiplierFor(tier, backgroundTask = true)
            val foreground = InferenceThermalGovernor.multiplierFor(tier, backgroundTask = false)
            assertEquals(
                "$tier 档后台退让必须严于前台",
                true,
                background > foreground,
            )
        }
    }

    @Test
    fun `NORMAL 档前后台都不退让`() {
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(Tier.NORMAL, backgroundTask = true), 0.001)
        assertEquals(1.0, InferenceThermalGovernor.multiplierFor(Tier.NORMAL, backgroundTask = false), 0.001)
    }

    @Test
    fun `档位越高退让越多`() {
        for (background in listOf(true, false)) {
            val normal = InferenceThermalGovernor.multiplierFor(Tier.NORMAL, background)
            val warm = InferenceThermalGovernor.multiplierFor(Tier.WARM, background)
            val hot = InferenceThermalGovernor.multiplierFor(Tier.HOT, background)
            assertEquals("background=$background WARM 不得小于 NORMAL", true, warm >= normal)
            assertEquals("background=$background HOT 必须大于 WARM", true, hot > warm)
        }
    }
}
