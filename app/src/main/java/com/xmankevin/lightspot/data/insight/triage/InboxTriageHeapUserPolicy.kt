package com.xmankevin.lightspot.data.insight.triage

import kotlinx.serialization.Serializable

import kotlinx.serialization.SerialName
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/**
 * 用户合并规则。组 ID 由当次编目产出，重新分流后可能换；组名是跨轮次的锚。
 * 套用时先按组 ID 认组，认不到再按压缩后的组名认（见 [InboxTriageHeapUserPolicy.bindMergesToHeaps]）。
 * 1.4.9.07 以前的规则没有组名，由落库边界与 14907 迁移按当时的分组补上。
 */
@Serializable
data class InboxTriageHeapMergeRule(
    @SerialName("source_catalog_id") val sourceCatalogId: String = "",
    @SerialName("target_catalog_id") val targetCatalogId: String = "",
    @SerialName("source_title") val sourceTitle: String = "",
    @SerialName("target_title") val targetTitle: String = "",
)

@Serializable
data class InboxTriageMemberPlacement(
    @SerialName("link") val link: String = "",
    @SerialName("target_title") val targetTitle: String = "",
)

/** 用户手写的组名。下一轮分流可以换成员，不能把这个组名改回模型起的短名。 */
@Serializable
data class InboxTriageLockedHeapTitle(
    @SerialName("heap_id") val heapId: String = "",
    @SerialName("title") val title: String = "",
)

@Serializable
data class InboxTriageUserRules(
    val merges: List<InboxTriageHeapMergeRule> = emptyList(),
    val ignoredSurgeTopics: List<String> = emptyList(),
    val followedHeapTitles: List<String> = emptyList(),
    val memberPlacements: List<InboxTriageMemberPlacement> = emptyList(),
    val lockedHeapTitles: List<InboxTriageLockedHeapTitle> = emptyList(),
    /** 忽略时记下的规则原话：忽略列表里的组名 → 原话。模型下一轮换了叫法，仍按原话认。 */
    val ignoredSurgeSeeds: Map<String, String> = emptyMap(),
) {
    fun ignoredTopicSet(): Set<String> =
        ignoredSurgeTopics.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** 骤增组是否已被忽略：组名对上，或规则原话对上（含旧版按原话记下的忽略）。 */
    fun ignoresSurge(topic: String?, seed: String): Boolean {
        val ignored = ignoredTopicSet()
        if (ignored.isEmpty()) return false
        if (topic != null && topic in ignored) return true
        if (seed.isBlank()) return false
        return seed in ignored ||
            AnomalyAlertText.identityCore(seed) in ignored ||
            ignored.any { ignoredSurgeSeeds[it] == seed }
    }

    fun followedTitleSet(): Set<String> =
        followedHeapTitles.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    companion object {
        val Empty = InboxTriageUserRules()
    }
}

object InboxTriageHeapUserPolicy {

    fun isOrdinaryNamedHeap(
        heapId: String,
        isAnomaly: Boolean,
        isUncategorized: Boolean,
    ): Boolean {
        if (isAnomaly || isUncategorized) return false
        val id = heapId.trim()
        return id.isNotEmpty() && id != UNCATEGORIZED_HEAP_ID
    }

    fun canMerge(
        sourceId: String,
        targetId: String,
        sourceIsAnomaly: Boolean,
        targetIsAnomaly: Boolean,
        sourceIsUncategorized: Boolean,
        targetIsUncategorized: Boolean,
    ): Boolean {
        val source = sourceId.trim()
        val target = targetId.trim()
        if (source.isEmpty() || target.isEmpty() || source == target) return false
        if (!isOrdinaryNamedHeap(source, sourceIsAnomaly, sourceIsUncategorized)) return false
        if (!isOrdinaryNamedHeap(target, targetIsAnomaly, targetIsUncategorized)) return false
        return true
    }

