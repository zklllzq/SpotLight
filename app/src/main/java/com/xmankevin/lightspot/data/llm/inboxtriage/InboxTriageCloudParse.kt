package com.xmankevin.lightspot.data.llm.inboxtriage
import com.xmankevin.lightspot.data.insight.triage.buildNotInterestedAffinityPromptAppendix
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.CancellationException

/**
 * 云侧 AI 分流单批上限。整批 200+ 条时 V4 Flash 易只吐新闻要点；
 * 云侧用更大一批压墙钟。端侧仍用 [ONDEVICE_INBOX_TRIAGE_BATCH_SIZE] 保输出可解析。
 */
internal const val CLOUD_INBOX_TRIAGE_BATCH_SIZE = 80

/** 云侧分流批 HTTP 最大并行路数（同一次分流任务内）；墙钟≈串行/该值。 */
internal const val CLOUD_INBOX_TRIAGE_PARALLELISM = 5

/** 云端 / 端侧分类共用系统提示（端侧再拼 [LlmTaskRouter.NO_THINK]）。 */
internal const val INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT =
    "你是资讯分流分类器。最终输出只能是多行「索引|类别|堆名」，类别仅 NOW/LATER/SKIP。" +
        "堆名必须是不超过${InboxTriageHeapTitleMaxChars}字的事件短语，先写主体再写发生的事，同一事件必须抄同一堆名。禁止只写一个人名或一个词。" +
        "对不上建议专题且不是多篇同一新事件则第三列留空。禁止给每一条另起堆名。" +
        "同一机型别名必须同一堆名。禁止把无关资讯塞进最近口袋。禁止两三个大口袋。" +
        "禁止 markdown、禁止表格、禁止解释。"

/** 端侧稍后读重排（同次第二遍 / 稍后阅读页手动整理）共用系统提示。 */
internal const val ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT =
    "你是资讯阅读助手。只输出恰好一行，格式：READLATER_ORDER: 索引1,索引2,... 禁止 markdown、禁止思考过程。"

/** 云端 Result 失败时：取消必须抛出，禁止当空串继续编目/分流。 */
internal fun Result<String>.inboxTriageCloudTextOrEmpty(): String {
    exceptionOrNull()?.let { if (it is CancellationException) throw it }
    return getOrDefault("")
}

private val CLOUD_TRIAGE_STRICT =
    Regex("""^\s*(?:[-*•·–—]\s+)?(\d+)\s*[|]\s*(NOW|LATER|SKIP)\s*(?:[|].*)?$""", RegexOption.IGNORE_CASE)
private val CLOUD_TRIAGE_LOOSE =
    Regex("""^\s*(?:[-*•·–—]\s+)?(\d+)\s*[|｜]\s*([^|｜]{1,32})\s*(?:[|｜].*)?$""")
private val CLOUD_TRIAGE_LEGACY =
    Regex("""(\d+)\s*[|,:：-]\s*(NOW|LATER|SKIP)""", RegexOption.IGNORE_CASE)
private val CLOUD_TRIAGE_ANY_CLASS_LINE =
    Regex(
        """\d+\s*[|｜,:：-]\s*(NOW|LATER|SKIP|现在读?|稍后阅读?|可跳过|跳过)""",
        RegexOption.IGNORE_CASE,
    )

/** 同一次分流一行：三档 + 可选堆归属。堆字段皆空表示未分类。 */
internal data class InboxTriageAssignment(
    val bucket: String,
    val heapId: String? = null,
    val heapTitle: String? = null,
)

/** 仅有堆名时用规范化标题当堆 id，保证同名同行同堆。 */
internal fun derivedHeapIdFromTitle(title: String): String =
    title.trim().replace(Regex("\\s+"), " ")

private fun heapFieldsFromLineParts(parts: List<String>): Pair<String?, String?> {
    if (parts.size < 3) return null to null
    val field2 = parts[2].trim()
    val field3 = parts.getOrNull(3)?.trim().orEmpty()
    return when {
        field2.isEmpty() && field3.isEmpty() -> null to null
        field2.isEmpty() && field3.isNotEmpty() -> derivedHeapIdFromTitle(field3) to field3
        field2.isNotEmpty() && field3.isNotEmpty() -> field2 to field3
        field2.isNotEmpty() && field3.isEmpty() -> {
            if (parts.size >= 4) field2 to field2
            else derivedHeapIdFromTitle(field2) to field2
        }
        else -> null to null
    }
}

