package com.xmankevin.lightspot.core.motion

import kotlin.math.abs

/**
 * 方案稿 3.2 / 4.2 / 4.3 / 4.4 的动效数值。只放数字，Compose 规格在统一视觉层引用。
 */
object FluxFrameMotionPolicy {
    const val COLUMN_TRAVEL_DP = 56f
    const val PHONE_SCALE_FROM = 0.94f
    const val PAD_SCALE_FROM = 0.96f
    const val PAD_RIGHT_FADE_MS = 200
    /** 方案稿 `.a-pg`：栏目换走淡出 160ms，换来 60ms 后淡入 220ms（std）；位移缩放 500ms / `--sp`。 */
    const val TAB_FADE_OUT_MS = 160
    const val TAB_FADE_IN_MS = 220
    const val TAB_FADE_IN_DELAY_MS = 60
    const val COLUMN_SWITCH_MS = 500
    /** 方案稿 `.a-lay.on`：栏目换回来时右栏层 80ms 淡入；换走时 [PAD_RIGHT_FADE_MS]。 */
    const val PAD_RIGHT_FADE_IN_MS = 80
    /** 方案稿 `.a-lamp`：右栏空着时，灯 300ms（std）换栏淡入淡出。 */
    const val LAMP_FADE_MS = 300

    const val DETAIL_GROW_FROM = 0.22f
    /** 被盖住那层缩到的比例，与统一面板 / 弹窗背后页面同值（原点在正中），每多盖一层再乘一次。 */
    const val COVER_SCALE = 0.97f
    /** 被盖住那层的黑色遮罩，与统一面板 / 弹窗遮罩同值；不加模糊。 */
    const val COVER_SCRIM = 0.52f
    /**
     * 缩放与面板 / 弹窗背后页面同一条：460ms，曲线 (0.2, 0, 0, 1)。压暗盖上、退掉都跟缩放走这同一条，
     * 进入时随子页长出慢慢变暗，返回时和上层收回（[GROW_CLOSE_MS]）同时结束；竖屏、横屏子栏 / 父栏一套。
     */
    const val COVER_SCALE_MS = 460
    const val PHONE_BACK_SCALE = 0.88f
    const val PAD_BACK_SCALE = 0.90f
    const val BACK_COMMIT = 0.40f
    const val EDGE_BACK_DP = 24f

    /** 方案稿 `.a-lay`：打开 --to 500ms / e1，收回 --tc 460ms / sp2；透明度开 80ms，收 340ms 后 140ms。 */
    const val GROW_OPEN_MS = 500
    /** 迷你播放器与播客全页对开。比普通长出更长，前段才不会一闪而过；横竖屏同一段、同一条曲线。 */
    const val PODCAST_GROW_MS = 700
    const val GROW_CLOSE_MS = 460
    const val GROW_ALPHA_IN_MS = 80
    const val GROW_ALPHA_OUT_MS = 140
    const val GROW_ALPHA_OUT_DELAY_MS = 340
    const val GROW_RADIUS_DP = 20f
    const val GROW_INNER_SCALE_MIN = 0.6f
    const val GROW_FALLBACK_W_DP = 120f
    const val GROW_FALLBACK_H_DP = 56f
    const val GROW_SHADOW_DP = 24f
    /** 记下的点击位置多久内还算这一次打开用的。 */
    const val GROW_ORIGIN_FRESH_MS = 1500L
    /** `.a-lay.gone`：没法缩回原处时 160ms 淡掉。 */
    const val DROP_MS = 160
    /** 跟手返回松手后回位 500ms / e1。 */
    const val COVER_MS = 500
    /** 跟手返回：手机 translateX(p·70) scale(1−.12p)；大屏 translateX(d·.3) scale(1−.1p)、圆角 28·min(1,3p)。 */
    const val PHONE_BACK_SHIFT_DP = 70f
    const val PHONE_BACK_SHRINK = 0.12f
    const val PAD_BACK_SHRINK = 0.10f
    const val PAD_BACK_SPAN = 0.6f
    const val PAD_BACK_SHIFT = 0.3f
    const val PAD_BACK_RADIUS_DP = 28f
    const val PHONE_BACK_TRAVEL_DP = 220f
    /** 大屏非当前栏目的右栏层 .2s 淡掉。 */
    const val PAD_LAYER_TAB_FADE_MS = 200

    const val EXPAND_SPRING_DAMPING = 0.82f
    const val EXPAND_SPRING_STIFFNESS = 180f
    const val EXPAND_STAGGER_MS = 45
    const val ORIENTATION_MS = 560

    /** 拖到栏宽上下限时光缝的警示色。平时光缝取分割线滑块按压光同色（亮色主题蓝 / 暗色超白 HDR）。 */
    const val SEAM_LIMIT_ARGB = 0xFFFF8A5C.toInt()
    /** 光缝点亮：自滑块处向上下两头裂开并变亮。 */
    const val SEAM_OPEN_MS = 240
    /** 光缝熄灭：向滑块处合拢并淡掉，比点亮慢一点，像余光收回。 */
    const val SEAM_CLOSE_MS = 360

    data class TabPose(val travelDp: Float, val scale: Float, val alpha: Float)

    /**
     * [offset] 是栏目下标差，可以是 ±2。中间那一栏 [shown] 为 false，透明度保持 0，不会从画面中间穿过去。
     * [span] 是这一跳跨了几栏，缩放和透明度按整段行程走。
     */
    fun tabPose(offset: Float, vertical: Boolean, span: Float = 1f, shown: Boolean = true): TabPose {
        val travel = offset * COLUMN_TRAVEL_DP
        val from = if (vertical) PAD_SCALE_FROM else PHONE_SCALE_FROM
        if (!shown) return TabPose(travel, from, 0f)
        val mag = (abs(offset) / span.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val scale = from + (1f - from) * (1f - mag)
        val raw = 1f - mag
        val alpha = if (raw < 0.01f) 0f else raw
        return TabPose(travel, scale, alpha)
    }

    /** 盖住 [depth] 层后的缩放：面板叠弹窗同一规则，逐层相乘。 */
    fun coveredScale(depth: Int = 1): Float = pow(COVER_SCALE, depth)

    /** 盖住 [depth] 层后的亮度：每层一张 [COVER_SCRIM] 黑遮罩叠乘。 */
    fun coveredBrightness(depth: Int = 1): Float = pow(1f - COVER_SCRIM, depth)

    private fun pow(base: Float, depth: Int): Float {
        var r = 1f
        repeat(depth.coerceAtLeast(0)) { r *= base }
        return r
    }

    /** `.a-in` 初始缩放：源宽 / 栏宽，夹在 [GROW_INNER_SCALE_MIN, 1]。 */
    fun growInnerScale(sourceWidth: Float, paneWidth: Float): Float =
        if (paneWidth <= 1f) 1f else (sourceWidth / paneWidth).coerceIn(GROW_INNER_SCALE_MIN, 1f)

    fun backFloor(pad: Boolean): Float = if (pad) PAD_BACK_SCALE else PHONE_BACK_SCALE

    fun backShouldCommit(progress: Float): Boolean = progress >= BACK_COMMIT
}
