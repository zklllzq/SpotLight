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

/** 扩词检索串：原句加上通过门的扩展词，供二次向量检索。 */
internal fun buildAiSearchRetrievalQuery(query: String, terms: Collection<String>): String {
    val extra = terms.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)
    return (listOf(query.trim()) + extra).filter { it.isNotBlank() }.distinct().joinToString(" ")
}

/**
 * 相关度与检索用的区分词：原句关键词，加上这次模型扩出来的词。
 * 不靠内建别名表，也不按某个具体说法写死黑名单。
 */
internal fun searchDistinctiveAnchorTerms(query: String): Set<String> =
    extractSearchQueryKeywords(query)
        .map { normalizeSearchTextForMatching(it) }
        .filter { it.length >= 2 && it !in SEARCH_FUNCTION_WORDS }
        .toSet()

internal fun searchTitleHitsDistinctiveAnchor(itemTitle: String, anchors: Set<String>): Boolean {
    if (anchors.isEmpty()) return false
    val title = normalizeSearchTextForMatching(itemTitle)
    return anchors.any { anchor -> anchor.isNotBlank() && title.contains(anchor) }
}

internal fun searchRelevanceAnchorTerms(query: String, expansionTerms: Collection<String> = emptySet()): Set<String> {
    val extra = expansionTerms.map { normalizeSearchTextForMatching(it) }
        .filter { it.length >= 2 && it !in SEARCH_FUNCTION_WORDS }
    return searchDistinctiveAnchorTerms(query) + extra
}

internal fun searchRetrievalAnchorTerms(query: String, expansionTerms: Collection<String> = emptySet()): List<String> =
    searchRelevanceAnchorTerms(query, expansionTerms).toList()

/** 模型扩词输出：按行和常见分隔符拆开，避免整句被长度门丢掉。 */
internal fun parseQueryExpansionTerms(text: String): List<String> =
    text.split(Regex("[\\n\\r,，、;；|/]+"))
        .map { token ->
            token.trim().trimStart { ch -> ch.isDigit() || ch == '.' || ch == ')' || ch == '、' || ch == '-' }
                .trim()
        }
        .filter { it.isNotBlank() }
        .distinct()
        .take(30)

private val SEARCH_FUNCTION_WORDS = setOf(
    "的", "了", "是", "在", "有", "和", "与", "及", "或", "等",
)

/**
 * 扩词收词：只做长度和明显垃圾过滤。
 * 模型按当前搜索词给出的说法都收下，不要求命中内建别名表，也不按字面重合卡掉无重合的实体名。
 */
internal fun passesQueryExpansionTermGate(query: String, term: String): Boolean {
    val t = term.trim()
    if (t.length < 2 || t.length > 48) return false
    if (t.all { ch -> ch == t[0] } && t.length >= 4) return false
    if (normalizeSearchTextForMatching(t) in SEARCH_FUNCTION_WORDS) return false
    return query.trim().isNotEmpty()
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