internal fun normalizeCloudTriageOutputLine(line: String): String {
    var ln = line.trim()
    ln = ln.replace(Regex("^[-*•·–—]\\s+"), "")
    while (ln.startsWith('`')) ln = ln.drop(1)
    while (ln.endsWith('`')) ln = ln.dropLast(1)
    return ln.trim()
}

private fun splitTriageLineParts(line: String): List<String> =
    normalizeCloudTriageOutputLine(line).split('|', '｜')

/**
 * 解析云侧分流多行 `索引|类别` 或 `索引|类别|堆名`（兼容旧的第四列堆名）。
 * 堆字段皆空 → 未分类（heapId/heapTitle 为 null）。
 */
internal fun parseCloudInboxTriageAssignmentsByIndex(
    raw: String,
    itemCount: Int,
): Map<Int, InboxTriageAssignment> {
    val buckets = parseCloudInboxTriageByIndex(raw, itemCount)
    if (buckets.isEmpty()) return emptyMap()
    val extras = linkedMapOf<Int, Pair<String?, String?>>()
    for (line in raw.lines()) {
        val parts = splitTriageLineParts(line)
        if (parts.size < 2) continue
        val idx = parts[0].trim().toIntOrNull() ?: continue
        if (idx !in 0 until itemCount) continue
        if (idx !in buckets) continue
        extras[idx] = heapFieldsFromLineParts(parts)
    }
    return buckets.mapValues { (idx, bucket) ->
        val (heapId, heapTitle) = extras[idx] ?: (null to null)
        InboxTriageAssignment(bucket = bucket, heapId = heapId, heapTitle = heapTitle)
    }
}

/**
 * 解析云侧分流多行 `索引|类别` 输出（含中文类别与 legacy 分隔符）。
 * 返回 全局下标 → NOW/LATER/SKIP；无法解析的行忽略。
 */
internal fun parseCloudInboxTriageByIndex(raw: String, itemCount: Int): Map<Int, String> {
    if (itemCount <= 0 || raw.isBlank()) return emptyMap()
    val byIndex = linkedMapOf<Int, String>()
    for (line in raw.lines()) {
        val ln = normalizeCloudTriageOutputLine(line)
        if (ln.isEmpty()) continue
        if (ln.startsWith("READLATER_ORDER", ignoreCase = true)) continue
        if (ln.startsWith("ANOMALY_ALERT", ignoreCase = true)) continue
        val m3 = CLOUD_TRIAGE_STRICT.find(ln)
        if (m3 != null) {
            val idx = m3.groupValues[1].toIntOrNull() ?: continue
            if (idx !in 0 until itemCount) continue
            val bucket = m3.groupValues[2].uppercase()
            if (bucket in setOf("NOW", "LATER", "SKIP")) {
                byIndex[idx] = bucket
            }
            continue
        }
        val mL = CLOUD_TRIAGE_LOOSE.find(ln) ?: continue
        val idxL = mL.groupValues[1].toIntOrNull() ?: continue
        if (idxL !in 0 until itemCount) continue
        val bucketL = normalizeOnDeviceTriageBucketToken(mL.groupValues[2].trim()) ?: continue
        byIndex[idxL] = bucketL
    }
    if (byIndex.isEmpty()) {
        for (line in raw.lines()) {
            val m = CLOUD_TRIAGE_LEGACY.find(line) ?: continue
            val idx = m.groupValues[1].toIntOrNull() ?: continue
            if (idx !in 0 until itemCount) continue
            val bucket = m.groupValues[2].uppercase()
            if (bucket !in setOf("NOW", "LATER", "SKIP")) continue
            byIndex[idx] = bucket
        }
    }
    return byIndex
}

/**
 * 云侧输出像新闻要点/分析、几乎不含分类行时为 true。
 * 实测 DeepSeek V4 Flash 偶发只吐 `• …` 要点，导致 byIndex 为空走 fallback。
 */
internal fun looksLikeCloudTriageDigestOrNonFormat(raw: String): Boolean {
    if (raw.isBlank()) return true
    if (CLOUD_TRIAGE_ANY_CLASS_LINE.containsMatchIn(raw)) return false
    var bulletish = 0
    for (line in raw.lineSequence()) {
        val t = line.trimStart()
        if (t.startsWith("•") || t.startsWith("·") || t.startsWith("* ") ||
            t.startsWith("- ") || t.startsWith("–") || t.startsWith("—")
        ) {
            bulletish++
        }
    }
    return bulletish >= 2
}

/**
 * 是否应对云侧分流做一次严格格式重试：无分类行，或覆盖率过低且像要点/非格式输出。
 */
