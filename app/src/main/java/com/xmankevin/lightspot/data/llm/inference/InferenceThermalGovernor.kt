package com.xmankevin.lightspot.data.llm.inference
import android.os.PowerManager
import android.util.Log
import com.xmankevin.lightspot.util.perf.CpuFrequencyCapProbe
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
/**
 * 按热控压制程度决定连续端侧推理之间的冷却间隔。
 *
 * 背景：ColorOS 的私有热控逐级限频（`com.oplus.athena` 的 `gearVal`），而
 * [PowerManager.getCurrentThermalStatus] 全程为 0，标准 API 完全感知不到这轮降频。
 * 连续排队推理会把温度持续推高，档位一旦冲到顶，系统会连带压低屏幕亮度与刷新率——
 * 那影响的是用户正在看的界面，代价远大于推理晚几秒完成。
 *
 * 判据取三者中最严的一项：
 * - [CpuFrequencyCapProbe] 的限频比例：热控压制的**直接结果**，最灵敏；
 * - 机身温度：限频尚未落到 cpufreq 时的先行指标；
 * - 标准热状态：一旦非 0 说明已严重到 framework 都介入，直接按最高档处理。
 *
 * 前台与后台分别取不同倍数：用户正在等结果的任务基本不额外等待，后台批量任务（静默补跑、
 * 每日/每周摘要补全等）才大幅退让。只影响任务**之间**的间隔，不改线程数、不改单次推理的
 * 计算强度，故不牺牲单任务速度。
 */
object InferenceThermalGovernor {

    private const val TAG = "InferenceThermal"

    /** 私有热控开始抬档的机身温度；低于此值不额外等待。 */
    private const val WARM_TEMP_C = 37.0

    /** 接近 preHeatThreshold（实测 40.0℃ 触发最高档）的温度。 */
    private const val HOT_TEMP_C = 39.5

    /**
     * 限频比例阈值。比例的分母是 [CpuFrequencyCapProbe] 的**自适应基线**（该核观察到的最高
     * `scaling_max_freq`），语义是「相对这台设备自己的常态掉了多少」，不含机型绝对频率。
     *
     * 两台实测设备换算到该口径后的分布：
     *
     * | 设备 | 状态 | 相对基线 | 期望档位 |
     * |---|---|---|---|
     * | PMA120 / SM8850 | 正常波动 | 63%~100% | NORMAL~WARM |
     * | PMA120 / SM8850 | `gearVal=7` | 54.8% | WARM |
     * | PMA120 / SM8850 | `gearVal=9`（降亮度与刷新率） | 48.3% | HOT |
     * | OPD2515 / SM8845P | 空闲 | 100% | NORMAL |
     * | OPD2515 / SM8845P | 跑推理 | 74.1% | NORMAL |
     *
     * 平板跑推理时掉到 74% 属于正常负载响应而非热控压制，不应触发退让；真正需要退让的是
     * `gearVal` 抬到高档、系统开始动屏幕的那一段。故 HOT 取 0.50、WARM 取 0.65。
     */
    private const val HOT_CAP_RATIO = 0.50
    private const val WARM_CAP_RATIO = 0.65

    /**
     * 前台任务用户正在等待，除非已到最高档否则不额外拉长；后台任务是发热主因，退让幅度更大。
     */
    private const val FOREGROUND_WARM_MULTIPLIER = 1.0
    private const val FOREGROUND_HOT_MULTIPLIER = 1.5
    private const val BACKGROUND_WARM_MULTIPLIER = 2.5
    private const val BACKGROUND_HOT_MULTIPLIER = 5.0

    enum class Tier { NORMAL, WARM, HOT }

    fun currentTier(): Tier = tierOf(
        capRatio = CpuFrequencyCapProbe.current()?.worstRatio,
        bodyTempC = PowerThermalTelemetry.currentBodyTempC(),
        thermalStatus = PowerThermalTelemetry.currentThermalStatus(),
    )

    /**
     * 三项判据取最严者。[capRatio] 与 [bodyTempC] 为 null 表示该判据不可用（节点读不到、
     * 尚未收到电池广播），此时不参与决策而非按最坏处理——读不到不等于烫。
     */
    internal fun tierOf(capRatio: Double?, bodyTempC: Double?, thermalStatus: Int): Tier {
        // 标准热状态一旦非 0，说明已经严重到 framework 都介入了，直接按最高档处理
        if (thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
            return Tier.HOT
        }
        val byCap = capTierOf(capRatio)
        val byTemp = tempTierOf(bodyTempC)
        return if (byTemp.ordinal > byCap.ordinal) byTemp else byCap
    }

    /** 按当前档位与任务类型放大 [baseGapMs]；无需退让时原样返回。 */
    fun interInferenceGapMs(baseGapMs: Long, backgroundTask: Boolean): Long {
        val tier = currentTier()
        val multiplier = multiplierFor(tier, backgroundTask)
        if (multiplier <= 1.0) return baseGapMs
        val scaled = (baseGapMs * multiplier).toLong()
        val cap = CpuFrequencyCapProbe.current()
        Log.i(
            TAG,
            "gap scaled: tier=$tier background=$backgroundTask " +
                "cpuCap=${cap?.let { "%.1f%%".format(it.worstRatio * 100.0) } ?: "na"} " +
                "capHw=${cap?.let { "%.1f%%".format(it.worstHardwareRatio * 100.0) } ?: "na"} " +
                "bodyTempC=${PowerThermalTelemetry.currentBodyTempC() ?: "na"} " +
                "thermalStatus=${PowerThermalTelemetry.currentThermalStatus()} " +
                "base=${baseGapMs}ms -> ${scaled}ms",
        )
        return scaled
    }

    internal fun multiplierFor(tier: Tier, backgroundTask: Boolean): Double = when (tier) {
        Tier.NORMAL -> 1.0
        Tier.WARM -> if (backgroundTask) BACKGROUND_WARM_MULTIPLIER else FOREGROUND_WARM_MULTIPLIER
        Tier.HOT -> if (backgroundTask) BACKGROUND_HOT_MULTIPLIER else FOREGROUND_HOT_MULTIPLIER
    }

    /** 限频比例档位；节点不可读（null）时视作未限频。 */
    internal fun capTierOf(ratio: Double?): Tier = when {
        ratio == null -> Tier.NORMAL
        ratio < HOT_CAP_RATIO -> Tier.HOT
        ratio < WARM_CAP_RATIO -> Tier.WARM
        else -> Tier.NORMAL
    }

    /** 机身温度档位；尚未收到电池广播（null）时视作正常。 */
    internal fun tempTierOf(tempC: Double?): Tier = when {
        tempC == null -> Tier.NORMAL
        tempC >= HOT_TEMP_C -> Tier.HOT
        tempC >= WARM_TEMP_C -> Tier.WARM
        else -> Tier.NORMAL
    }
}