    fun canMergeHeaps(source: HomeTopicVisibleHeap, target: HomeTopicVisibleHeap): Boolean =
        canMerge(
            sourceId = source.heapId,
            targetId = target.heapId,
            sourceIsAnomaly = source.isAnomaly,
            targetIsAnomaly = target.isAnomaly,
            sourceIsUncategorized = source.isUncategorized,
            targetIsUncategorized = target.isUncategorized,
        )

    fun resolveTarget(sourceCatalogId: String, merges: List<InboxTriageHeapMergeRule>): String {
        val start = sourceCatalogId.trim()
        if (start.isEmpty()) return start
        val bySource = LinkedHashMap<String, String>()
        for (rule in merges) {
            val src = rule.sourceCatalogId.trim()
            val dst = rule.targetCatalogId.trim()
            if (src.isEmpty() || dst.isEmpty() || src == dst) continue
            bySource.putIfAbsent(src, dst)
        }
        val seen = LinkedHashSet<String>()
        var cur = start
        while (true) {
            if (!seen.add(cur)) {
                return start
            }
            val next = bySource[cur] ?: return cur
            cur = next
        }
    }

    fun withMerge(
        rules: InboxTriageUserRules,
        sourceId: String,
        targetId: String,
        sourceIsAnomaly: Boolean,
        targetIsAnomaly: Boolean,
        sourceIsUncategorized: Boolean,
        targetIsUncategorized: Boolean,
        sourceTitle: String,
        targetTitle: String,
    ): InboxTriageUserRules? {
        if (!canMerge(
                sourceId, targetId, sourceIsAnomaly, targetIsAnomaly,
                sourceIsUncategorized, targetIsUncategorized,
            )
        ) {
            return null
        }
        val source = sourceId.trim()
        val target = targetId.trim()
        val nextMerges = rules.merges.filterNot { it.sourceCatalogId.trim() == source }.toMutableList()
        nextMerges.add(
            InboxTriageHeapMergeRule(
                sourceCatalogId = source,
                targetCatalogId = target,
                sourceTitle = sourceTitle.trim(),
                targetTitle = targetTitle.trim(),
            ),
        )
        if (resolveTarget(source, nextMerges) == source) return null
        return rules.copy(merges = nextMerges)
    }

    /**
     * 把规则绑到眼前这批组上：组 ID 在场就用它；不在场则按压缩后的组名找同名组，改写成该组 ID。
     * 两头都认不到的规则原样返回（不生效，也不删）。没有改动时返回同一实例。
     */
    fun bindMergesToHeaps(
        merges: List<InboxTriageHeapMergeRule>,
        heaps: List<Pair<String, String>>,
    ): List<InboxTriageHeapMergeRule> {
        if (merges.isEmpty() || heaps.isEmpty()) return merges
        val ids = HashSet<String>(heaps.size)
        val idByTitle = HashMap<String, String>(heaps.size)
        for ((rawId, rawTitle) in heaps) {
            val id = rawId.trim()
            if (id.isEmpty()) continue
            ids.add(id)
            compactInboxTriageHeapLabel(rawTitle).takeIf { it.isNotEmpty() }?.let { idByTitle.putIfAbsent(it, id) }
        }
        fun bind(id: String, title: String): String {
            val trimmed = id.trim()
            if (trimmed in ids) return trimmed
            val key = compactInboxTriageHeapLabel(title)
            return if (key.isEmpty()) trimmed else idByTitle[key] ?: trimmed
        }
        var changed = false
        val bound = merges.map { rule ->
            val src = bind(rule.sourceCatalogId, rule.sourceTitle)
            val dst = bind(rule.targetCatalogId, rule.targetTitle)
            if (src == rule.sourceCatalogId && dst == rule.targetCatalogId) {
                rule
            } else {
                changed = true
                rule.copy(sourceCatalogId = src, targetCatalogId = dst)
            }
        }
        return if (changed) bound else merges
    }