internal fun shouldRetryCloudInboxTriageForFormat(
    raw: String,
    byIndex: Map<Int, String>,
    itemCount: Int,
): Boolean {
    if (itemCount <= 0) return false
    if (raw.isBlank()) return false
    if (byIndex.isEmpty()) return true
    val minAccept = (itemCount * 0.35).toInt().coerceAtLeast(3).coerceAtMost(itemCount)
    if (byIndex.size >= minAccept) return false
    return looksLikeCloudTriageDigestOrNonFormat(raw)
}

/** 严格纠错 prompt：禁止要点/分析，只输出恰好 N 行「索引|类别|堆名」。 */
internal fun buildCloudInboxTriageFormatRepairUserPrompt(
    compact: List<FeedItem>,
    previousRawHead: String,
    buildSnippet: (FeedItem) -> String,
    suggestedCatalog: List<InboxTriageTopicEntry> = emptyList(),
): String {
    val n = compact.size
    return buildString {
        appendLine("【格式纠错｜最高优先级｜上次输出无效】")
        appendLine("上次模型输出不是分类结果（例如新闻要点、项目符号、分析总结），已全部作废。")
        if (previousRawHead.isNotBlank()) {
            appendLine("上次无效输出摘要（勿模仿）：")
            appendLine(previousRawHead.take(280))
            appendLine()
        }
        appendLine("现在必须重新输出：恰好 $n 行，每行且仅每行格式：索引|类别|堆名")
        appendLine("类别只能是 NOW、LATER、SKIP（英文大写三词）。第三列优先抄建议堆名；对不上且不是多篇同一新事件则留空，禁止给每一条另起堆名。")
        appendLine("同一事件必须抄同一堆名。同一机型的营销名和型号必须同一堆名（Mate XT 2 不得离开华为三折叠）。")
        appendLine("禁止把无关资讯塞进最近口袋（例如 iPhone 不得进华为组）。")
        appendLine("禁止：新闻要点、项目符号（•·*-）、分析、思考、复述标题、中文解释、markdown、空行夹杂说明。")
        appendLine("禁止：ANOMALY_ALERT / READLATER_ORDER（本纠错轮不要输出）。")
        appendLine("第一行必须形如：0|NOW|美联储降息；最后一行索引为 ${n - 1}。")
        if (suggestedCatalog.isNotEmpty()) {
            appendLine("【建议专题名｜优先抄这些堆名】")
            suggestedCatalog.forEach { appendLine("- ${it.title}") }
        }
        appendLine("示例：")
        appendLine("0|NOW|美联储降息")
        appendLine("1|LATER|美联储降息")
        appendLine("2|SKIP|泽连斯基访美")
        appendLine()
        appendLine("请将每条资讯归入 NOW、LATER、SKIP：")
        appendLine("- NOW：高关注/强时效/重要增量")
        appendLine("- LATER：有价值但可稍后")
        appendLine("- SKIP：无关泛讯/重复/今日不必看/与排斥相近")
        appendLine("输入行：索引|来源|标题|摘要片段")
        compact.forEachIndexed { index, item ->
            val snippet = buildSnippet(item)
            appendLine("$index|${item.source}|${item.title.take(48)}|$snippet")
        }
    }
}

/**
 * 将批内局部下标（0..batchSize-1）映射为全局 [globalIndices] 下标。
 */
internal fun remapLocalAssignmentsToGlobal(
    local: Map<Int, InboxTriageAssignment>,
    globalIndices: List<Int>,
): Map<Int, InboxTriageAssignment> {
    if (local.isEmpty() || globalIndices.isEmpty()) return emptyMap()
    val out = linkedMapOf<Int, InboxTriageAssignment>()
    for ((localIdx, assignment) in local) {
        if (localIdx !in globalIndices.indices) continue
        out[globalIndices[localIdx]] = assignment
    }
    return out
}

