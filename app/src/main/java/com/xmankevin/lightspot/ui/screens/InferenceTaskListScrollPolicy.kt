package com.xmankevin.lightspot.ui.screens

/**
 * 推理任务列表在覆盖态下的挂载策略。
 *
 * 已挂载的 LazyColumn 不得卸成空 [androidx.compose.foundation.layout.Box]：
 * - 切走 TAB（[isPaneActive]=false）
 * - 子级 overlay（[settingsChildOverlayActive]）
 * - 全局面板盖住（独立 window；列表仍是页面内容）
 *
 * 横屏子栈 overlay 由 [com.xmankevin.lightspot.ui.unified.chrome.OverlayCompositionFreezeHost]
 * GPU 冻结（不卸树）。竖屏 L3 不冻（退出 blit 会闪滚动）。全局面板不走 FreezeHost、不卸树。
 */
internal fun shouldUnmountInferenceTaskList(
    isPaneActive: Boolean,
    settingsChildOverlayActive: Boolean,
    globalPanelCoversList: Boolean,
): Boolean {
    if (!isPaneActive) return false
    if (settingsChildOverlayActive) return false
    if (globalPanelCoversList) return false
    return false
}
