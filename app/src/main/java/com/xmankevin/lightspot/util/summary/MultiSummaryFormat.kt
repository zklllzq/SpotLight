package com.xmankevin.lightspot.util.summary
/**
 * 每日简报 / 7 天档案等多篇合并摘要的展示后处理：与云端 [com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner] 提示词结构对齐，统一空行与首尾空白。
 */
object MultiSummaryFormat {

    fun normalize(text: String): String {
        return text.trim().replace(Regex("\n{3,}"), "\n\n")
    }
}
