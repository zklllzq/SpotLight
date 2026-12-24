package com.xmankevin.lightspot.data.llm.inboxtriage
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapFitCache
import com.xmankevin.lightspot.data.insight.triage.EventPhraseTopicMaxChars
import com.xmankevin.lightspot.data.insight.triage.isEventPhraseTopic
import com.xmankevin.lightspot.data.insight.triage.absorbUncategorizedIntoIncomingHeaps
import com.xmankevin.lightspot.data.insight.triage.inboxTriageItemPubMsForTopicRank
import com.xmankevin.lightspot.data.insight.triage.compactInboxTriageHeapLabel
import com.xmankevin.lightspot.data.insight.triage.inboxTriageHeapConflictsWithItem
import com.xmankevin.lightspot.data.insight.triage.leftoverItemMatchesHeapTitle
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import kotlinx.coroutines.CancellationException

/** 端侧专题目录单次最多看这么多条标题+摘要，多份目录再交给模型合成一份。 */
internal const val ONDEVICE_TOPIC_CATALOG_CHUNK_SIZE = 80

/** 云侧专题目录单次上限。一次吃完整份首页标题，禁止拆成 160 路编目涨 token。云端必须走独立 completion，禁止摘要模板截断。 */
internal const val CLOUD_TOPIC_CATALOG_CHUNK_SIZE = 2000

/** 目录/已关注堆允许 1 篇成组。 */
internal const val InboxTriageMinNamedHeapMembers = 1

/** 开集新堆至少这么多篇才成组；单篇自造名进未分类，再按目录吸收。 */
internal const val InboxTriageNovelHeapMinMembers = 2

/** 组标题上限。禁止整句新闻标题截成乱名。 */
internal const val InboxTriageHeapTitleMaxChars = EventPhraseTopicMaxChars

private val TopicIdNoiseRegex = Regex("[\\s|｜`*#•·-]+")
private val HeapTitleClauseSplitRegex = Regex("[，,。；;：:！!？?]")
private val BucketNameRegex = Regex("^(NOW|LATER|SKIP|现在读?|稍后阅读?|可跳过|跳过)$", RegexOption.IGNORE_CASE)
private val CoarseTopicTitleRegex = Regex(
    "^(科技|财经|国际|国内|娱乐|体育|社会|要闻|综合|其它|其他|热点|新闻)$",
)
private val CoarseTopicPhraseRegex = Regex("多家厂商|发布新品|领域动态|背景下|行业动态|科技动态")
private val TruncatedHeapTitleEndChars = setOf('的', '中', '了', '《', '以', '与', '在', '和')

internal fun inboxTriageCatalogTargetSize(itemCount: Int): Int =
    (itemCount / 10).coerceIn(5, 48)

internal fun inboxTriageCatalogGlobalCap(itemCount: Int): Int =
    (itemCount / 8).coerceIn(8, 80)

internal fun sanitizeInboxTriageHeapTitle(raw: String): String {
    val cleaned = raw.trim().trim('`', '*', '"', '“', '”')
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.isEmpty()) return ""
    val clause = cleaned.split(HeapTitleClauseSplitRegex).first().trim()
    if (clause.length in 2..InboxTriageHeapTitleMaxChars) return clause
    if (cleaned.length in 2..InboxTriageHeapTitleMaxChars) return cleaned
    return ""
}

internal fun inboxTriageTopicIdFromTitle(title: String): String {
    val compact = title.trim().lowercase().replace(TopicIdNoiseRegex, "").take(24)
    return if (compact.isEmpty()) "" else "t-$compact"
}

internal data class InboxTriageTopicEntry(
    val heapId: String,
    val title: String,
)

/** 编目只喂标题，摘要留给三档；禁止为省 token 把资讯从编目里拿掉。 */
internal fun inboxTriageTopicCatalogInputLine(index: Int, item: FeedItem): String {
    val title = item.title.replace('\n', ' ').trim().take(48)
    return "$index|$title"
}

internal fun inboxTriageTopicCatalogLine(entry: InboxTriageTopicEntry): String =
    "${entry.heapId}|${entry.title}"

