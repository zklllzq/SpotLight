package com.xmankevin.lightspot.data.article.video

/**
 * 正文视频块与 [mediaDecodeAllowed] 的契约（对齐正文图 Cached / 已挂 chrome 不停画）。
 *
 * [mediaDecodeAllowed] 为 false 时（进页错峰尚未放行）：只禁止**新** fetch / 新 prepare。
 * 已经挂上的封面不得拆成占位；进视口时若已有 poster / YouTube hqdefault 等现成 URL，
 * 也须立刻挂封面，不得等滑动停下（Lazy 回收后 coverChromeAlreadyMounted 会重置）。
 *
 * 列表滑动本身不再把 [mediaDecodeAllowed] 置 false（见 ArticleBlockList）；滑动期拆封面
 * 仍由本政策与 [coverChromeAlreadyMounted] 兜底。
 */
internal fun shouldKeepArticleVideoCoverChrome(
    frameDeferDone: Boolean,
    mediaDecodeAllowed: Boolean,
    coverChromeAlreadyMounted: Boolean,
    hasReadyCoverUrl: Boolean = false,
): Boolean {
    if (!frameDeferDone) return false
    if (coverChromeAlreadyMounted) return true
    if (hasReadyCoverUrl) return true
    return mediaDecodeAllowed
}

/** 首挂之后才允许跑 provider 封面探测；滑动中途不得因本开关取消已有封面。 */
internal fun shouldFetchArticleVideoCover(
    frameDeferDone: Boolean,
    mediaDecodeAllowed: Boolean,
): Boolean = frameDeferDone && mediaDecodeAllowed
