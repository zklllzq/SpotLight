package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_TITLE
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/** [mergedFromHeapId] 只在这篇所在的组被并进别的组时有值，取消合并后靠它回到原组。 */
data class ReadingFactHeapIdentity(
    val heapId: String = "",
    val heapTitle: String = "",
    val mergedFromHeapId: String = "",
)

fun namedHeapIdentityForReadingFact(heapId: String?, heapTitle: String?): ReadingFactHeapIdentity {
    val id = heapId?.trim().orEmpty()
    val title = heapTitle?.trim().orEmpty()
    if (id.isEmpty() || title.isEmpty()) return ReadingFactHeapIdentity()
    if (id == UNCATEGORIZED_HEAP_ID || title == UNCATEGORIZED_HEAP_TITLE) return ReadingFactHeapIdentity()
    return ReadingFactHeapIdentity(heapId = id, heapTitle = title)
}

/** 当前分流组按文章和组编号建好的索引，已套用合并规则。关页写入、组变更回写、升级补组名和匹配取当前组名共用。 */
data class ReadingFactHeapLookup(
    private val heapIdByLink: Map<String, String>,
    private val namedById: Map<String, ReadingFactHeapIdentity>,
    private val merges: List<InboxTriageHeapMergeRule>,
) {
    /** 还在当前分组里就用当前组；已经离开列表的按记下的组编号跟着更名、合并和取消合并走。 */
    fun identityFor(link: String, previous: ReadingFactHeapIdentity): ReadingFactHeapIdentity {
        val currentId = heapIdByLink[link]
        if (currentId != null) return resolved(currentId) ?: ReadingFactHeapIdentity()
        val origin = previous.mergedFromHeapId.trim().ifEmpty { previous.heapId.trim() }
        if (origin.isEmpty()) return previous
        return resolved(origin) ?: previous
    }

    /** 只含具名组；「未分类」和空组名不出现。 */
    fun namedTitleByLink(): Map<String, String> = buildMap {
        heapIdByLink.forEach { (link, heapId) ->
            resolved(heapId)?.let { put(link, it.heapTitle) }
        }
    }

    private fun resolved(heapId: String): ReadingFactHeapIdentity? {
        val target = InboxTriageHeapUserPolicy.resolveTarget(heapId, merges)
        val merged = if (target == heapId) null else namedById[target]
        return merged?.copy(mergedFromHeapId = heapId) ?: namedById[heapId]
    }
}

fun readingFactHeapLookup(
    heaps: List<InboxTriageHeapRecord>,
    merges: List<InboxTriageHeapMergeRule> = emptyList(),
): ReadingFactHeapLookup {
    val heapIdByLink = HashMap<String, String>()
    val namedById = HashMap<String, ReadingFactHeapIdentity>()
    heaps.forEach { heap ->
        val id = heap.heapId.trim()
        heap.members.forEach { member ->
            if (member.link.isNotBlank()) heapIdByLink.putIfAbsent(member.link, id)
        }
        val named = namedHeapIdentityForReadingFact(id, heap.title)
        if (named.heapId.isNotEmpty()) namedById.putIfAbsent(id, named)
    }
    // 绑到眼前这批组的规则在前；原规则留在后面，让源组已经不在场的历史阅读也找得到目标组。
    val bound = InboxTriageHeapUserPolicy.bindMergesToHeaps(merges, heaps.map { it.heapId to it.title })
    return ReadingFactHeapLookup(heapIdByLink, namedById, (bound + merges).distinct())
}

suspend fun loadReadingFactHeapLookup(inboxTriage: InboxTriageDataStore): ReadingFactHeapLookup =
    readingFactHeapLookup(
        heaps = inboxTriage.loadHomeHeapRecords(),
        merges = inboxTriage.getUserRules().merges,
    )

val AiProfileReadingFactRecord.heapIdentity: ReadingFactHeapIdentity
    get() = ReadingFactHeapIdentity(heapId, heapTitle, mergedFromHeapId)

fun AiProfileReadingFactRecord.withHeapIdentity(identity: ReadingFactHeapIdentity): AiProfileReadingFactRecord =
    if (identity == heapIdentity) {
        this
    } else {
        copy(
            heapId = identity.heapId,
            heapTitle = identity.heapTitle,
            mergedFromHeapId = identity.mergedFromHeapId,
        )
    }

/** 只改组编号和组名；标题、停留、深度不动。 */
fun rewriteReadingFactsForCurrentHeaps(
    facts: List<AiProfileReadingFactRecord>,
    lookup: ReadingFactHeapLookup,
): List<AiProfileReadingFactRecord> = facts.map { fact ->
    fact.withHeapIdentity(lookup.identityFor(fact.link, fact.heapIdentity))
}
