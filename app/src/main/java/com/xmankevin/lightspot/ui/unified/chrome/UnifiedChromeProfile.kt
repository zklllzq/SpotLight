package com.xmankevin.lightspot.ui.unified.chrome
/**
 * 玻璃 chrome 采样策略（v14803 tint-only profiles）。
 *
 * **非**按压期 tint-only 降级（mem-076）：[PodcastTransport] / [DenseTag] 在静止与按压态均不 live blur 采样，
 * 仍保留 scrim token、[UnifiedInteractiveChrome] 形变/光晕。
 */
enum class UnifiedChromeProfile {
    /** 默认：液态玻璃开启时 live blur 采样。 */
    Default,
    /** 播客卡片/全页传输副钮（主播放 solid 除外）。 */
    PodcastTransport,
    /** 关注主题 / 标签面板 Large 可选中标签。 */
    DenseTag,
}

/** true = 允许 [UnifiedChromeGlassBackground] live blur / layerBackdrop 采样。 */
fun UnifiedChromeProfile.usesLiveBlurSampling(): Boolean = when (this) {
    UnifiedChromeProfile.Default -> true
    UnifiedChromeProfile.PodcastTransport,
    UnifiedChromeProfile.DenseTag,
    -> false
}