internal fun unionInboxTriageTopicCatalog(
    seed: List<InboxTriageTopicEntry>,
    incoming: List<InboxTriageTopicEntry>,
): List<InboxTriageTopicEntry> {
    val out = LinkedHashMap<String, InboxTriageTopicEntry>()
    val titles = HashMap<String, String>()
    fun add(entry: InboxTriageTopicEntry) {
        val id = entry.heapId.trim()
        val title = sanitizeInboxTriageHeapTitle(entry.title)
        if (id.isEmpty() || title.isEmpty()) return
        if (isInboxTriageRejectedHeapTitle(title)) return
        val titleKey = compactInboxTriageHeapLabel(title)
        if (titleKey.isEmpty()) return
        when {
            id in out -> return
            titleKey in titles -> return
            else -> {
                out[id] = InboxTriageTopicEntry(id, title)
                titles[titleKey] = id
            }
        }
    }
    seed.forEach(::add)
    incoming.forEach(::add)
    return out.values.toList()
}

/** 同压缩名只留先出现的一条。禁止前缀并组把多个事件压成两三个大口袋。 */
internal fun collapseInboxTriageTopicCatalog(
    entries: List<InboxTriageTopicEntry>,
): List<InboxTriageTopicEntry> {
    if (entries.size <= 1) return entries
    val seen = HashSet<String>()
    val out = ArrayList<InboxTriageTopicEntry>(entries.size)
    for (entry in entries) {
        val compact = compactInboxTriageHeapLabel(entry.title)
        if (compact.isEmpty()) continue
        if (!seen.add(compact)) continue
        out.add(entry)
    }
    return out
}

internal fun capInboxTriageTopicCatalog(
    entries: List<InboxTriageTopicEntry>,
    cap: Int,
    items: List<FeedItem> = emptyList(),
): List<InboxTriageTopicEntry> {
    if (entries.size <= cap) return entries
    if (items.isEmpty()) return entries.take(cap)
    val cache = InboxTriageHeapFitCache()
    val newest = LongArray(entries.size)
    val counts = IntArray(entries.size)
    for (i in entries.indices) {
        val title = entries[i].title
        var maxPub = 0L
        var count = 0
        for (item in items) {
            if (!leftoverItemMatchesHeapTitle(item, title, cache)) continue
            count++
            val pub = inboxTriageItemPubMsForTopicRank(item)
            if (pub > maxPub) maxPub = pub
        }
        newest[i] = maxPub
        counts[i] = count
    }
    return entries.indices.sortedWith(
        compareByDescending<Int> { newest[it] }.thenByDescending { counts[it] },
    ).take(cap).map { entries[it] }
}

internal fun abortIfInboxTriageCancelled(shouldAbort: () -> Boolean) {
    if (shouldAbort()) throw CancellationException("inbox triage cancelled")
}

internal fun finalizeInboxTriageTopicCatalog(
    seed: List<InboxTriageTopicEntry>,
    parts: List<List<InboxTriageTopicEntry>>,
    itemCount: Int,
    items: List<FeedItem> = emptyList(),
): List<InboxTriageTopicEntry> {
    val unioned = parts.fold(seed) { acc, part -> unionInboxTriageTopicCatalog(acc, part) }
    val n = if (items.isNotEmpty()) items.size else itemCount
    return capInboxTriageTopicCatalog(
        collapseInboxTriageTopicCatalog(unioned),
        inboxTriageCatalogGlobalCap(n),
        items,
    )
}

internal fun seedTopicCatalogFromHeapRecords(
    records: List<InboxTriageHeapRecord>,
): List<InboxTriageTopicEntry> =
    records.mapNotNull { rec ->
        val id = rec.heapId.trim()
        val title = rec.title.trim()
        if (id.isEmpty() || id == com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID) return@mapNotNull null
        if (title.isEmpty()) return@mapNotNull null
        InboxTriageTopicEntry(id, title)
    }

/**
 * 合并规则两头的组进编目种子（含重新分流）：沿用规则里的组 ID 与组名，模型按原组名编目时组 ID 不变，规则直接对上。
 * 没有组名的旧规则不进种子（套用时仍按组 ID 认）。
 */
internal fun seedTopicCatalogFromMergeRules(
    merges: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>,
): List<InboxTriageTopicEntry> {
    val out = ArrayList<InboxTriageTopicEntry>(merges.size * 2)
    for (rule in merges) {
        listOf(rule.sourceCatalogId to rule.sourceTitle, rule.targetCatalogId to rule.targetTitle).forEach { (id, title) ->
            if (id.isNotBlank() && title.isNotBlank()) out.add(InboxTriageTopicEntry(id.trim(), title.trim()))
        }
    }
    return out
}

