package com.xmankevin.lightspot.data.llm.inboxtriage
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.triage.InboxTriageNotInterestedAffinity
import com.xmankevin.lightspot.data.insight.triage.buildNotInterestedAffinityPromptAppendix
import com.xmankevin.lightspot.data.model.FeedItem

/** 端侧分流批大小（prefill 与超时压力与批次大致线性相关；较小批次利于稳定输出可解析行）。 */
internal const val ONDEVICE_INBOX_TRIAGE_BATCH_SIZE = 24

/** 端侧稍后阅读同次/独立重排单批上限；超过则分批第二遍排序再按批序拼接。 */
internal const val READ_LATER_TRIAGE_BATCH_SIZE = 24

/** 端侧稍后阅读第二遍排序批次数（少于 2 条不触发）。 */
internal fun readLaterOnDeviceBatchCount(itemCount: Int): Int {
    if (itemCount < 2) return 0
    return (itemCount + READ_LATER_TRIAGE_BATCH_SIZE - 1) / READ_LATER_TRIAGE_BATCH_SIZE
}

/**
 * 分流同次稍后阅读顺序推理：存储中待整理条目 + 本轮新归入 LATER 的条目（按 link 去重，本轮 LATER 覆盖同 link 旧数据）。
 */
internal fun mergeReadLaterFeedItemsForTriageOrderPass(
    pendingFromStore: List<FeedItem>,
    laterFromThisRun: List<FeedItem>,
): List<FeedItem> {
    val byLink = linkedMapOf<String, FeedItem>()
    for (item in pendingFromStore) byLink[item.link] = item
    for (item in laterFromThisRun) byLink[item.link] = item
    return byLink.values.toList()
}

/** 首页/稍后阅读分流任务标题中的稍后读条数（与 [readLaterFeedItemsForUnifiedOrder] 全量一致）。 */
internal fun inboxTriageReadLaterArticleTitleSuffix(readLaterCount: Int, onDevice: Boolean): String? {
    if (readLaterCount < 2) return null
    if (!onDevice) return null
    return "稍后读 $readLaterCount 条（端侧分批）"
}

/** 首页 AI 分流推理卡片标题：本批资讯条数 + 可选稍后读同次整理后缀。 */
internal fun buildInboxTriageArticleTitle(
    feedCount: Int,
    pendingReadLaterCount: Int,
    onDevice: Boolean,
): String {
    val base = "共 $feedCount 条"
    val suffix = inboxTriageReadLaterArticleTitleSuffix(pendingReadLaterCount, onDevice)
    return if (suffix != null) "$base · $suffix" else base
}

/** 端侧分流 prompt 中「不感兴趣」链接条数上限（云侧仍为 200）。 */
internal const val ONDEVICE_NOT_INTERESTED_PROMPT_CAP = 50

/** 端侧分流语义附录余弦下限（高于云侧默认，减少附录体积）。 */
internal const val ONDEVICE_AFFINITY_PROMPT_MIN_COSINE = 0.75f

private val CN_NOW = listOf("现在", "现在读", "立即读", "立即", "马上", "优先", "急读", "优先读")
private val CN_LATER = listOf("稍后", "稍后读", "稍后阅读", "可延后", "晚点读", "待读")
private val CN_SKIP = listOf("跳过", "可跳过", "略过", "不必看", "忽略", "不看", "免读")

private const val PARSE_RAW_HEAD_MAX = 240

/** 去掉首尾常见标点，便于匹配 NOW.、LATER，、全角句号等。 */
internal fun stripEdgePunctuationForTriageToken(s: String): String {
    val edges = """.,;:!?。，、；：！？」』】)'"(（）[]【】·…"""
    var x = s.trim()
    while (x.isNotEmpty() && x.first() in edges) x = x.substring(1).trimStart()
    while (x.isNotEmpty() && x.last() in edges) x = x.substring(0, x.lastIndex).trimEnd()
    return x.trim()
}

/**
 * 单个桶标签（一行一个、或兼容旧 JSON 数组元素）。
 */
internal fun normalizeOnDeviceTriageBucketToken(token: String): String? {
    var t = stripEdgePunctuationForTriageToken(token)
    if (t.isEmpty()) return null
    val u = t.uppercase()
    if (u == "NOW" || u == "LATER" || u == "SKIP") return u
    val c = t.replace(" ", "").replace("　", "")
    return when {
        c in CN_NOW -> "NOW"
        c in CN_LATER -> "LATER"
        c in CN_SKIP -> "SKIP"
        else -> null
    }
}

