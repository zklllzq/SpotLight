package com.xmankevin.lightspot.data.prefs

/** 推理任务列表状态筛选（单选）；持久化在 [InferenceTaskListFilterDataStore]。 */
enum class InferenceTaskListStatusFilter(val label: String) {
    ALL("全部"),
    RUNNING("生成中"),
    BACKGROUND("后台任务"),
    HISTORY("历史任务"),
    QUEUED("排队中"),
    PENDING_RETRY("待重试"),
}