/** 已关注专题进编目：保留全称，禁止按组名上限 sanitize 把长关注名丢掉。有同名堆则沿用其 heapId。 */
internal fun seedTopicCatalogFromFollowedTitles(
    titles: Collection<String>,
    existingHeaps: List<InboxTriageHeapRecord> = emptyList(),
): List<InboxTriageTopicEntry> {
    val byTitle = HashMap<String, InboxTriageHeapRecord>()
    val byCompact = HashMap<String, InboxTriageHeapRecord>()
    for (rec in existingHeaps) {
        val raw = rec.title.trim()
        if (raw.isEmpty()) continue
        byTitle.putIfAbsent(raw.lowercase(), rec)
        val compact = compactInboxTriageHeapLabel(raw)
        if (compact.isNotEmpty()) byCompact.putIfAbsent(compact, rec)
    }
    val out = LinkedHashMap<String, InboxTriageTopicEntry>()
    val seenTitle = HashSet<String>()
    for (raw in titles) {
        val title = raw.trim()
        if (title.length < 2) continue
        if (isInboxTriageRejectedHeapTitle(title)) continue
        val titleKey = compactInboxTriageHeapLabel(title)
        if (titleKey.isEmpty() || !seenTitle.add(titleKey)) continue
        val existing = byTitle[title.lowercase()] ?: byCompact[titleKey]
        val id = existing?.heapId?.trim()?.takeIf { it.isNotEmpty() }
            ?: inboxTriageTopicIdFromTitle(title)
        if (id.isEmpty() || id in out) continue
        val display = existing?.title?.trim()?.takeIf { it.isNotEmpty() } ?: title
        out[id] = InboxTriageTopicEntry(id, display)
    }
    return out.values.toList()
}

/** 先放入 lead（保留原标题），再并入 rest（走 sanitize）。同压缩名只留先出现的。 */
internal fun unionInboxTriageTopicCatalogPreservingLead(
    lead: List<InboxTriageTopicEntry>,
    rest: List<InboxTriageTopicEntry>,
): List<InboxTriageTopicEntry> {
    val out = LinkedHashMap<String, InboxTriageTopicEntry>()
    val titles = HashMap<String, String>()
    fun add(entry: InboxTriageTopicEntry, sanitizeTitle: Boolean) {
        val id = entry.heapId.trim()
        val title = if (sanitizeTitle) sanitizeInboxTriageHeapTitle(entry.title) else entry.title.trim()
        if (id.isEmpty() || title.isEmpty()) return
        if (sanitizeTitle && isInboxTriageRejectedHeapTitle(title)) return
        val titleKey = compactInboxTriageHeapLabel(title)
        if (titleKey.isEmpty()) return
        when {
            id in out -> return
            titleKey in titles -> return
            else -> {
                out[id] = InboxTriageTopicEntry(id, title)
                titles[titleKey] = id
            }
        }
    }
    lead.forEach { add(it, sanitizeTitle = false) }
    rest.forEach { add(it, sanitizeTitle = true) }
    return out.values.toList()
}

