package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem

private val HeapLabelCompactRegex = Regex("[\\s|｜`*#•·,，、。；;:：！!？?“”\"'()（）\\[\\]【】/-]+")

private val GenericHeapRemainder = setOf(
    "动态", "发布", "新品", "消息", "快讯", "汇总", "盘点", "最新", "资讯", "新闻",
)

/**
 * 互斥品牌族：只用于「这篇资讯能不能进这个堆」的主体锁。
 * 产品名（iPhone / Mate XT）归入公司族，避免 iPhone 被塞进华为组。
 */
private val InboxTriageBrandFamilies: List<Pair<String, List<String>>> = listOf(
    "huawei" to listOf("HarmonyOS", "HUAWEI", "Huawei", "Mate XT", "MateXT", "华为", "鸿蒙", "问界", "余承东"),
    "apple" to listOf("Vision Pro", "iPhone", "iPad", "MacBook", "AirPods", "Apple", "Siri", "苹果", "库克"),
    "xiaomi" to listOf("Xiaomi", "Redmi", "小米", "红米"),
    "samsung" to listOf("Samsung", "Galaxy", "三星"),
    "google" to listOf("Google", "Pixel", "谷歌"),
    "microsoft" to listOf("Microsoft", "微软"),
    "oppo" to listOf("OnePlus", "OPPO", "一加"),
    "vivo" to listOf("iQOO", "vivo"),
    "honor" to listOf("荣耀"),
    "tesla" to listOf("Tesla", "特斯拉"),
    "intel" to listOf("Intel", "英特尔"),
    "nvidia" to listOf("NVIDIA", "Nvidia", "英伟达"),
    "amd" to listOf("AMD"),
    "qualcomm" to listOf("Qualcomm", "Snapdragon", "高通", "骁龙"),
    "byd" to listOf("比亚迪"),
)

private val InboxTriageCompanyTokensCompact: List<String> = listOf(
    "harmonyos", "huawei", "xiaomi", "samsung", "google", "microsoft", "qualcomm",
    "oneplus", "nvidia", "tesla", "intel", "apple", "oppo", "vivo", "amd",
    "华为", "鸿蒙", "苹果", "小米", "三星", "谷歌", "微软", "荣耀", "高通",
    "英特尔", "英伟达", "特斯拉", "比亚迪", "问界",
).sortedByDescending { it.length }

internal fun compactInboxTriageHeapLabel(raw: String): String =
    raw.trim().lowercase().replace(HeapLabelCompactRegex, "")

internal fun inboxTriageCompactLcpLength(a: String, b: String): Int {
    val n = minOf(a.length, b.length)
    var i = 0
    while (i < n && a[i] == b[i]) i++
    return i
}

internal fun inboxTriageDistinctiveHeapRemainder(title: String): String {
    var s = compactInboxTriageHeapLabel(title)
    var changed = true
    while (changed && s.isNotEmpty()) {
        changed = false
        for (token in InboxTriageCompanyTokensCompact) {
            if (s == token) {
                s = ""
                changed = true
                break
            }
            if (s.startsWith(token) && s.length > token.length) {
                s = s.removePrefix(token)
                changed = true
                break
            }
            if (s.endsWith(token) && s.length > token.length) {
                s = s.removeSuffix(token)
                changed = true
                break
            }
        }
    }
    return s
}

internal fun inboxTriageIsBrandOnlyCompact(compact: String): Boolean {
    if (compact.isEmpty()) return true
    return inboxTriageDistinctiveHeapRemainder(compact).isEmpty()
}

internal fun inboxTriagePrimaryBrandKey(text: String): String? {
    data class Hit(val key: String, val index: Int, val tokenLen: Int)
    val hits = ArrayList<Hit>(4)
    for ((key, tokens) in InboxTriageBrandFamilies) {
        var bestIdx = Int.MAX_VALUE
        var bestLen = 0
        for (token in tokens) {
            val idx = text.indexOf(token, ignoreCase = true)
            if (idx < 0) continue
            if (idx < bestIdx || (idx == bestIdx && token.length > bestLen)) {
                bestIdx = idx
                bestLen = token.length
            }
        }
        if (bestIdx != Int.MAX_VALUE) hits.add(Hit(key, bestIdx, bestLen))
    }
    if (hits.isEmpty()) return null
    return hits.minWith(compareBy<Hit> { it.index }.thenByDescending { it.tokenLen }).key
}