    /** 给缺组名的规则按同 ID 的组补上组名（旧版规则只存了组 ID）。没有改动时返回同一实例。 */
    fun withRuleTitles(
        merges: List<InboxTriageHeapMergeRule>,
        heaps: List<InboxTriageHeapRecord>,
    ): List<InboxTriageHeapMergeRule> {
        if (merges.isEmpty() || heaps.isEmpty()) return merges
        if (merges.none { it.sourceTitle.isBlank() || it.targetTitle.isBlank() }) return merges
        val titleById = HashMap<String, String>(heaps.size)
        for (heap in heaps) {
            val id = heap.heapId.trim()
            val title = heap.title.trim()
            if (id.isNotEmpty() && title.isNotEmpty()) titleById.putIfAbsent(id, title)
        }
        var changed = false
        val filled = merges.map { rule ->
            val src = rule.sourceTitle.ifBlank { titleById[rule.sourceCatalogId.trim()].orEmpty() }
            val dst = rule.targetTitle.ifBlank { titleById[rule.targetCatalogId.trim()].orEmpty() }
            if (src == rule.sourceTitle && dst == rule.targetTitle) {
                rule
            } else {
                changed = true
                rule.copy(sourceTitle = src, targetTitle = dst)
            }
        }
        return if (changed) filled else merges
    }

    /** 缺组名的规则从 [titled]（分流库里的权威规则）同源同目标的那条抄组名。没有改动时返回同一实例。 */
    fun withTitlesFrom(
        merges: List<InboxTriageHeapMergeRule>,
        titled: List<InboxTriageHeapMergeRule>,
    ): List<InboxTriageHeapMergeRule> {
        if (merges.isEmpty() || titled.isEmpty()) return merges
        if (merges.none { it.sourceTitle.isBlank() || it.targetTitle.isBlank() }) return merges
        val byIds = titled.associateBy { it.sourceCatalogId.trim() to it.targetCatalogId.trim() }
        var changed = false
        val filled = merges.map { rule ->
            val match = byIds[rule.sourceCatalogId.trim() to rule.targetCatalogId.trim()] ?: return@map rule
            val src = rule.sourceTitle.ifBlank { match.sourceTitle }
            val dst = rule.targetTitle.ifBlank { match.targetTitle }
            if (src == rule.sourceTitle && dst == rule.targetTitle) {
                rule
            } else {
                changed = true
                rule.copy(sourceTitle = src, targetTitle = dst)
            }
        }
        return if (changed) filled else merges
    }

    fun withoutMerge(rules: InboxTriageUserRules, sourceId: String): InboxTriageUserRules {
        val source = sourceId.trim()
        return rules.copy(merges = rules.merges.filterNot { it.sourceCatalogId.trim() == source })
    }

    fun withIgnoredSurge(rules: InboxTriageUserRules, topic: String, seed: String = ""): InboxTriageUserRules {
        val name = topic.trim()
        if (name.isEmpty()) return rules
        if (rules.ignoredTopicSet().contains(name)) return rules
        return rules.copy(
            ignoredSurgeTopics = rules.ignoredSurgeTopics + name,
            ignoredSurgeSeeds = if (seed.isBlank()) rules.ignoredSurgeSeeds else rules.ignoredSurgeSeeds + (name to seed),
        )
    }

    fun withoutIgnoredSurge(rules: InboxTriageUserRules, topic: String): InboxTriageUserRules {
        val name = topic.trim()
        return rules.copy(
            ignoredSurgeTopics = rules.ignoredSurgeTopics.filterNot { it.trim() == name },
            ignoredSurgeSeeds = rules.ignoredSurgeSeeds - name,
        )
    }

    fun withFollowedHeap(rules: InboxTriageUserRules, title: String): InboxTriageUserRules {
        val name = title.trim()
        if (name.isEmpty() || rules.followedTitleSet().contains(name)) return rules
        return rules.copy(followedHeapTitles = rules.followedHeapTitles + name)
    }

    fun withoutFollowedHeap(rules: InboxTriageUserRules, title: String): InboxTriageUserRules {
        val name = title.trim()
        if (name.isEmpty()) return rules
        return rules.copy(followedHeapTitles = rules.followedHeapTitles.filterNot { it.trim() == name })
    }

