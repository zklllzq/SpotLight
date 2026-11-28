package com.xmankevin.lightspot.ui.unified.fade
/**
 * 纵向滚动渐隐显隐条件（ScrollState / LazyListState 共用纯逻辑，供单元测试）。
 * 规则：仅溢出可滚动时显示对应侧渐隐；未溢出不显示。
 */
object VerticalScrollFadeLogic {
    fun scrollStateCanShowTopFade(scrollValue: Int): Boolean = scrollValue > 0

    fun scrollStateCanShowBottomFade(scrollValue: Int, maxScroll: Int): Boolean =
        maxScroll > 0 && scrollValue < maxScroll

    /**
     * 测高已确认溢出时：若 layout 尚未写出 [maxScroll]（仍为 0），仍显示下渐隐；
     * 一旦 [maxScroll] > 0 则回落标准规则（滚到底隐藏）。
     */
    fun scrollStateCanShowBottomFade(
        scrollValue: Int,
        maxScroll: Int,
        contentOverflows: Boolean,
    ): Boolean =
        if (maxScroll > 0) {
            scrollStateCanShowBottomFade(scrollValue, maxScroll)
        } else {
            contentOverflows
        }

    fun lazyListCanShowTopFade(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int): Boolean =
        firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

    /** [canScrollForward] 来自 LazyListState.canScrollForward（或等价布局计算）。 */
    fun lazyListCanShowBottomFade(canScrollForward: Boolean): Boolean = canScrollForward
}
