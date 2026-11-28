package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.search.partitionCloudSemanticCandidates
import com.xmankevin.lightspot.util.time.parsePubDateForLabel

/**
 * AI 搜索候选集的关键词命中 / 实体加分 / RRF 融合规则：云侧候选分层与端侧向量子集轻量重排共用。
 * 需要条目归一化全文时经 [normalizedItemText] 注入（由 FeedRepository 提供），本文件不持有仓库引用。
 */

/** 标题或描述是否命中 query 关键词或别名词；空格与英文大小写模糊化。 */
internal fun searchItemMatchesQueryOrSynonyms(item: FeedItem, keywords: List<String>, synonymSet: Set<String>): Boolean {
    val normTitle = normalizeSearchTextForMatching(item.title)
    val normDesc = normalizeSearchTextForMatching(item.description)
    for (s in synonymSet) {
        if (s.isBlank()) continue
        val normS = normalizeSearchTextForMatching(s)
        if (normTitle.contains(normS) || normDesc.contains(normS)) return true
    }
    return false
}

/** 简单关键词权重：标题/描述中命中 synonym 的个数，用于候选排序。 */
internal fun searchKeywordMatchCount(item: FeedItem, synonymSet: Set<String>): Int {
    val normTitle = normalizeSearchTextForMatching(item.title)
    val normDesc = normalizeSearchTextForMatching(item.description)
    var count = 0
    for (s in synonymSet) {
        if (s.isBlank()) continue
        val normS = normalizeSearchTextForMatching(s)
        if (normTitle.contains(normS)) count++
        if (normDesc.contains(normS)) count++
    }
    return count
}

/**
 * 云侧候选分层构建：关键词强召回 + 简单 TF/关键词权重排序；layer2 与 layer1 同一匹配标准；
 * 「最近资讯」仅纳入同样通过字面/同义匹配的条目，避免松散关键词召回污染 DeepSeek 排序。
 * @param maxTotal 总候选上限（如 50），避免 prompt 过长。
 */
internal fun buildSearchCandidatesForCloud(
    query: String,
    rawKeywordResults: List<FeedItem>,
    recent: List<FeedItem>,
    maxTotal: Int = 50
): List<FeedItem> {
    val keywords = expandSearchQueryKeywords(query)
    val synonymSet = searchQuerySynonyms(keywords)
    val n1 = 20
    val fromRecent = 20
    val matched = rawKeywordResults
        .filter { searchItemMatchesQueryOrSynonyms(it, keywords, synonymSet) }
        .sortedWith(
            compareByDescending<FeedItem> { searchKeywordMatchCount(it, synonymSet) }
                .thenByDescending { parsePubDateForLabel(it.pubDate) }
        )
    return partitionCloudSemanticCandidates(
        keywordMatchedSorted = matched,
        recentCandidates = recent,
        n1 = n1,
        recentCap = fromRecent,
        maxTotal = maxTotal,
        includeRecentItem = { searchItemMatchesQueryOrSynonyms(it, keywords, synonymSet) },
    )
}

/** RRF 常数 k，与 SEMANTIC_SEARCH_TOP_K 一致，用于关键词与向量结果融合。 */
internal fun searchRrfScore(rank: Int, k: Int = SEMANTIC_SEARCH_TOP_K): Double = 1.0 / (k + rank)

/**
 * 泛化词：仅命中这些词不足以参与 RRF，避免「Google最新动态」被「某公司最新动态」等弱相关文章稀释语义。
 */
private val RRF_GENERIC_WORDS = setOf("最新", "动态", "发布", "等", "的", "了", "是", "在", "有", "和", "与", "及", "或")

/** 核心实体词（品牌/公司名等）归一化形式：标题命中时给予额外大额加分，使强相关条目前排。 */
private val CORE_ENTITY_NORMALIZED = setOf(
    "google", "谷歌", "apple", "苹果", "华为", "huawei", "小米", "xiaomi", "oppo", "欧珀",
    "tesla", "特斯拉", "nvidia", "英伟达", "microsoft", "微软", "amazon", "亚马逊", "openai", "chatgpt",
    "mwc", "世界移动通信大会", "阿里", "阿里巴巴", "alibaba", "腾讯", "tencent", "百度", "baidu", "字节", "字节跳动", "抖音", "京东", "jd",
    "小鹏", "小鹏汽车", "xpeng", "比亚迪", "byd", "蔚来", "nio", "理想", "理想汽车", "li auto"
)

