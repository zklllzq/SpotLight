package com.xmankevin.lightspot.data.article

/**
 * 已读集合写盘与列表 UI 刷新解耦：转场保护窗内挂起 [readLinks] 触发的列表重组。
 */
object ReadLinksUiUpdateGate {
    fun shouldDeferReadLinksUpdate(uiPerformanceProtected: Boolean): Boolean = uiPerformanceProtected
}