internal fun buildInboxTriageTopicCatalogUserPrompt(
    items: List<FeedItem>,
    seedCatalog: List<InboxTriageTopicEntry> = emptyList(),
    followedCatalog: List<InboxTriageTopicEntry> = emptyList(),
): String {
    val n = items.size
    val target = inboxTriageCatalogTargetSize(n)
    val cap = inboxTriageCatalogGlobalCap(n)
    val lo = (target - 6).coerceAtLeast(4)
    val hi = (target + 8).coerceAtMost(cap)
    return buildString {
        appendLine("你是资讯专题编目员。本批每一条资讯都要考虑，只根据标题列出专题目录。")
        appendLine("不要阅读正文。不要做 NOW/LATER/SKIP。")
        appendLine("本批 $n 条，请列出大约 $target 个专题（允许 $lo–$hi 个）。")
        appendLine("禁止只列两三个大口袋把半个信息流塞进去。禁止「科技」「财经」「国际」粗分类。")
        appendLine("目录必须同时覆盖：新发生的事件（即使篇数少），以及较早但仍有多篇连载的事件。")
        appendLine("禁止只编篇数最多的旧连载而把新事件漏掉。禁止因为稿件较早就不编。")
        appendLine("同一主体/事件的连续报道共用一条。禁止为边角措辞另开。只有一两篇撑不住的不要进目录。")
        appendLine("同一机型的营销名和型号只留一条（例如华为三折叠，不要另开 Mate XT 2）。")
        appendLine("堆名必须是事件短语：主体加上发生的事，例如美联储降息、泽连斯基访美、华为三折叠。不超过${InboxTriageHeapTitleMaxChars}个汉字，禁止整句标题、半截标题或逗号从句。禁止只写一个人名或一个词，例如马斯克、芯片、华为、OpenAI。")
        if (followedCatalog.isNotEmpty()) {
            appendLine("已关注专题必须优先命中这些堆名（原样抄写，禁止改写成粗分类）：")
            followedCatalog.forEach { appendLine(it.title) }
        }
        if (seedCatalog.isNotEmpty()) {
            appendLine("已有专题优先抄同一堆名：")
            seedCatalog.forEach { appendLine(it.title) }
        }
        appendLine("只输出多行，每行：堆id|堆名")
        appendLine("堆id 必须是字母开头的短词（如 fed-cut），禁止用纯数字、禁止抄输入行的索引。")
        appendLine("禁止解释、markdown、空行夹杂说明。")
        appendLine("输入：$n 行，格式 索引|标题")
        items.forEachIndexed { index, item ->
            appendLine(inboxTriageTopicCatalogInputLine(index, item))
        }
    }
}

internal fun buildInboxTriageTopicCatalogMergeUserPrompt(
    parts: List<List<InboxTriageTopicEntry>>,
    itemCount: Int,
): String {
    val cap = inboxTriageCatalogGlobalCap(itemCount)
    return buildString {
        appendLine("下面是同一批资讯拆开后得到的多份专题目录。请合成一份总目录。")
        appendLine("合成后应大约 $cap 个互不相同的事件/主体专题。禁止压成两三个大类。")
        appendLine("近义专题只留一条事件短语；能对上已有堆id 的必须抄同一堆id与堆名。")
        appendLine("堆名是主体加事件，不超过${InboxTriageHeapTitleMaxChars}个汉字。禁止只写一个人名或一个词。禁止「科技」「财经」粗分类。")
        appendLine("只输出多行：堆id|堆名。禁止解释。")
        parts.forEachIndexed { idx, catalog ->
            appendLine("【目录 ${idx + 1}】")
            catalog.forEach { appendLine(inboxTriageTopicCatalogLine(it)) }
        }
    }
}

internal fun parseInboxTriageTopicCatalog(raw: String): List<InboxTriageTopicEntry> {
    if (raw.isBlank()) return emptyList()
    val out = LinkedHashMap<String, InboxTriageTopicEntry>()
    val titles = HashMap<String, String>()
    fun add(idRaw: String, titleRaw: String) {
        val title = sanitizeInboxTriageHeapTitle(titleRaw)
        if (title.isEmpty() || BucketNameRegex.matches(title)) return
        if (isInboxTriageRejectedHeapTitle(title)) return
        var id = idRaw.trim().trim('`', '*', '"')
        if (id.isEmpty() || BucketNameRegex.matches(id)) return
        if (id.toIntOrNull() != null) {
            id = inboxTriageTopicIdFromTitle(title)
        }
        if (id.isEmpty()) return
        val titleKey = compactInboxTriageHeapLabel(title)
        if (titleKey.isEmpty()) return
        if (id in out || titleKey in titles) return
        out[id] = InboxTriageTopicEntry(id, title)
        titles[titleKey] = id
    }
    for (line in raw.lineSequence()) {
        val ln = line.trim().trimStart('`', '*', '-', '•', '·', ' ').trimEnd('`', '*')
        if (ln.isEmpty()) continue
        if (ln.startsWith("【") || ln.startsWith("#")) continue
        val parts = ln.split('|', '｜', limit = 2)
        if (parts.size < 2) {
            add(inboxTriageTopicIdFromTitle(ln), ln)
        } else {
            add(parts[0], parts[1])
        }
    }
    return out.values.toList()
}

internal fun matchInboxTriageCatalogToken(
    token: String,
    catalog: List<InboxTriageTopicEntry>,
): String? {
    if (token.isBlank() || catalog.isEmpty()) return null
    return InboxTriageCatalogLookup(catalog).matchToken(token)
}

