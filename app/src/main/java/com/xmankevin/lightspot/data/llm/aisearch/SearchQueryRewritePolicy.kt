package com.xmankevin.lightspot.data.llm.aisearch

/**
 * AI 搜索的 query 归一化与改写策略：分词、短 query 补词、内建别名词表。
 * 纯函数，无 IO；被 [SearchCoordinator] 与 [SearchCandidateRankingRules.kt] 共用。
 */

private val searchNormalizeRegex = Regex("[\\s\\p{P}_]+")
private val searchTokenSplitRegex = Regex("[\\s,，、。；：]+")

internal fun normalizeSearchTextForMatching(s: String): String =
    s.trim().lowercase().replace(searchNormalizeRegex, "")

/** query 按空白 / 中英标点切词后去空去重（用于全词匹配）。 */
internal fun splitSearchQueryTokens(query: String): List<String> =
    query.split(searchTokenSplitRegex).map { it.trim() }.filter { it.isNotBlank() }.distinct()

/** 从 query 抽取关键词（简单分词 + 去空），用于候选分层与首屏向量化优先。 */
internal fun extractSearchQueryKeywords(query: String): List<String> {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return emptyList()
    return trimmed.split(Regex("[\\s,，、。；：]+")).map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

/**
 * 扩展关键词：在 [extractSearchQueryKeywords] 基础上，对短 query 做简单改写/补词，参与 keyword 召回与 orderedForFirstBatch。
 * 例如「苹果新品」→ 保留原词并加入「发布」「发布会」等，提升召回。
 */
internal fun expandSearchQueryKeywords(query: String): List<String> {
    val base = extractSearchQueryKeywords(query)
    if (base.isEmpty()) return base
    val trimmed = query.trim()
    val isShort = trimmed.length in 2..25 || base.size <= 3
    if (!isShort) return base
    val extra = mutableListOf<String>()
    val norm = normalizeSearchTextForMatching(trimmed)
    if (norm.contains("新品") || norm.contains("发布")) {
        extra.add("发布")
        extra.add("发布会")
    }
    if (norm.contains("苹果") || norm.contains("apple")) {
        extra.add("苹果")
        extra.add("Apple")
    }
    if (norm.contains("汽车") || norm.contains("车")) {
        extra.add("汽车")
    }
    if (norm.contains("产品")) {
        extra.add("新品")
        extra.add("发布")
    }
    if (norm.contains("google") || norm.contains("谷歌")) {
        extra.add("Google")
        extra.add("谷歌")
    }
    if (norm.contains("oppo")) {
        extra.add("OPPO")
        extra.add("欧珀")
    }
    if (norm.contains("mwc")) {
        extra.add("MWC")
        extra.add("世界移动通信大会")
    }
    return (base + extra).distinct()
}

/** 别名词表：query 中可能出现的主体 → 扩展词，用于强召回与模糊语义。数据源为内建词表，可后续扩展为 DataStore 或本地文件。 */
internal fun searchQuerySynonyms(keywords: List<String>): Set<String> {
    val out = mutableSetOf<String>()
    for (k in keywords) {
        out.add(k)
        when (k) {
            "小鹏" -> { out.add("小鹏汽车"); out.add("XPeng") }
            "XPeng" -> { out.add("小鹏"); out.add("小鹏汽车") }
            "小鹏汽车" -> { out.add("小鹏"); out.add("XPeng") }
            "苹果" -> { out.add("苹果公司"); out.add("Apple"); out.add("苹果新品"); out.add("苹果发布") }
            "苹果公司" -> { out.add("苹果"); out.add("苹果新品"); out.add("苹果发布") }
            "Apple" -> { out.add("苹果"); out.add("苹果新品"); out.add("苹果发布") }
            "新品" -> { out.add("新品发布"); out.add("发布会"); out.add("新品发布会") }
            "发布" -> { out.add("发布会"); out.add("新品发布"); out.add("新品发布会") }
            "华为" -> { out.add("华为技术"); out.add("Huawei") }
            "小米" -> { out.add("小米科技"); out.add("Xiaomi") }
            "特斯拉" -> { out.add("Tesla") }
            "Tesla" -> { out.add("特斯拉") }
            "比亚迪" -> { out.add("BYD"); out.add("比亚迪汽车") }
            "BYD" -> { out.add("比亚迪"); out.add("比亚迪汽车") }
            "蔚来" -> { out.add("NIO"); out.add("蔚来汽车") }
            "NIO" -> { out.add("蔚来"); out.add("蔚来汽车") }
            "理想" -> { out.add("理想汽车"); out.add("Li Auto") }
            "英伟达" -> { out.add("NVIDIA"); out.add("Nvidia") }
            "NVIDIA", "Nvidia" -> { out.add("英伟达") }
            "微软" -> { out.add("Microsoft") }
            "Microsoft" -> { out.add("微软") }
            "谷歌" -> { out.add("Google") }
            "Google" -> { out.add("谷歌") }
            "亚马逊" -> { out.add("Amazon") }
            "Amazon" -> { out.add("亚马逊") }
            "阿里" -> { out.add("阿里巴巴"); out.add("Alibaba") }
            "阿里巴巴" -> { out.add("阿里"); out.add("Alibaba") }
            "腾讯" -> { out.add("Tencent") }
            "字节" -> { out.add("字节跳动"); out.add("抖音") }
            "抖音" -> { out.add("字节跳动"); out.add("字节") }
            "京东" -> { out.add("JD"); out.add("JD.com") }
            "百度" -> { out.add("Baidu") }
            "OPPO" -> { out.add("欧珀") }
            "欧珀" -> { out.add("OPPO") }
            "MWC" -> { out.add("世界移动通信大会") }
            "世界移动通信大会" -> { out.add("MWC") }
            "OpenAI" -> { out.add("ChatGPT"); out.add("GPT") }
            "ChatGPT" -> { out.add("OpenAI"); out.add("GPT") }
            else -> { }
        }
    }
    return out
}