    fun withMemberPlacement(
        rules: InboxTriageUserRules,
        link: String,
        targetTitle: String,
    ): InboxTriageUserRules {
        val article = link.trim()
        val title = targetTitle.trim()
        if (article.isEmpty() || title.isEmpty()) return rules
        val kept = rules.memberPlacements.filterNot { it.link.trim() == article }
        return rules.copy(
            memberPlacements = kept + InboxTriageMemberPlacement(article, title),
        )
    }

    fun applyMemberPlacements(
        records: List<InboxTriageHeapRecord>,
        placements: List<InboxTriageMemberPlacement>,
    ): List<InboxTriageHeapRecord> {
        var current = records
        for (placement in placements) {
            val article = placement.link.trim()
            val title = placement.targetTitle.trim()
            if (article.isEmpty() || title.isEmpty()) continue
            val target = current.firstOrNull { it.title.trim() == title } ?: continue
            val source = current.firstOrNull { record -> record.members.any { it.link == article } } ?: continue
            if (source.heapId == target.heapId) continue
            val bucket = source.members.first { it.link == article }.bucket
            current = moveMember(
                records = current,
                link = article,
                sourceHeapId = source.heapId,
                targetHeapId = target.heapId,
                targetTitle = target.title,
                targetIsAnomaly = false,
                bucket = bucket,
            )
        }
        return current
    }

    fun applyMergesToRecords(
        records: List<InboxTriageHeapRecord>,
        rawMerges: List<InboxTriageHeapMergeRule>,
    ): List<InboxTriageHeapRecord> {
        if (rawMerges.isEmpty() || records.isEmpty()) return records
        val merges = bindMergesToHeaps(rawMerges, records.map { it.heapId to it.title })
        val present = records.map { it.heapId.trim() }.filter { it.isNotEmpty() }.toSet()
        val movedInto = HashMap<String, MutableList<InboxTriageHeapMember>>()
        val drop = HashSet<String>()
        for (record in records) {
            val id = record.heapId.trim()
            if (id.isEmpty()) continue
            val dest = resolveTarget(id, merges)
            if (dest == id || dest !in present) continue
            drop.add(id)
            val bucket = movedInto.getOrPut(dest) { ArrayList() }
            for (member in record.members) {
                if (member.link.isNotBlank()) bucket.add(member)
            }
        }
        if (drop.isEmpty()) return records
        return records.mapNotNull { record ->
            val id = record.heapId.trim()
            if (id in drop) return@mapNotNull null
            val extra = movedInto[id] ?: return@mapNotNull record
            val seen = HashSet<String>()
            val members = ArrayList<InboxTriageHeapMember>(record.members.size + extra.size)
            for (member in record.members + extra) {
                val link = member.link
                if (link.isBlank() || !seen.add(link)) continue
                members.add(member)
            }
            record.copy(members = members)
        }
    }

    fun applyMergesToVisible(
        heaps: List<HomeTopicVisibleHeap>,
        rawMerges: List<InboxTriageHeapMergeRule>,
    ): List<HomeTopicVisibleHeap> {
        if (rawMerges.isEmpty() || heaps.isEmpty()) return heaps
        val merges = bindMergesToHeaps(
            rawMerges,
            heaps.filter { !it.isAnomaly && !it.isUncategorized }.map { it.heapId to it.title },
        )
        val present = heaps.map { it.heapId.trim() }.filter { it.isNotEmpty() }.toSet()
        val extraArticles = HashMap<String, MutableList<HomeTopicHeapArticle>>()
        val drop = HashSet<String>()
        val byId = heaps.associateBy { it.heapId.trim() }
        for (heap in heaps) {
            val id = heap.heapId.trim()
            if (id.isEmpty() || heap.isAnomaly || heap.isUncategorized) continue
            val dest = resolveTarget(id, merges)
            if (dest == id || dest !in present) continue
            val destHeap = byId[dest] ?: continue
            if (destHeap.isAnomaly || destHeap.isUncategorized) continue
            drop.add(id)
            extraArticles.getOrPut(dest) { ArrayList() }.addAll(heap.articles)
        }
        if (drop.isEmpty()) return heaps
        return heaps.mapNotNull { heap ->
            val id = heap.heapId.trim()
            if (id in drop) return@mapNotNull null
            val extra = extraArticles[id] ?: return@mapNotNull heap
            val seen = HashSet<String>()
            val articles = ArrayList<HomeTopicHeapArticle>(heap.articles.size + extra.size)
            for (article in heap.articles + extra) {
                val link = article.item.link
                if (link.isBlank() || !seen.add(link)) continue
                articles.add(article)
            }
            heap.withMergedArticles(articles)
        }
    }

