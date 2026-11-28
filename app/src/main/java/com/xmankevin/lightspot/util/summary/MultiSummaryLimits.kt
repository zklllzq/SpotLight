package com.xmankevin.lightspot.util.summary
/** 多文摘要（每日 / 7 天 / 收藏）统一的 prompt 篇幅建议；展示层不截断超出部分。 */
object MultiSummaryLimits {
    const val PROMPT_CHAR_SOFT_LIMIT = 500

    const val PROMPT_CHAR_INSTRUCTION =
        "500字以内；此为对模型的篇幅建议，可略超出，务必内容完整、有自然收尾，不得半途截断。"
}
