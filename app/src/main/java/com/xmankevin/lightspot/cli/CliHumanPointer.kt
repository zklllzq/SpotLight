package com.xmankevin.lightspot.cli

/**
 * 真机手指轨迹：人不点正中、不走直线、压力会起伏。
 * 只改注入坐标/压力/尺寸，不改 Unified 可见形变或玻璃。
 * 抖动用 id 盐值，同一命中点可复现。
 */
object CliHumanPointer {
    const val TapInsetFraction = 0.22f
    const val TapOffsetFraction = 0.11f
    const val FlingXDriftFraction = 0.07f
    const val PathWobblePx = 5.5f
    const val HoldTremorPx = 1.6f
    const val HoldTremorSteps = 3
    const val PressureDown = 0.42f
    const val PressureHold = 0.90f
    const val PressureUp = 0.52f
    const val SizeDown = 0.36f
    const val SizeHold = 0.48f

    data class Sample(
        val x: Float,
        val y: Float,
        val pressure: Float,
        val size: Float,
    )

    fun tapPoint(box: CliHitTargets.Box, salt: Int): Pair<Float, Float> {
        val w = (box.right - box.left).coerceAtLeast(1f)
        val h = (box.bottom - box.top).coerceAtLeast(1f)
        val insetX = w * TapInsetFraction
        val insetY = h * TapInsetFraction
        val ox = (unit(salt, 1) - 0.5f) * 2f * w * TapOffsetFraction
        val oy = (unit(salt, 2) - 0.5f) * 2f * h * TapOffsetFraction
        val x = (box.centerX() + ox).coerceIn(box.left + insetX, box.right - insetX)
        val y = (box.centerY() + oy).coerceIn(box.top + insetY, box.bottom - insetY)
        return x to y
    }

    fun flingStartX(lane: CliHitTargets.Box, salt: Int): Float {
        val w = lane.right - lane.left
        val drift = (unit(salt, 3) - 0.5f) * 2f * w * FlingXDriftFraction
        return (lane.centerX() + drift).coerceIn(lane.left + w * 0.18f, lane.right - w * 0.18f)
    }

    fun flingEndX(startX: Float, lane: CliHitTargets.Box, salt: Int): Float {
        val w = lane.right - lane.left
        val drift = (unit(salt, 4) - 0.5f) * 2f * w * 0.035f
        return (startX + drift).coerceIn(lane.left + w * 0.16f, lane.right - w * 0.16f)
    }

    fun movePath(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        frames: Int,
        salt: Int,
        fling: Boolean,
    ): List<Sample> {
        val n = frames.coerceAtLeast(8)
        return (1..n).map { step ->
            val t = step / n.toFloat()
            val eased = if (fling) flingEase(t) else swipeEase(t)
            val wobble = kotlin.math.sin((t * 3.2f + unit(salt, 5)) * Math.PI.toFloat()) * PathWobblePx *
                (0.45f + unit(salt, 6) * 0.55f)
            val x = startX + (endX - startX) * eased + wobble
            val y = startY + (endY - startY) * eased
            Sample(x, y, pressure(t, up = step == n), size(t))
        }
    }

    fun holdTremor(x: Float, y: Float, salt: Int): List<Sample> =
        (1..HoldTremorSteps).map { step ->
            val t = step / HoldTremorSteps.toFloat()
            val dx = (unit(salt, 10 + step) - 0.5f) * 2f * HoldTremorPx
            val dy = (unit(salt, 20 + step) - 0.5f) * 2f * HoldTremorPx
            Sample(x + dx, y + dy, pressure(t * 0.5f, up = false), size(t * 0.5f))
        }

    fun downSample(x: Float, y: Float): Sample = Sample(x, y, PressureDown, SizeDown)

    fun upSample(x: Float, y: Float): Sample = Sample(x, y, PressureUp, SizeDown)

    fun pressure(progress: Float, up: Boolean): Float {
        if (up) return PressureUp
        val t = progress.coerceIn(0f, 1f)
        return PressureDown + (PressureHold - PressureDown) * t
    }

    fun size(progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        return SizeDown + (SizeHold - SizeDown) * t
    }

    /**
     * 甩滑：先慢后快，松手时速度最高，交给系统惯性。
     * `t^2 * (1.35 - 0.35t)` 末端斜率大于线性。
     */
    fun flingEase(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return (x * x * (1.35f - 0.35f * x)).coerceIn(0f, 1f)
    }

    fun swipeEase(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun salt(id: String): Int = id.hashCode()

    private fun unit(salt: Int, lane: Int): Float {
        var x = salt * 16777619 xor (lane * 31)
        x = x xor (x ushr 16)
        x *= 0x7feb352d
        x = x xor (x ushr 15)
        return ((x ushr 8) and 0xffff) / 65535f
    }
}