    fun filterIgnoredSurges(
        alerts: List<AnomalyAlert>,
        rules: InboxTriageUserRules,
    ): List<AnomalyAlert> {
        if (alerts.isEmpty() || rules.ignoredSurgeTopics.isEmpty()) return alerts
        return alerts.filterNot { alert ->
            alert.kind == AnomalyAlert.Kind.SURGE &&
                rules.ignoresSurge(AnomalyAlertText.extractedSurgeTopic(alert.text), alert.seed)
        }
    }

    /** 更换分组的目标只能是普通组或未分类。异常组不能当目标，点原组不动。 */
    fun canMoveMember(sourceHeapId: String?, targetHeapId: String, targetIsAnomaly: Boolean): Boolean {
        val source = sourceHeapId?.trim().orEmpty()
        val target = targetHeapId.trim()
        return source.isNotEmpty() && target.isNotEmpty() && !targetIsAnomaly && target != source
    }

    fun moveMember(
        records: List<InboxTriageHeapRecord>,
        link: String,
        sourceHeapId: String,
        targetHeapId: String,
        targetTitle: String,
        targetIsAnomaly: Boolean,
        bucket: String,
    ): List<InboxTriageHeapRecord> {
        val articleLink = link.trim()
        val targetId = targetHeapId.trim()
        if (articleLink.isEmpty() || !canMoveMember(sourceHeapId, targetId, targetIsAnomaly)) return records
        val member = InboxTriageHeapMember(articleLink, bucket.ifBlank { "SKIP" })
        val stripped = records.map { record ->
            record.copy(members = record.members.filter { it.link != articleLink })
        }
        val index = stripped.indexOfFirst { it.heapId == targetId }
        val placed = if (index >= 0) {
            stripped.mapIndexed { i, record ->
                if (i == index) record.copy(members = record.members + member) else record
            }
        } else {
            stripped + InboxTriageHeapRecord(
                heapId = targetId,
                title = targetTitle.ifBlank { targetId },
                members = listOf(member),
            )
        }
        return placed.filter { it.members.isNotEmpty() }
    }

    /**
     * 用户手写的分组名。比模型编目的 [EventPhraseTopicMaxChars] 字更宽，仍拒绝空名、未分类和压缩后撞上别的组。
     * 整组更名保留 heapId，只改标题，并改写关注、合并规则和单篇落点里的旧组名，
     * 下一轮分流种子从分组记录读到新名字。
     */
    const val UserHeapTitleMaxChars = 32

    fun userHeapTitleError(
        title: String,
        records: List<InboxTriageHeapRecord>,
        ignoreHeapId: String? = null,
    ): String? {
        val name = title.trim()
        if (name.isEmpty()) return "请输入分组名称"
        if (name.length > UserHeapTitleMaxChars) return "分组名称过长"
        if (name == UNCATEGORIZED_HEAP_TITLE) return "不能使用这个名称"
        val key = compactInboxTriageHeapLabel(name)
        if (key.isEmpty()) return "不能使用这个名称"
        val ignore = ignoreHeapId?.trim().orEmpty()
        val clash = records.any { record ->
            record.heapId != ignore && compactInboxTriageHeapLabel(record.title) == key
        }
        return if (clash) "已有同名分组" else null
    }

