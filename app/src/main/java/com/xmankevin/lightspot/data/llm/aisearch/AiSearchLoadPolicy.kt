package com.xmankevin.lightspot.data.llm.aisearch

/**
 * 主动搜索加载豁免：不看安静窗 / 界面保护窗 / 自身前台忙（mem-101）。
 * 预热、预计算仍走原门控。
 */
fun shouldDeferEmbeddingLoad(
    interactiveUserSearch: Boolean,
    quietGateDefer: Boolean,
    uiPerformanceProtected: Boolean,
    foregroundOnDeviceBusy: Boolean,
): Boolean {
    if (interactiveUserSearch) return false
    return quietGateDefer || uiPerformanceProtected || foregroundOnDeviceBusy
}