/** 去掉行首枚举前缀，如 `1. NOW`、`1) LATER`、`（2）SKIP`。 */
internal fun stripEnumerationPrefixFromTriageLine(line: String): String {
    val t = line.trim()
    Regex("""^\(?\d+\)?[\.\)、:：]\s*(.+)$""").find(t)?.let { return it.groupValues[1].trim() }
    Regex("""^（\d+）\s*(.+)$""").find(t)?.let { return it.groupValues[1].trim() }
    Regex("""^\d+\.\s*(.+)$""").find(t)?.let { return it.groupValues[1].trim() }
    return t
}

/**
 * 从一行模型输出中解析桶名（容忍编号前缀、多空格、尾标点）。
 * 单行仅输出桶标签（可含前后噪声）。
 */
internal fun extractBucketFromTriageOutputLine(line: String): String? {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("READLATER_ORDER", ignoreCase = true)) return null
    if (trimmed.startsWith("ANOMALY_ALERT", ignoreCase = true)) return null
    val afterEnum = stripEnumerationPrefixFromTriageLine(trimmed)
    normalizeOnDeviceTriageBucketToken(afterEnum)?.let { return it }
    for (part in afterEnum.split(Regex("\\s+"))) {
        if (part.isNotBlank()) {
            normalizeOnDeviceTriageBucketToken(part)?.let { return it }
        }
    }
    return null
}

/**
 * 从整段 raw 中切出最外层 JSON 数组子串（支持字符串内转义引号）。
 */
internal fun extractBracketJsonArraySubstring(raw: String): String? {
    val t = raw.trim()
    val start = t.indexOf('[')
    if (start < 0) return null
    var depth = 0
    var inString = false
    var escape = false
    for (i in start until t.length) {
        val c = t[i]
        if (escape) {
            escape = false
            continue
        }
        if (inString) {
            when (c) {
                '\\' -> escape = true
                '"' -> inString = false
            }
            continue
        }
        when (c) {
            '"' -> inString = true
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) return t.substring(start, i + 1)
            }
        }
    }
    return null
}

/**
 * 解析严格 JSON 数组：`["NOW","LATER",...]`，长度须恰好为 [expectedLines]。
 */
internal fun parseOnDeviceTriageJsonArray(raw: String, expectedLines: Int): List<String>? {
    if (expectedLines <= 0) return emptyList()
    val slice = extractBracketJsonArraySubstring(raw) ?: return null
    return try {
        val arr = LightSpotJsonEngine.lenient.parseToJsonElement(slice) as? JsonArray ?: return null
        if (arr.size != expectedLines) return null
        val out = ArrayList<String>(expectedLines)
        for (je in arr) {
            val prim = je as? JsonPrimitive ?: return null
            if (!prim.isString) return null
            val str = prim.content
            val b = normalizeOnDeviceTriageBucketToken(str) ?: return null
            out.add(b)
        }
        out
    } catch (_: Exception) {
        null
    }
}

/**
 * 端侧有序极简输出：每行一个桶名，共 [expectedLines] 行；不足或无法解析满行数返回 null（由上层走本批 heuristic）。
 */
internal fun parseOnDeviceOrderedTriageLines(raw: String, expectedLines: Int): List<String>? {
    if (expectedLines <= 0) return emptyList()
    val buckets = mutableListOf<String>()
    for (line in raw.lineSequence()) {
        val ln = line.trim()
        if (ln.isEmpty()) continue
        if (ln.startsWith("READLATER_ORDER", ignoreCase = true)) continue
        if (ln.startsWith("ANOMALY_ALERT", ignoreCase = true)) continue
        val b = extractBucketFromTriageOutputLine(ln) ?: continue
        buckets.add(b)
        if (buckets.size >= expectedLines) break
    }
    return if (buckets.size == expectedLines) buckets else null
}

/**
 * 优先 JSON 数组，失败则回退逐行解析（兼容旧模型行为）。
 */
internal fun parseOnDeviceInboxTriageModelOutput(raw: String, expectedLines: Int): List<String>? {
    if (expectedLines <= 0) return emptyList()
    parseOnDeviceTriageJsonArray(raw, expectedLines)?.let { return it }
    parseOnDeviceOrderedTriageLines(raw, expectedLines)?.let { return it }
    return null
}

/**
 * 端侧三档：先解析 `索引|类别`（兼容旧堆字段行），再回退旧 JSON/逐行桶名。
 */
