package com.xmankevin.lightspot.data.cleanup

/** 清理资讯缓存成功后复位资讯 TAB 筛选（来源+状态+日期）。失败不复位。 */
object HomeFeedFilterResetPolicy {
    const val resetsSources: Boolean = true
    const val resetsStatus: Boolean = true
    const val resetsDate: Boolean = true

    fun shouldResetFilters(cleanupSucceeded: Boolean): Boolean = cleanupSucceeded
}
