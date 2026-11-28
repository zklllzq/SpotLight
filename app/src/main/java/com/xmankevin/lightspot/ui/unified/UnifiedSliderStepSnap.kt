package com.xmankevin.lightspot.ui.unified
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 统一滑块离散档位（steps > 0）的纯数值规则：磁吸、松手吸附、档位索引与刻度分数。
 * Material 与方案 C 液态滑条共用；不参与 Material3 阶梯量化。
 */

/** 磁吸阈值：距档位小于「半步长 × 该比例」时吸附（0–1）；偏小以便拖动时更跟手、仅接近档位才吸。 */
internal const val UNIFIED_SLIDER_MAGNETIC_SNAP_FRACTION = 0.22f

/**
 * 刻度 Canvas 宽度与 Material3 Track 一致（不含 thumb 占位）。
 * thumb 中心在 fraction 处为 trackWidth × fraction（与 Material3 steps=0 横向 Layout 一致）。
 */
internal fun unifiedSliderTickCenterX(trackWidthPx: Float, fraction: Float): Float {
    if (trackWidthPx <= 0f) return 0f
    return trackWidthPx * fraction.coerceIn(0f, 1f)
}

/**
 * 拖动过程中接近离散档位时磁吸；[stepCount] 为 valueRange 内等分间隔数（如 1–12 秒为 11）。
 */
internal fun applyMagneticSnapToSliderSteps(
    raw: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepCount: Int,
    magneticFraction: Float = UNIFIED_SLIDER_MAGNETIC_SNAP_FRACTION,
): Float {
    if (stepCount <= 0) return raw.coerceIn(valueRange.start, valueRange.endInclusive)
    val min = valueRange.start
    val max = valueRange.endInclusive
    val coerced = raw.coerceIn(min, max)
    val stepWidth = (max - min) / stepCount
    if (stepWidth <= 0f) return coerced
    val halfStep = stepWidth / 2f
    val threshold = halfStep * magneticFraction.coerceIn(0.05f, 0.95f)
    var nearestPos = coerced
    var nearestDist = Float.MAX_VALUE
    for (i in 0..stepCount) {
        val pos = min + i * stepWidth
        val dist = abs(coerced - pos)
        if (dist < nearestDist) {
            nearestDist = dist
            nearestPos = pos
        }
    }
    return if (nearestDist <= threshold) nearestPos else coerced
}

/**
 * 与 [snapSliderValueToNearestStep] / 磁吸档位一致的 tick 分数（含端点 0…1）。
 */
internal fun unifiedSliderTickFractions(stepCount: Int): FloatArray {
    if (stepCount <= 0) return floatArrayOf()
    return FloatArray(stepCount + 1) { index -> index.toFloat() / stepCount }
}

/**
 * 拖动过程中接近离散档位时磁吸；[stepCount] 为 valueRange 内等分间隔数（如 1–12 秒为 11）。
 */
internal fun snapSliderValueToNearestStep(
    raw: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepCount: Int,
): Float {
    if (stepCount <= 0) return raw.coerceIn(valueRange.start, valueRange.endInclusive)
    val min = valueRange.start
    val max = valueRange.endInclusive
    val coerced = raw.coerceIn(min, max)
    val stepWidth = (max - min) / stepCount
    if (stepWidth <= 0f) return coerced
    val stepIndex = ((coerced - min) / stepWidth).roundToInt().coerceIn(0, stepCount)
    return min + stepIndex * stepWidth
}

/** 当前值对应的离散档位索引（0…[stepCount]）；[stepCount]≤0 时返回 null。 */
internal fun sliderValueStepIndex(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepCount: Int,
): Int? {
    if (stepCount <= 0) return null
    val min = valueRange.start
    val max = valueRange.endInclusive
    val stepWidth = (max - min) / stepCount
    if (stepWidth <= 0f) return null
    return ((value.coerceIn(min, max) - min) / stepWidth).roundToInt().coerceIn(0, stepCount)
}

/** 值是否已落在某一档位停点上（磁吸/松手吸附后的状态）。 */
internal fun isSliderValueOnStep(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepCount: Int,
    epsilon: Float = 1e-3f,
): Boolean {
    if (stepCount <= 0) return false
    val snapped = snapSliderValueToNearestStep(value, valueRange, stepCount)
    return abs(value - snapped) <= epsilon
}
