package com.xmankevin.lightspot.data.insight.anomaly
import com.xmankevin.lightspot.data.model.FeedItem

/** 端侧 AI 分流：纯规则生成 ANOMALY 条（零额外 Main 推理）。 */
object AnomalyAlertRuleBuilder {

    fun buildDeterministicAnomalyAlerts(
        compact: List<FeedItem>,
        summary: AnomalyStatsSummary,
    ): List<AnomalyAlert> {
        if (!summary.hasAnyMutation || compact.size < AnomalyAlertConstraints.MIN_BATCH_SIZE) {
            return emptyList()
        }
        val collected = mutableListOf<AnomalyAlert>()
        val seenSignatures = HashSet<String>()

        fun tryAdd(
            kind: AnomalyAlert.Kind,
            text: String,
            evidenceIndices: List<Int>,
            searchQuery: String? = null,
        ) {
            if (text.isBlank() || text.length > AnomalyAlertConstraints.TEXT_MAX_LEN) return
            // 辟谣、反转组名引的是标题里的原话，谣言本身常带「可能」「疑似」，不能因此丢组。
            if (kind == AnomalyAlert.Kind.SURGE && AnomalyAlertConstraints.textContainsUncertainty(text)) return
            val items = evidenceIndices.mapNotNull { idx -> compact.getOrNull(idx) }
            val links = items.map { it.link }.filter { it.isNotBlank() }.distinct()
            if (links.isEmpty()) return
            val query = searchQuery?.trim().orEmpty().ifBlank {
                AnomalySearchQueryPolicy.fromEvidenceTitles(items.map { it.title })
            }
            val signatureText = if (
                kind == AnomalyAlert.Kind.DEBUNK || kind == AnomalyAlert.Kind.REVERSAL
            ) {
                "$text $query"
            } else {
                text
            }
            val alert = AnomalyAlert(
                text = text,
                kind = kind,
                evidenceLinks = links,
                signature = AnomalyAlert.computeSignature(signatureText, kind, links),
                searchQuery = query,
            )
            if (seenSignatures.add(alert.signature)) {
                collected += alert
            }
        }

        if (summary.reversalHits > 0) {
            val claimed = compact.mapIndexedNotNull { idx, item ->
                val claim = AnomalyReversalTitlePolicy.claimOf(item.title) ?: return@mapIndexedNotNull null
                idx to claim
            }
            val clusters = AnomalyReversalTitlePolicy.clusterByClaim(claimed)
            val debunkSet = clusters.flatMap { it.indices }.toSet()
            for (cluster in clusters) {
                tryAdd(
                    AnomalyAlert.Kind.DEBUNK,
                    AnomalyAlertText.debunkTitle(cluster.claim),
                    cluster.indices,
                    searchQuery = AnomalyReversalTitlePolicy.searchQuery(cluster.claim),
                )
            }
            val reversals = compact.mapIndexedNotNull { idx, item ->
                if (idx in debunkSet) return@mapIndexedNotNull null
                val matter = AnomalyReversalTitlePolicy.matterOf(item.title) ?: return@mapIndexedNotNull null
                idx to matter
            }
            for (cluster in AnomalyReversalTitlePolicy.clusterByClaim(reversals)) {
                tryAdd(
                    AnomalyAlert.Kind.REVERSAL,
                    AnomalyAlertText.reversalTitle(cluster.claim),
                    cluster.indices,
                    searchQuery = cluster.claim,
                )
            }
        }

        for (topic in summary.surgingTopics) {
            val indices = AnomalyStatsEngine.findSurgeEvidenceIndices(compact, topic.token)
            if (indices.isEmpty()) continue
            tryAdd(AnomalyAlert.Kind.SURGE, AnomalyAlertText.surgeTitle(topic.token), indices)
        }

        return collected
    }
}