internal fun assembleInboxTriageHeapRecordsFromCatalog(
    items: List<FeedItem>,
    bucketByIndex: Map<Int, String>,
    heapIdByIndex: Map<Int, String>,
    catalog: List<InboxTriageTopicEntry>,
    minMembers: Int = InboxTriageMinNamedHeapMembers,
): List<InboxTriageHeapRecord> {
    if (items.isEmpty() || catalog.isEmpty() || heapIdByIndex.isEmpty()) return emptyList()
    val titleById = catalog.associate { it.heapId to it.title }
    data class Acc(val title: String, val members: MutableList<InboxTriageHeapMember>)
    val byHeap = linkedMapOf<String, Acc>()
    for ((idx, heapId) in heapIdByIndex) {
        if (idx !in items.indices) continue
        val id = heapId.trim()
        if (id.isEmpty() || id !in titleById) continue
        val item = items[idx]
        if (item.link.isBlank()) continue
        val acc = byHeap.getOrPut(id) { Acc(titleById.getValue(id), mutableListOf()) }
        acc.members.add(
            InboxTriageHeapMember(
                link = item.link,
                bucket = bucketByIndex[idx] ?: "LATER",
            ),
        )
    }
    return byHeap.map { (id, acc) ->
        InboxTriageHeapRecord(
            heapId = id,
            title = acc.title,
            members = acc.members.toList(),
        )
    }.filter { it.members.size >= minMembers }
}

internal fun isInboxTriageRejectedHeapTitle(title: String): Boolean {
    val t = title.trim()
    if (t.isEmpty()) return true
    if (BucketNameRegex.matches(t)) return true
    if (CoarseTopicTitleRegex.matches(t)) return true
    if (CoarseTopicPhraseRegex.containsMatchIn(t)) return true
    if (t.length >= InboxTriageHeapTitleMaxChars && t.last() in TruncatedHeapTitleEndChars) return true
    if (!isEventPhraseTopic(t)) return true
    return false
}

internal fun matchInboxTriageCatalogByItemSubject(
    item: FeedItem,
    catalog: List<InboxTriageTopicEntry>,
    cache: InboxTriageHeapFitCache = InboxTriageHeapFitCache(),
): InboxTriageTopicEntry? {
    if (catalog.isEmpty() || item.title.isBlank()) return null
    return InboxTriageCatalogLookup(catalog).matchItemSubject(item, cache)
}

/**
 * 开集解析：先对上建议目录（id / 堆名 / 压缩名 / 非品牌最长公共前缀），
 * 再按篇目标题把同一主体的别名收回目录（Mate XT 2 → 华为三折叠）。
 * 品牌打架则丢掉该堆名，禁止 iPhone 进华为组。
 */
internal fun resolveInboxTriageHeapEntry(
    heapIdToken: String?,
    heapTitleToken: String?,
    catalog: List<InboxTriageTopicEntry>,
    item: FeedItem? = null,
    lookup: InboxTriageCatalogLookup? = null,
    cache: InboxTriageHeapFitCache = InboxTriageHeapFitCache(),
    allowCreate: Boolean = true,
): InboxTriageTopicEntry? {
    val idTok = heapIdToken?.trim().orEmpty()
    val titleTok = heapTitleToken?.trim().orEmpty()
    val live = lookup ?: if (catalog.isNotEmpty()) InboxTriageCatalogLookup(catalog) else null
    if (live != null && live.catalog.isNotEmpty()) {
        val matchedId = live.matchToken(idTok) ?: live.matchToken(titleTok)
        val matched = matchedId?.let { id -> live.catalog.firstOrNull { it.heapId == id } }
        if (matched != null) {
            val conflict = item != null && inboxTriageHeapConflictsWithItem(item, matched.title)
            if (!conflict) return matched
        }
        if (item != null) {
            live.matchItemSubject(item, cache)?.let { return it }
        }
    }
    if (!allowCreate) return null
    val rawTitle = when {
        titleTok.isNotEmpty() && !isInboxTriageRejectedHeapTitle(titleTok) -> titleTok
        idTok.isNotEmpty() && idTok.toIntOrNull() == null && !isInboxTriageRejectedHeapTitle(idTok) -> idTok
        else -> return null
    }
    val title = sanitizeInboxTriageHeapTitle(rawTitle)
    if (title.isEmpty() || isInboxTriageRejectedHeapTitle(title)) return null
    if (item != null && inboxTriageHeapConflictsWithItem(item, title)) return null
    val id = inboxTriageTopicIdFromTitle(title)
    if (id.isEmpty()) return null
    return InboxTriageTopicEntry(id, title)
}

