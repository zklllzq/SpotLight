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

        fun tryAdd(kind: AnomalyAlert.Kind, text: String, evidenceIndices: List<Int>) {
            if (collected.size >= AnomalyAlertConstraints.MAX_ALERTS) return
            if (text.isBlank() || text.length > AnomalyAlertConstraints.TEXT_MAX_LEN) return
            if (AnomalyAlertConstraints.textContainsUncertainty(text)) return
            val items = evidenceIndices.mapNotNull { idx -> compact.getOrNull(idx) }
            val links = items.map { it.link }.filter { it.isNotBlank() }.distinct()
            if (links.isEmpty()) return
            val alert = AnomalyAlert(
                text = text,
                kind = kind,
                evidenceLinks = links,
                signature = AnomalyAlert.computeSignature(text, kind, links),
                searchQuery = AnomalySearchQueryPolicy.fromEvidenceTitles(items.map { it.title }),
            )
            if (seenSignatures.add(alert.signature)) {
                collected += alert
            }
        }

        if (summary.reversalHits > 0) {
            val indices = AnomalyStatsEngine.findReversalEvidenceIndices(compact)
            if (indices.isNotEmpty()) {
                val hasDebunk = indices.any { idx ->
                    compact.getOrNull(idx)?.title?.contains("辟谣") == true
                }
                val kind = if (hasDebunk) AnomalyAlert.Kind.DEBUNK else AnomalyAlert.Kind.REVERSAL
                val text = if (hasDebunk) "本批出现辟谣相关报道" else "本批出现结论反转信号"
                tryAdd(kind, text, indices)
            }
        }

        for (topic in summary.surgingTopics) {
            if (collected.size >= AnomalyAlertConstraints.MAX_ALERTS) break
            val indices = AnomalyStatsEngine.findSurgeEvidenceIndices(compact, topic.token)
            if (indices.isEmpty()) continue
            tryAdd(AnomalyAlert.Kind.SURGE, AnomalyAlertText.surgeTitle(topic.token), indices)
        }

        return collected
    }
}
