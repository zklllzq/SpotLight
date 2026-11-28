package com.xmankevin.lightspot.cli

/** 正式包藏起的未完成能力行（设置页列表与命令共用这一份）。调试包仍可操作。 */
internal object UnfinishedCapabilityCommandGate {
    val hiddenRowIds = setOf(
        "capability_group:topic_follow",
        "capability_group:research_tracking",
        "capability_group:review_insight",
    )

    /** 能力行命令都用 `id` / `capability` 参数点名行；只拦点名到藏起那几行的调用。 */
    fun applies(argId: String?): Boolean =
        argId?.trim().orEmpty() in hiddenRowIds
}