internal fun collectInboxTriageCatalogFromAssignments(
    assignments: Iterable<InboxTriageAssignment>,
    seed: List<InboxTriageTopicEntry>,
    items: List<FeedItem> = emptyList(),
): List<InboxTriageTopicEntry> {
    var catalog = seed
    assignments.forEachIndexed { idx, assignment ->
        val item = items.getOrNull(idx)
        val entry = resolveInboxTriageHeapEntry(assignment.heapId, assignment.heapTitle, catalog, item) ?: return@forEachIndexed
        catalog = unionInboxTriageTopicCatalog(catalog, listOf(entry))
    }
    return catalog
}

internal fun heapIdsFromInboxTriageAssignments(
    assignments: Map<Int, InboxTriageAssignment>,
    catalog: List<InboxTriageTopicEntry>,
    items: List<FeedItem> = emptyList(),
): Map<Int, String> {
    if (assignments.isEmpty()) return emptyMap()
    var live = catalog
    val out = linkedMapOf<Int, String>()
    for ((idx, assignment) in assignments) {
        val item = items.getOrNull(idx)
        val entry = resolveInboxTriageHeapEntry(assignment.heapId, assignment.heapTitle, live, item) ?: continue
        live = unionInboxTriageTopicCatalog(live, listOf(entry))
        out[idx] = entry.heapId
    }
    return out
}

internal fun overlayInboxTriageLocalCatalogAssignments(
    items: List<FeedItem>,
    catalog: List<InboxTriageTopicEntry>,
    assignments: Map<Int, InboxTriageAssignment>,
    shouldAbort: () -> Boolean = { false },
    cache: InboxTriageHeapFitCache = InboxTriageHeapFitCache(),
    priorityCatalog: List<InboxTriageTopicEntry> = emptyList(),
): Map<Int, InboxTriageAssignment> {
    if (items.isEmpty() || (catalog.isEmpty() && priorityCatalog.isEmpty())) return assignments
    val priorityLookup = if (priorityCatalog.isEmpty()) null else InboxTriageCatalogLookup(priorityCatalog)
    val lookup = if (catalog.isEmpty()) null else InboxTriageCatalogLookup(catalog)
    val out = LinkedHashMap<Int, InboxTriageAssignment>()
    out.putAll(assignments)
    for ((idx, item) in items.withIndex()) {
        abortIfInboxTriageCancelled(shouldAbort)
        val current = out[idx]
        val bucket = current?.bucket ?: "LATER"
        val priority = priorityLookup?.matchItemSubject(item, cache)
        val local = lookup?.matchItemSubject(item, cache)
        val llmTitle = current?.heapTitle.orEmpty()
        val llmConflicts = llmTitle.isNotEmpty() && inboxTriageHeapConflictsWithItem(item, llmTitle)
        when {
            priority != null -> out[idx] = InboxTriageAssignment(bucket, priority.heapId, priority.title)
            local != null -> out[idx] = InboxTriageAssignment(bucket, local.heapId, local.title)
            llmConflicts -> out[idx] = InboxTriageAssignment(bucket, null, null)
        }
    }
    return out
}

