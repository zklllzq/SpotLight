package com.xmankevin.lightspot.ui.screens.home

/** 摘要切页高度变化窗内，资讯卡跟随上下位移；滚动期仍用 idle（placement=null）。 */
object SummaryCollapsePlacementPolicy {
    fun shouldFollowSummaryHeightPlacement(recentlySwitchedSummaryPage: Boolean): Boolean =
        recentlySwitchedSummaryPage
}