/** 端侧与云侧共用：三档 + 事件短语。第三列是堆名，不是闭集堆id。 */
internal fun inboxTriageSharedClassificationAndHeapPreamble(n: Int): String = buildString {
    appendLine("请将本批 $n 条资讯归入 NOW、LATER、SKIP 三类之一，并能对上专题的才写堆名：")
    appendLine("- NOW：当前更值得立即读（高关注命中、强时效、重要增量）")
    appendLine("- LATER：有价值但可稍后阅读")
    appendLine("- SKIP：可跳过（重复报道、泛资讯、今日不必看、与关注弱相关）")
    appendLine("仅输出多行，每行格式：索引|类别|堆名（索引为本批 0 到 ${n - 1}）")
    appendLine("类别只能是 NOW、LATER、SKIP（**推荐写英文三词**；亦允许写「现在读」「稍后读」「可跳过」等简短中文类别，与上三等价）。")
    appendLine("堆名必须是不超过${InboxTriageHeapTitleMaxChars}个汉字的事件短语：主体加上发生的事，例如美联储降息、泽连斯基访美。禁止整句标题，禁止只写一个人名或一个词，禁止「科技」「财经」粗分类。")
    appendLine("同一事件/主体必须抄同一堆名。同一机型的营销名和型号必须同一堆名。")
    appendLine("禁止给每一条资讯另起堆名。对不上建议专题、且不是多篇同一新事件，第三列留空。")
    appendLine("禁止把无关资讯塞进最近口袋。禁止只造两三个大口袋。")
}

internal fun inboxTriageThreeColumnOutputRules(
    n: Int,
    suggestedCatalog: List<InboxTriageTopicEntry>,
): String = buildString {
    if (suggestedCatalog.isNotEmpty()) {
        appendLine("【建议专题名｜优先抄同一堆名；同一机型别名必须抄同一条；禁止把无关资讯塞进最近口袋】")
        suggestedCatalog.forEach { appendLine("- ${it.title}") }
    }
    appendLine("【输出格式强制要求｜最高优先级】")
    appendLine("1. 最终输出必须首先是恰好 $n 行，每行：索引|类别|堆名")
    appendLine("2. 类别仅 NOW/LATER/SKIP。第三列优先抄建议堆名；对不上且不是多篇同一新事件则留空，禁止给每一条另起堆名，禁止塞进最近口袋")
    appendLine("3. 最终输出禁止新闻要点、项目符号（•·*-）、分析、复述、JSON 数组；只输出分类行")
    val example0 = suggestedCatalog.getOrNull(0)?.title ?: "美联储降息"
    val example1 = suggestedCatalog.getOrNull(1)?.title
        ?: suggestedCatalog.getOrNull(0)?.title
        ?: "泽连斯基访美"
    appendLine("4. 示例：")
    appendLine("0|NOW|$example0")
    appendLine("1|LATER|$example0")
    appendLine("2|SKIP|$example1")
    appendLine()
    appendLine("再次强调：最终输出只要 $n 行「索引|类别|堆名」。")
}

internal fun remapLocalTriageByIndexToGlobal(
    localByIndex: Map<Int, String>,
    globalIndices: List<Int>,
): Map<Int, String> {
    if (localByIndex.isEmpty() || globalIndices.isEmpty()) return emptyMap()
    val out = linkedMapOf<Int, String>()
    for ((local, bucket) in localByIndex) {
        if (local !in globalIndices.indices) continue
        out[globalIndices[local]] = bucket
    }
    return out
}

/**
 * 云侧单批分流 user prompt；索引为本批局部 0..n-1。
 * 异常提醒由统计规则落地，禁止再向模型要 ANOMALY_ALERT，避免冲掉分类行。
 */
internal fun buildCloudInboxTriageBatchUserPrompt(
    batchItems: List<FeedItem>,
    followBlock: String,
    affinityByLink: Map<String, Float>,
    buildSnippet: (FeedItem) -> String,
    topicCatalog: List<InboxTriageTopicEntry> = emptyList(),
): String {
    val n = batchItems.size
    return buildString {
        if (followBlock.isNotBlank()) {
            appendLine(followBlock)
        }
        append(inboxTriageSharedClassificationAndHeapPreamble(n))
        appendLine("重要：部分来源摘要极短或仅一行。须对每条仍输出一行分类；禁止仅因摘要字数少将大量条目归入 SKIP。")
        appendLine("与「不感兴趣」样本相近且与关注无明显关联时，应标 SKIP（逐条判断）。禁止把本应 SKIP 的一律改成 LATER。")
        appendLine("输入行格式：索引|来源|标题|摘要片段")
        val affinityAppendix = buildNotInterestedAffinityPromptAppendix(batchItems, affinityByLink)
        if (affinityAppendix.isNotBlank()) {
            append(affinityAppendix)
        }
        batchItems.forEachIndexed { index, item ->
            appendLine("$index|${item.source}|${item.title.take(48)}|${buildSnippet(item)}")
        }
        appendLine()
        append(inboxTriageThreeColumnOutputRules(n, topicCatalog))
    }
}
