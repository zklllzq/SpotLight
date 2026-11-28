package com.xmankevin.lightspot.data.insight.anomaly

/**
 * 异常组联网检索词：只用证据资讯标题里能当话题的词。
 * 组标题「本批出现结论反转信号」太宽，会搜到不相关的行情和仓库记录。
 */
object AnomalySearchQueryPolicy {
    fun fromEvidenceTitles(titles: List<String>): String {
        val bag = LinkedHashSet<String>()
        for (title in titles) {
            for (token in SurgeTopicTokenPolicy.tokensInTitle(title)) {
                if (bag.size >= 6) break
                bag.add(token)
            }
            if (bag.size >= 6) break
        }
        if (bag.isNotEmpty()) return bag.joinToString(" ")
        val fallback = titles.firstNotNullOfOrNull { title ->
            AnomalyEvidenceTextPolicy.displayTitle(title)
        }
        return fallback?.take(32).orEmpty()
    }
}