internal fun parseOnDeviceInboxTriageAssignments(
    raw: String,
    expectedLines: Int,
): List<InboxTriageAssignment>? {
    if (expectedLines <= 0) return emptyList()
    val byIndex = parseCloudInboxTriageAssignmentsByIndex(raw, expectedLines)
    val heapHits = byIndex.values.count {
        !it.heapId.isNullOrBlank() || !it.heapTitle.isNullOrBlank()
    }
    if (heapHits > 0 && byIndex.isNotEmpty()) {
        return (0 until expectedLines).map { i ->
            byIndex[i] ?: InboxTriageAssignment("LATER")
        }
    }
    if (byIndex.size == expectedLines) {
        return (0 until expectedLines).map { byIndex.getValue(it) }
    }
    parseOnDeviceInboxTriageModelOutput(raw, expectedLines)?.let { buckets ->
        return buckets.map { InboxTriageAssignment(bucket = it) }
    }
    if (byIndex.isNotEmpty()) {
        return (0 until expectedLines).map { i ->
            byIndex[i] ?: InboxTriageAssignment("LATER")
        }
    }
    return null
}

internal fun buildOnDeviceInboxTriageBatchUserPrompt(
    batchItems: List<FeedItem>,
    followBlock: String,
    affinityByLink: Map<String, Float>,
    buildSnippet: (FeedItem) -> String,
    topicCatalog: List<InboxTriageTopicEntry> = emptyList(),
): String {
    val n = batchItems.size
    val appendix = buildNotInterestedAffinityPromptAppendix(
        batchItems,
        affinityByLink,
        ONDEVICE_AFFINITY_PROMPT_MIN_COSINE,
    )
    return buildString {
        if (followBlock.isNotBlank()) {
            appendLine(followBlock)
        }
        append(inboxTriageSharedClassificationAndHeapPreamble(n))
        appendLine("重要：部分来源摘要极短或仅一行。须对每条仍输出一行分类；禁止仅因摘要字数少将大量条目归入 SKIP。")
        appendLine("与「不感兴趣」样本相近且与关注无明显关联时，应标 SKIP（逐条判断）。禁止把本应 SKIP 的一律改成 LATER。")
        appendLine("输入行格式：索引|来源|标题|摘要片段")
        if (appendix.isNotBlank()) {
            append(appendix)
        }
        batchItems.forEachIndexed { index, item ->
            appendLine("$index|${item.source}|${item.title.take(48)}|${buildSnippet(item)}")
        }
        appendLine()
        append(inboxTriageThreeColumnOutputRules(n, topicCatalog))
    }
}

/** 统计逐行模式下一共识别了多少个有效桶（用于观测）。 */
internal fun countParsedBucketsInLineMode(raw: String): Int {
    var n = 0
    for (line in raw.lineSequence()) {
        val ln = line.trim()
        if (ln.isEmpty()) continue
        if (ln.startsWith("READLATER_ORDER", ignoreCase = true)) continue
        if (ln.startsWith("ANOMALY_ALERT", ignoreCase = true)) continue
        if (extractBucketFromTriageOutputLine(ln) != null) n++
    }
    return n
}

/**
 * 解析失败或 JNI garbage 时的观测日志（不含用户正文，仅模型输出头）。
 */
internal fun inboxTriageOnDeviceParseDebugLog(
    batchOneBased: Int,
    totalBatches: Int,
    expectedLines: Int,
    parsePathTried: String,
    rawLen: Int,
    lineModeBucketCount: Int,
    jniGarbage: Boolean,
    rawHead: String,
) {
    val safeHead = rawHead
        .replace('\n', ' ')
        .take(PARSE_RAW_HEAD_MAX)
    android.util.Log.w(
        "inbox_triage_ondevice",
        "parse_fail batch=$batchOneBased/$totalBatches expected=$expectedLines " +
            "path=$parsePathTried raw_len=$rawLen line_buckets=$lineModeBucketCount " +
            "jni_garbage=$jniGarbage raw_head=$safeHead",
    )
}

/**
 * 仅用于观测：JSON 路径是否因长度不匹配等原因失败。
 */
internal fun inboxTriageOnDeviceParsePathHint(raw: String, expectedLines: Int): String {
    val slice = extractBracketJsonArraySubstring(raw)
    if (slice == null) return "lines_only"
    return try {
        val el = LightSpotJsonEngine.lenient.parseToJsonElement(slice)
        if (el !is JsonArray) return "json_not_array"
        val n = el.size
        if (n != expectedLines) "json_len_mismatch(actual=$n)" else "json_ok"
    } catch (_: Exception) {
        "json_parse_error"
    }
}