    fun existingHeapIdForTitle(records: List<InboxTriageHeapRecord>, title: String): String? {
        val key = compactInboxTriageHeapLabel(title)
        if (key.isEmpty()) return null
        return records.firstOrNull { compactInboxTriageHeapLabel(it.title) == key }?.heapId
    }

    fun allocateNamedHeapId(title: String, taken: Set<String>): String? {
        val compact = compactInboxTriageHeapLabel(title).take(24)
        if (compact.isEmpty()) return null
        val base = "t-$compact"
        if (base != UNCATEGORIZED_HEAP_ID && base !in taken) return base
        var suffix = 2
        while (suffix < 100) {
            val candidate = "$base-$suffix"
            if (candidate !in taken) return candidate
            suffix += 1
        }
        return null
    }

    fun renameNamedHeap(
        records: List<InboxTriageHeapRecord>,
        rules: InboxTriageUserRules,
        heapId: String,
        newTitle: String,
    ): Pair<List<InboxTriageHeapRecord>, InboxTriageUserRules>? {
        val id = heapId.trim()
        val title = newTitle.trim()
        if (id.isEmpty() || id == UNCATEGORIZED_HEAP_ID) return null
        if (userHeapTitleError(title, records, ignoreHeapId = id) != null) return null
        val current = records.firstOrNull { it.heapId == id } ?: return null
        if (current.title.trim() == title) return records to withLockedHeapTitle(rules, id, title)
        val oldTitle = current.title.trim()
        val oldKey = compactInboxTriageHeapLabel(oldTitle)
        val nextRecords = records.map { record ->
            if (record.heapId == id) record.copy(title = title) else record
        }
        val rewritten = rewriteRulesForRenamedHeap(rules, id, oldTitle, oldKey, title)
        return nextRecords to withLockedHeapTitle(rewritten, id, title)
    }

    private fun rewriteRulesForRenamedHeap(
        rules: InboxTriageUserRules,
        heapId: String,
        oldTitle: String,
        oldKey: String,
        newTitle: String,
    ): InboxTriageUserRules {
        fun matches(label: String): Boolean {
            val trimmed = label.trim()
            if (trimmed.isEmpty()) return false
            if (trimmed == oldTitle) return true
            val key = compactInboxTriageHeapLabel(trimmed)
            return oldKey.isNotEmpty() && key == oldKey
        }
        val followed = rules.followedHeapTitles.map { if (matches(it)) newTitle else it }.distinct()
        val placements = rules.memberPlacements.map { placement ->
            if (matches(placement.targetTitle)) placement.copy(targetTitle = newTitle) else placement
        }
        val merges = rules.merges.map { rule ->
            val sourceTitle = if (rule.sourceCatalogId.trim() == heapId || matches(rule.sourceTitle)) {
                newTitle
            } else {
                rule.sourceTitle
            }
            val targetTitle = if (rule.targetCatalogId.trim() == heapId || matches(rule.targetTitle)) {
                newTitle
            } else {
                rule.targetTitle
            }
            if (sourceTitle == rule.sourceTitle && targetTitle == rule.targetTitle) {
                rule
            } else {
                rule.copy(sourceTitle = sourceTitle, targetTitle = targetTitle)
            }
        }
        return rules.copy(
            followedHeapTitles = followed,
            memberPlacements = placements,
            merges = merges,
        )
    }

    fun withLockedHeapTitle(
        rules: InboxTriageUserRules,
        heapId: String,
        title: String,
    ): InboxTriageUserRules {
        val id = heapId.trim()
        val name = title.trim()
        if (id.isEmpty() || name.isEmpty() || id == UNCATEGORIZED_HEAP_ID) return rules
        val kept = rules.lockedHeapTitles.filterNot { it.heapId.trim() == id }
        val next = kept + InboxTriageLockedHeapTitle(id, name)
        return if (next == rules.lockedHeapTitles) rules else rules.copy(lockedHeapTitles = next)
    }

