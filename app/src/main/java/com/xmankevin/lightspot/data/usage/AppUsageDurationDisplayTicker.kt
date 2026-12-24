package com.xmankevin.lightspot.data.usage

/**
 * 书房副标题展示节奏：页不可见不刷新；可见时每分钟跳一次；切回立刻显示当前时长。
 */
class AppUsageDurationDisplayPolicy {
    var didRefreshOnLastSample: Boolean = false
        private set
    private var displayedText: String = formatUsageDuration(0L)
    private var lastRefreshMs: Long = 0L
    private var hasShown: Boolean = false
    private var wasVisible: Boolean = false

    fun onSample(studyVisible: Boolean, durationMs: Long, nowMs: Long): String {
        if (!studyVisible) {
            wasVisible = false
            didRefreshOnLastSample = false
            return displayedText
        }
        val returning = !wasVisible
        wasVisible = true
        val shouldRefresh = !hasShown || returning || nowMs - lastRefreshMs >= 60_000L
        if (shouldRefresh) {
            displayedText = formatUsageDuration(durationMs)
            lastRefreshMs = nowMs
            hasShown = true
            didRefreshOnLastSample = true
        } else {
            didRefreshOnLastSample = false
        }
        return displayedText
    }
}
