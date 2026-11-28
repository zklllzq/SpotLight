package com.xmankevin.lightspot.core.migration

/**
 * 升级页进首页：首页在不透明升级层下组树，准备好后先收文案再揭开纯色背板。
 * 禁止半透明升级页叠在未完成的首页上（混层又丑又卡）。
 */
object UpgradeHomeHandoffPolicy {
    const val CONTENT_FADE_MS = 160
    const val SCRIM_FADE_MS = 200
    const val HOME_SETTLE_FRAMES = 3

    fun shouldShowOverlay(
        seenUpgrade: Boolean,
        showHome: Boolean,
        finished: Boolean,
    ): Boolean = seenUpgrade && showHome && !finished

    fun shouldAnimate(reduceMotion: Boolean): Boolean = !reduceMotion
}