/** 同一次分流：先目录/已关注，再开集新堆（至少 [InboxTriageNovelHeapMinMembers] 篇），未分类只留给对不上的篇。 */
internal fun materializeInboxTriageHeapsFromAssignments(
    items: List<FeedItem>,
    bucketByIndex: Map<Int, String>,
    assignments: Map<Int, InboxTriageAssignment>,
    seedCatalog: List<InboxTriageTopicEntry>,
    minMembers: Int = InboxTriageMinNamedHeapMembers,
    shouldAbort: () -> Boolean = { false },
    followedCatalog: List<InboxTriageTopicEntry> = emptyList(),
): List<InboxTriageHeapRecord> {
    if (items.isEmpty()) return emptyList()
    val startedAt = System.currentTimeMillis()
    val cache = InboxTriageHeapFitCache()
    abortIfInboxTriageCancelled(shouldAbort)
    var catalog = unionInboxTriageTopicCatalogPreservingLead(followedCatalog, seedCatalog)
    val overlayAt = System.currentTimeMillis()
    val resolvedAssignments = overlayInboxTriageLocalCatalogAssignments(
        items = items,
        catalog = catalog,
        assignments = assignments,
        shouldAbort = shouldAbort,
        cache = cache,
        priorityCatalog = followedCatalog,
    )
    var lookup = InboxTriageCatalogLookup(catalog)
    val heapIdByIndex = linkedMapOf<Int, String>()
    val pendingNovel = ArrayList<Pair<Int, String>>(items.size)
    val resolveAt = System.currentTimeMillis()
    for (idx in items.indices) {
        abortIfInboxTriageCancelled(shouldAbort)
        val item = items[idx]
        if (item.link.isBlank()) continue
        val assignment = resolvedAssignments[idx]
        val entry = resolveInboxTriageHeapEntry(
            assignment?.heapId,
            assignment?.heapTitle,
            catalog,
            item,
            lookup = lookup,
            cache = cache,
            allowCreate = false,
        )
        if (entry != null) {
            heapIdByIndex[idx] = entry.heapId
            continue
        }
        val novelRaw = assignment?.heapTitle?.trim().orEmpty().ifEmpty {
            assignment?.heapId?.trim().orEmpty()
        }
        val novelTitle = sanitizeInboxTriageHeapTitle(novelRaw)
        if (novelTitle.isEmpty() || isInboxTriageRejectedHeapTitle(novelTitle)) continue
        if (inboxTriageHeapConflictsWithItem(item, novelTitle)) continue
        pendingNovel.add(idx to novelTitle)
    }
    if (pendingNovel.isNotEmpty()) {
        val groups = pendingNovel.groupBy { compactInboxTriageHeapLabel(it.second) }
        for ((compact, group) in groups) {
            abortIfInboxTriageCancelled(shouldAbort)
            if (compact.isEmpty() || group.size < InboxTriageNovelHeapMinMembers) continue
            val title = group.maxBy { it.second.length }.second
            val id = inboxTriageTopicIdFromTitle(title)
            if (id.isEmpty()) continue
            val entry = InboxTriageTopicEntry(id, title)
            val next = unionInboxTriageTopicCatalogPreservingLead(catalog, listOf(entry))
            if (next.size != catalog.size) {
                catalog = next
                lookup = lookup.plus(entry)
            }
            val heapId = next.firstOrNull { compactInboxTriageHeapLabel(it.title) == compact }?.heapId ?: id
            for ((idx, _) in group) {
                heapIdByIndex[idx] = heapId
            }
        }
    }
    abortIfInboxTriageCancelled(shouldAbort)
    val assembleAt = System.currentTimeMillis()
    val assembled = assembleInboxTriageHeapRecordsFromCatalog(
        items = items,
        bucketByIndex = bucketByIndex,
        heapIdByIndex = heapIdByIndex,
        catalog = catalog,
        minMembers = 1,
    )
    val aliasAt = System.currentTimeMillis()
    val merged = mergeInboxTriageAliasHeaps(
        assembled,
        items,
        seedCatalog,
        shouldAbort = shouldAbort,
        cache = cache,
    )
    abortIfInboxTriageCancelled(shouldAbort)
    val absorbAt = System.currentTimeMillis()
    val assignedLinks = merged.flatMap { rec -> rec.members.map { it.link } }.toHashSet()
    val leftover = items.filter { it.link.isNotBlank() && it.link !in assignedLinks }
    val absorbed = if (merged.isEmpty() || leftover.isEmpty()) {
        merged
    } else {
        absorbUncategorizedIntoIncomingHeaps(
            merged,
            merged,
            leftover,
            followedTitles = followedCatalog.map { it.title.trim() }.filter { it.isNotEmpty() }.toSet(),
        )
    }
    val named = absorbed.filter { rec -> rec.members.size >= minMembers }
    runCatching {
        val done = System.currentTimeMillis()
        android.util.Log.w(
            "LightSpot/TriageParseDiag",
            "materialize heaps: seed=${seedCatalog.size} resolved=${heapIdByIndex.size} " +
                "assembled=${assembled.size} afterAlias=${merged.size} afterAbsorb=${absorbed.size} " +
                "named=${named.size} inNamed=${named.sumOf { it.members.size }} leftover=${items.size - named.sumOf { it.members.size }} " +
                "overlayMs=${resolveAt - overlayAt} resolveMs=${assembleAt - resolveAt} " +
                "aliasMs=${absorbAt - aliasAt} absorbMs=${done - absorbAt} elapsedMs=${done - startedAt}",
        )
    }
    return named
}