internal fun inboxTriageHeapConflictsWithItem(item: FeedItem, heapTitle: String): Boolean {
    val itemBrand = inboxTriagePrimaryBrandKey(item.title) ?: return false
    val heapBrand = inboxTriagePrimaryBrandKey(heapTitle) ?: return false
    return itemBrand != heapBrand
}

/** 同一轮装配里复用 compact / 品牌 / remainder，避免编目比对把正则跑几十万次。 */
internal class InboxTriageHeapFitCache {
    private val compact = HashMap<String, String>()
    private val remainder = HashMap<String, String>()
    private val brand = HashMap<String, String?>()

    fun compact(text: String): String = compact.getOrPut(text) { compactInboxTriageHeapLabel(text) }

    fun remainder(title: String): String = remainder.getOrPut(title) { inboxTriageDistinctiveHeapRemainder(title) }

    fun brand(text: String): String? = brand.getOrPut(text) { inboxTriagePrimaryBrandKey(text) }
}

internal fun inboxTriageHeapTitlesBrandConflict(leftTitle: String, rightTitle: String): Boolean {
    val left = inboxTriagePrimaryBrandKey(leftTitle) ?: return false
    val right = inboxTriagePrimaryBrandKey(rightTitle) ?: return false
    return left != right
}

/**
 * 篇目是否真属于这个堆名：标题对得上专名，且品牌不打架。
 * 禁止用摘要里的竞品词、禁止用「华为」这种公司名单独把异品牌吸进来。
 */
internal fun inboxTriageItemFitsHeapTitle(
    item: FeedItem,
    heapTitle: String,
    cache: InboxTriageHeapFitCache? = null,
): Boolean {
    val topic = heapTitle.trim()
    if (topic.length < 4 || item.link.isBlank() || item.title.isBlank()) return false
    val itemBrand = cache?.brand(item.title) ?: inboxTriagePrimaryBrandKey(item.title)
    val heapBrand = cache?.brand(topic) ?: inboxTriagePrimaryBrandKey(topic)
    if (itemBrand != null && heapBrand != null && itemBrand != heapBrand) return false
    if (item.title.contains(topic, ignoreCase = true)) return true
    val compactTopic = cache?.compact(topic) ?: compactInboxTriageHeapLabel(topic)
    val compactTitle = cache?.compact(item.title) ?: compactInboxTriageHeapLabel(item.title)
    if (compactTopic.length >= 4 && compactTitle.contains(compactTopic)) return true
    val remainder = cache?.remainder(topic) ?: inboxTriageDistinctiveHeapRemainder(topic)
    if (remainder.length < 3) return false
    if (remainder in GenericHeapRemainder) return false
    if (item.title.contains(remainder, ignoreCase = true)) return true
    return compactTitle.contains(remainder)
}

private val InboxTriageBrandSurfaceTokens: List<String> =
    InboxTriageBrandFamilies
        .asSequence()
        .flatMap { (_, tokens) -> tokens.asSequence() }
        .distinct()
        .sortedByDescending { it.length }
        .toList()

/** 标题里出现的分流品牌词，长词优先，短词被已收录的长词包住就不再单列。 */
internal fun inboxTriageBrandTokensInText(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val found = ArrayList<String>(4)
    val keptCompact = ArrayList<String>(4)
    for (token in InboxTriageBrandSurfaceTokens) {
        if (token.length < 2 || !text.contains(token, ignoreCase = true)) continue
        val key = compactInboxTriageHeapLabel(token)
        if (key.length < 2) continue
        if (keptCompact.any { it.contains(key) }) continue
        keptCompact.add(key)
        found.add(token)
    }
    return found
}

internal fun inboxTriageIsGenericHeapWord(token: String): Boolean {
    val compact = compactInboxTriageHeapLabel(token)
    return compact.isEmpty() || compact in GenericHeapRemainder
}
