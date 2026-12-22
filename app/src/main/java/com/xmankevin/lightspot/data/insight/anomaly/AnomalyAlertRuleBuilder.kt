package com.xmankevin.lightspot.data.insight.anomaly
import com.xmankevin.lightspot.data.model.FeedItem

/** 规则圈出的一组异常资讯，还没有主题。[seed] 是标题里的原话，只用来认组和检索，不直接上屏。 */
internal data class AnomalyTopicCandidate(
    val kind: AnomalyAlert.Kind,
    val seed: String,
    val evidence: List<FeedItem>,
    val searchQuery: String,
)

/** 规则只负责圈出哪些资讯是一组异常；主题由分流运行器让模型起，起不出合格主题的不成组。 */
internal object AnomalyAlertRuleBuilder {

    fun candidates(compact: List<FeedItem>, summary: AnomalyStatsSummary): List<AnomalyTopicCandidate> {
        if (!summary.hasAnyMutation || compact.size < AnomalyAlertConstraints.MIN_BATCH_SIZE) {
            return emptyList()
        }
        val collected = mutableListOf<AnomalyTopicCandidate>()

        fun add(kind: AnomalyAlert.Kind, seed: String, indices: List<Int>, searchQuery: String? = null) {
            // 辟谣、反转引的是标题里的原话，谣言本身常带「可能」「疑似」，不能因此丢组。
            if (kind == AnomalyAlert.Kind.SURGE && AnomalyAlertConstraints.textContainsUncertainty(seed)) return
            val items = indices.mapNotNull(compact::getOrNull).filter { it.link.isNotBlank() }.distinctBy { it.link }
            if (items.isEmpty()) return
            val query = searchQuery?.trim().orEmpty().ifBlank {
                AnomalySearchQueryPolicy.fromEvidenceTitles(items.map { it.title })
            }
            collected += AnomalyTopicCandidate(kind, seed, items, query)
        }

        if (summary.reversalHits > 0) {
            val claimed = compact.mapIndexedNotNull { idx, item ->
                AnomalyReversalTitlePolicy.claimOf(item.title)?.let { idx to it }
            }
            val debunked = claimed.mapTo(HashSet()) { it.first }
            for (cluster in AnomalyReversalTitlePolicy.clusterByClaim(claimed)) {
                val query = AnomalyReversalTitlePolicy.searchQuery(cluster.claim)
                add(AnomalyAlert.Kind.DEBUNK, cluster.claim, cluster.indices, query)
            }
            val reversals = compact.mapIndexedNotNull { idx, item ->
                if (idx in debunked) return@mapIndexedNotNull null
                AnomalyReversalTitlePolicy.matterOf(item.title)?.let { idx to it }
            }
            for (cluster in AnomalyReversalTitlePolicy.clusterByClaim(reversals)) {
                add(AnomalyAlert.Kind.REVERSAL, cluster.claim, cluster.indices, cluster.claim)
            }
        }
        for (topic in summary.surgingTopics) {
            val indices = AnomalyStatsEngine.findSurgeEvidenceIndices(compact, topic.token)
            add(AnomalyAlert.Kind.SURGE, topic.token, indices)
        }
        return collected
    }

    /** [topics] 是候选下标到合格主题。没有主题的候选不成组；同类同主题的合成一组。 */
    fun alerts(candidates: List<AnomalyTopicCandidate>, topics: Map<Int, String>): List<AnomalyAlert> =
        candidates.withIndex()
            .filter { it.index in topics }
            .groupBy { it.value.kind to topics.getValue(it.index) }
            .map { (key, group) ->
                val (kind, topic) = key
                val lead = group.first().value
                val links = group.flatMap { it.value.evidence }.map { it.link }.distinct()
                val identity = AnomalyAlertText.title(AnomalyAlertText.identityCore(lead.seed), kind)
                AnomalyAlert(
                    text = AnomalyAlertText.title(topic, kind),
                    kind = kind,
                    evidenceLinks = links,
                    signature = AnomalyAlert.computeSignature(
                        if (kind == AnomalyAlert.Kind.SURGE) identity else "$identity ${lead.searchQuery}",
                        kind,
                        links,
                    ),
                    searchQuery = lead.searchQuery,
                    seed = lead.seed,
                )
            }
            .distinctBy { it.signature }
}