/**
 * 是否命中至少一个「实体」同义词（非泛化词），用于收紧 RRF 关键词准入。
 * 若去掉泛化词后无任何实体词，返回 false，避免「仅动态/发布」类 query 对全部候选放行导致弱相关条目涌入 RRF。
 */
internal fun searchHasEntityMatch(item: FeedItem, synonymSet: Set<String>, normalizedItemText: (FeedItem) -> String): Boolean {
    val entitySynonyms = synonymSet.filter { it.isNotBlank() && normalizeSearchTextForMatching(it) !in RRF_GENERIC_WORDS }
    if (entitySynonyms.isEmpty()) return false
    val normText = normalizeSearchTextForMatching(normalizedItemText(item))
    return entitySynonyms.any { s ->
        val normS = normalizeSearchTextForMatching(s)
        normText.contains(normS)
    }
}

/** RRF 中关键词结果上限，避免弱相关关键词稀释语义排序。 */
private val RRF_KEYWORD_TOP_N = 30

/** 向量结果在 RRF 中的权重倍数，提高语义主导地位。 */
private val RRF_VECTOR_WEIGHT = 2.0

/**
 * 关键词与向量结果做 RRF 融合，返回按融合分排序的 (link, score) 列表。
 * 向量结果权重 [RRF_VECTOR_WEIGHT] 倍，以语义为主导；关键词仅作辅助。
 */
internal fun mergeSearchKeywordAndVectorByRrfWithScores(
    vectorIds: List<String>,
    keywordOrderedLinks: List<String>,
    rrfK: Int = SEMANTIC_SEARCH_TOP_K
): List<Pair<String, Double>> {
    val scores = mutableMapOf<String, Double>()
    vectorIds.forEachIndexed { idx, link ->
        scores[link] = (scores[link] ?: 0.0) + RRF_VECTOR_WEIGHT * searchRrfScore(idx, rrfK)
    }
    keywordOrderedLinks.forEachIndexed { idx, link ->
        scores[link] = (scores[link] ?: 0.0) + searchRrfScore(idx, rrfK)
    }
    return (vectorIds + keywordOrderedLinks).distinct().map { it to (scores[it] ?: 0.0) }.sortedByDescending { it.second }
}

/** 轻量规则：标题/描述命中 query/同义词时加分；实体在标题时额外加分；核心实体（品牌名）在标题时再加大额加分，使强相关条目前排。 */
internal fun searchTitleHitBoost(
    item: FeedItem,
    keywords: List<String>,
    synonymSet: Set<String>,
    normalizedItemText: (FeedItem) -> String,
): Float {
    val base = if (searchItemMatchesQueryOrSynonyms(item, keywords, synonymSet)) 0.35f else 0f
    val entityInTitle = searchHasEntityInTitle(item, synonymSet)
    val entityInBodyOnly = !entityInTitle && searchHasEntityMatch(item, synonymSet, normalizedItemText)
    val coreInTitle = searchHasCoreEntityInTitle(item, synonymSet)
    return base +
        (if (entityInTitle) 0.5f else 0f) +
        (if (entityInBodyOnly) 0.3f else 0f) +
        (if (coreInTitle) 0.7f else 0f)
}

/** 标题中是否包含查询相关的核心实体（品牌/公司名），用于强相关条目前排。 */
internal fun searchHasCoreEntityInTitle(item: FeedItem, synonymSet: Set<String>): Boolean {
    val normTitle = normalizeSearchTextForMatching(item.title)
    return synonymSet.any { s ->
        val normS = normalizeSearchTextForMatching(s)
        normS.isNotBlank() && normS in CORE_ENTITY_NORMALIZED && normTitle.contains(normS)
    }
}

/** 标题中是否包含至少一个实体同义词（非泛化词），用于强相关条目前排。 */
internal fun searchHasEntityInTitle(item: FeedItem, synonymSet: Set<String>): Boolean {
    val entitySynonyms = synonymSet.filter { it.isNotBlank() && normalizeSearchTextForMatching(it) !in RRF_GENERIC_WORDS }
    if (entitySynonyms.isEmpty()) return false
    val normTitle = normalizeSearchTextForMatching(item.title)
    return entitySynonyms.any { s -> normTitle.contains(normalizeSearchTextForMatching(s)) }
}

/** 轻量规则：时间最新小幅加分，归一化到 0～0.05 */
internal fun searchTimeBoost(pubDate: Long, minTs: Long, maxTs: Long): Float {
    if (maxTs <= minTs) return 0f
    val normalized = (pubDate - minTs).toFloat() / (maxTs - minTs)
    return normalized.coerceIn(0f, 1f) * 0.05f
}