    /** 旧配置包没有锁组名字段时保留本机；包里带了这个字段就用包里的，空列表表示明确清空。 */
    fun inboxUserRulesFromImport(
        local: InboxTriageUserRules,
        merges: List<InboxTriageHeapMergeRule>? = null,
        ignoredSurgeTopics: List<String>? = null,
        followedHeapTitles: List<String>? = null,
        memberPlacements: List<InboxTriageMemberPlacement>? = null,
        lockedHeapTitles: List<InboxTriageLockedHeapTitle>? = null,
        ignoredSurgeSeeds: Map<String, String>? = null,
    ): InboxTriageUserRules = InboxTriageUserRules(
        merges = merges ?: local.merges,
        ignoredSurgeTopics = ignoredSurgeTopics ?: local.ignoredSurgeTopics,
        followedHeapTitles = followedHeapTitles ?: local.followedHeapTitles,
        memberPlacements = memberPlacements ?: local.memberPlacements,
        lockedHeapTitles = lockedHeapTitles ?: local.lockedHeapTitles,
        ignoredSurgeSeeds = ignoredSurgeSeeds ?: local.ignoredSurgeSeeds,
    )

    /**
     * 分流结果落盘前把用户组名写回去。
     * 同一组编号仍在时，只改回用户起的名字。
     * 编号被整表换掉时，成员多数落进的那一组改回用户的编号和名字，不把名字收成模型的短名。
     */
    fun restoreUserLockedHeapTitles(
        previous: List<InboxTriageHeapRecord>,
        merged: List<InboxTriageHeapRecord>,
        locks: List<InboxTriageLockedHeapTitle>,
    ): List<InboxTriageHeapRecord> {
        if (locks.isEmpty() || merged.isEmpty()) return merged
        var records = merged
        for (lock in locks) {
            val id = lock.heapId.trim()
            val title = lock.title.trim()
            if (id.isEmpty() || title.isEmpty() || id == UNCATEGORIZED_HEAP_ID) continue
            val index = records.indexOfFirst { it.heapId == id }
            if (index >= 0) {
                if (records[index].title != title) {
                    val next = records.toMutableList()
                    next[index] = records[index].copy(title = title)
                    records = next
                }
                continue
            }
            val previousMembers = previous.firstOrNull { it.heapId == id }
                ?.members
                ?.map { it.link }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty()
            if (previousMembers.isEmpty()) continue
            var hostIndex = -1
            var hostOverlap = 0
            for (i in records.indices) {
                val hostId = records[i].heapId.trim()
                if (hostId == UNCATEGORIZED_HEAP_ID) continue
                if (locks.any { it.heapId.trim() == hostId && it.heapId.trim() != id }) continue
                val overlap = records[i].members.count { it.link in previousMembers }
                if (overlap > hostOverlap) {
                    hostOverlap = overlap
                    hostIndex = i
                }
            }
            if (hostIndex < 0 || hostOverlap * 2 < previousMembers.size) continue
            val next = records.toMutableList()
            next[hostIndex] = records[hostIndex].copy(heapId = id, title = title)
            records = next
        }
        return collapseLockedHeapIds(records)
    }

    private fun collapseLockedHeapIds(records: List<InboxTriageHeapRecord>): List<InboxTriageHeapRecord> {
        val out = LinkedHashMap<String, InboxTriageHeapRecord>()
        val order = ArrayList<String>()
        for (record in records) {
            val id = record.heapId.trim()
            if (id.isEmpty()) continue
            val previous = out[id]
            if (previous == null) {
                out[id] = record.copy(heapId = id)
                order.add(id)
                continue
            }
            val seen = previous.members.map { it.link }.toMutableSet()
            val members = previous.members.toMutableList()
            for (member in record.members) {
                if (member.link.isBlank() || !seen.add(member.link)) continue
                members.add(member)
            }
            out[id] = previous.copy(members = members)
        }
        return order.map { out.getValue(it) }
    }
}
