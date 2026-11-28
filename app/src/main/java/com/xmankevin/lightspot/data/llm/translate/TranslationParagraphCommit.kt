package com.xmankevin.lightspot.data.llm.translate
/**
 * 段级提交：过了就留下，不过标失败并继续。
 * 展示正文里失败段回填原文，避免篇结构塌掉；禁止用坏段冒充成功。
 */
object TranslationParagraphCommit {
    /**
     * 提交侧判定与生成侧重试判定共用 [OnDeviceTranslateUnitGate]；
     * 空白段结构保留（落下原文），不算失败格。
     */
    fun isCommitted(source: String, dest: String, isHtml: Boolean): Boolean =
        OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml).committed

    fun committedCount(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
    ): Int {
        if (sourceUnits.isEmpty()) return 0
        return sourceUnits.indices.count { i ->
            isCommitted(sourceUnits[i], destUnits.getOrElse(i) { "" }, isHtml)
        }
    }

    fun failedIndices(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
    ): List<Int> {
        if (sourceUnits.size != destUnits.size) return sourceUnits.indices.toList()
        return sourceUnits.indices.filter { i ->
            !isCommitted(sourceUnits[i], destUnits[i], isHtml)
        }
    }

    fun assembleDisplayBody(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
        joinWith: String,
    ): String {
        if (sourceUnits.isEmpty()) return destUnits.joinToString(joinWith)
        val parts = sourceUnits.indices.map { i ->
            val src = sourceUnits[i]
            val dst = destUnits.getOrElse(i) { "" }
            if (isCommitted(src, dst, isHtml)) dst else src
        }
        return parts.joinToString(joinWith)
    }

    fun shouldRefuseArticleSuccess(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
    ): Boolean = committedCount(sourceUnits, destUnits, isHtml) == 0

    fun isPartialSuccess(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
    ): Boolean {
        val committed = committedCount(sourceUnits, destUnits, isHtml)
        val failed = failedIndices(sourceUnits, destUnits, isHtml).size
        return committed > 0 && failed > 0
    }

    fun toOutcome(
        title: String,
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
        joinWith: String,
    ): OnDeviceTranslateOutcome? {
        val committed = committedCount(sourceUnits, destUnits, isHtml)
        if (committed == 0) return null
        val failed = failedIndices(sourceUnits, destUnits, isHtml).size
        return OnDeviceTranslateOutcome(
            title = title,
            body = assembleDisplayBody(sourceUnits, destUnits, isHtml, joinWith),
            partialSuccess = failed > 0,
            committedUnitCount = committed,
            failedUnitCount = failed,
            isHtml = isHtml,
        )
    }
}