/**
 * 仅保留附录中「索引 idx」属于 [allowedGlobalIndices] 的行（含标题块），避免整表附录进入单批 prompt。
 */
internal fun filterAffinityAppendixLinesForBatchIndices(appendixFull: String, allowedGlobalIndices: Set<Int>): String {
    if (appendixFull.isBlank() || allowedGlobalIndices.isEmpty()) return ""
    val allLines = appendixFull.lines()
    val idxRegex = Regex("""- 索引\s+(\d+)""")
    val firstIdxLine = allLines.indexOfFirst { idxRegex.containsMatchIn(it) }
    if (firstIdxLine < 0) return ""
    val header = allLines.take(firstIdxLine).joinToString("\n").trimEnd()
    val kept = allLines.drop(firstIdxLine).filter { line ->
        val m = idxRegex.find(line) ?: return@filter false
        m.groupValues[1].toIntOrNull() in allowedGlobalIndices
    }
    if (kept.isEmpty()) return ""
    return buildString {
        if (header.isNotBlank()) appendLine(header)
        kept.forEach { appendLine(it) }
        appendLine()
    }
}

internal fun buildOnDeviceNotInterestedAffinityAppendixForBatch(
    fullCompact: List<FeedItem>,
    batchGlobalIndices: Set<Int>,
    affinityByLink: Map<String, Float>,
    minCosine: Float,
): String {
    val full = buildNotInterestedAffinityPromptAppendix(fullCompact, affinityByLink, minCosine)
    return filterAffinityAppendixLinesForBatchIndices(full, batchGlobalIndices)
}

/**
 * 单批解析失败时的规则分桶；返回 全局下标 → NOW/LATER/SKIP。
 */
internal fun heuristicBucketByGlobalIndexForBatch(
    compact: List<FeedItem>,
    globalIndices: List<Int>,
    followSlice: FollowMatchSlice?,
    notInterestedLinks: Set<String>,
    affinityByLink: Map<String, Float>,
): Map<Int, String> {
    if (globalIndices.isEmpty()) return emptyMap()
    val batchItems = globalIndices.map { compact[it] }
    val hasSignal = followSlice != null && (followSlice.topicFollowCount > 0 || followSlice.tagFollowCount > 0)
    val pairs = batchItems.map { item ->
        val base = followSlice?.let { AiUserProfileConsumer.scoreFollowMatch(item, it) } ?: 0
        val aff = affinityByLink[item.link]
        val penalty = when {
            item.link in notInterestedLinks ->
                InboxTriageNotInterestedAffinity.HEURISTIC_AFFINITY_PENALTY_CAP + 50
            aff != null ->
                (aff * InboxTriageNotInterestedAffinity.HEURISTIC_AFFINITY_PENALTY_WEIGHT).toInt()
                    .coerceAtMost(InboxTriageNotInterestedAffinity.HEURISTIC_AFFINITY_PENALTY_CAP)
            else -> 0
        }
        item to (base - penalty)
    }
    val sortedItems = if (hasSignal && pairs.any { it.second > 0 }) {
        pairs.sortedByDescending { it.second }.map { it.first }
    } else {
        batchItems
    }
    val nowSet = sortedItems.take(5).map { it.link }.toSet()
    val laterSet = sortedItems.drop(5).take(8).map { it.link }.toSet()
    val out = LinkedHashMap<Int, String>()
    globalIndices.forEachIndexed { i, gIdx ->
        val item = batchItems[i]
        val bucket = when {
            item.link in nowSet -> "NOW"
            item.link in laterSet -> "LATER"
            else -> "SKIP"
        }
        out[gIdx] = bucket
    }
    return out
}

internal fun inboxTriageOnDeviceLog(
    batchIndex: Int,
    totalBatches: Int,
    itemsTotal: Int,
    promptLen: Int,
    outcome: String,
    batchHeuristic: Boolean,
    attempt: Int,
) {
    android.util.Log.w(
        "inbox_triage_ondevice",
        "batch=${batchIndex + 1}/$totalBatches items_total=$itemsTotal prompt_len=$promptLen " +
            "outcome=$outcome batch_heuristic=$batchHeuristic attempt=$attempt",
    )
}
