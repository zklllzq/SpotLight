package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Debug调试页里注入和正式列表相同的异常组。只在调试源集里。
 * 三种标题都走正式模板，主题也要过正式验收，否则不会显示。
 */
internal enum class DebugInboxAnomalyScenario {
    SURGE,
    REVERSAL,
    DEBUNK,
    CLEAR,
}

/**
 * 用当前信息流 link 构造可已读、可忽略的调试异常组（签名走正式 [AnomalyAlert.computeSignature]）。
 * 前几条证据直接用列表里的资讯链接，这样不用新按钮也能点进已有资讯。
 */
internal fun buildDebugInboxAnomalyAlerts(
    scenario: DebugInboxAnomalyScenario,
    evidenceLinks: List<String>,
    evidenceTitles: List<String> = emptyList(),
): List<AnomalyAlert> {
    val links = evidenceLinks.filter { it.isNotBlank() }.distinct().take(3)
    if (scenario == DebugInboxAnomalyScenario.CLEAR || links.isEmpty()) return emptyList()
    val (topic, kind) = when (scenario) {
        DebugInboxAnomalyScenario.CLEAR -> return emptyList()
        DebugInboxAnomalyScenario.SURGE ->
            "调试骤增" to AnomalyAlert.Kind.SURGE
        DebugInboxAnomalyScenario.REVERSAL ->
            "调试结论变化" to AnomalyAlert.Kind.REVERSAL
        DebugInboxAnomalyScenario.DEBUNK ->
            "调试说法不成立" to AnomalyAlert.Kind.DEBUNK
    }
    val text = AnomalyAlertText.title(topic, kind)
    val sources = debugEvidence(links, evidenceTitles)
    return listOf(
        AnomalyAlert(
            text = text,
            kind = kind,
            evidenceLinks = links,
            signature = AnomalyAlert.computeSignature(text, kind, links),
            evidenceSources = sources,
            timeline = debugTimeline(sources),
            enrichState = AnomalyAlert.EnrichState.ENRICHED,
        ),
    )
}

private fun debugEvidence(
    links: List<String>,
    titles: List<String>,
): List<AnomalyAlert.EvidenceSource> {
    val local = links.mapIndexed { index, link ->
        val title = titles.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() } ?: "本地资讯 ${index + 1}"
        AnomalyAlert.EvidenceSource(
            host = debugHost(link),
            title = title,
            url = link,
            trustScore = 3,
        )
    }
    val extra = listOf(
        AnomalyAlert.EvidenceSource("bbc.com", "另一家的后续说明", "https://www.bbc.com/debug-evidence", 2),
        AnomalyAlert.EvidenceSource("thepaper.cn", "更早的公开记录", "https://www.thepaper.cn/debug-evidence", 1),
        AnomalyAlert.EvidenceSource("example.com", "尚未对上的外网报道", "https://example.com/debug-evidence", 0),
        AnomalyAlert.EvidenceSource("reuters.com", "补充的外电", "https://www.reuters.com/debug-evidence", 2),
    )
    return (local + extra).take(5)
}

private fun debugTimeline(sources: List<AnomalyAlert.EvidenceSource>): List<AnomalyAlert.TimelinePoint> {
    val labels = listOf("3 小时前", "今天", "昨日", "3 月 10 日", "2025-03-01")
    return sources.mapIndexed { index, source ->
        AnomalyAlert.TimelinePoint(
            dateOrRelTime = labels[index],
            summary = source.title,
            sourceHost = source.host,
            url = source.url,
        )
    }
}

private fun debugHost(link: String): String = runCatching {
    java.net.URI(link.trim()).host?.removePrefix("www.")?.lowercase()
}.getOrNull()?.takeIf { it.isNotEmpty() } ?: "local"

/** 向首页 AI 分流列表注入异常组。只活在这次进程里，不落盘。 */
internal fun HomeViewModel.debugInjectInboxAnomalyScenarioImpl(scenario: DebugInboxAnomalyScenario) {
    viewModelScope.launch {
        if (scenario == DebugInboxAnomalyScenario.CLEAR) {
            _inboxTriageUiState.update { it.copy(debugInjectedAlerts = emptyList()) }
            syncVisibleHeapsFromCurrentFeed(allowReorder = true)
            showDisplayToast(deps.process.appContext, "已清空异常组调试注入")
            return@launch
        }
        val feedItems = feedItemsForWork()
        val injected = buildDebugInboxAnomalyAlerts(
            scenario,
            feedItems.map { it.link },
            feedItems.map { it.title },
        )
        if (injected.isEmpty()) {
            showDisplayToast(deps.process.appContext, "信息流为空，无法注入异常组")
            return@launch
        }
        if (!isInboxTriageCapabilityEnabledNow()) {
            showDisplayToast(deps.process.appContext, "AI 分流已关闭，无法注入异常组")
            return@launch
        }
        val signatures = injected.map { it.signature }.toSet()
        val currentRules = _inboxTriageUiState.value.userRules
        val surgeTopic = if (scenario == DebugInboxAnomalyScenario.SURGE) {
            AnomalyAlertText.extractedSurgeTopic(injected.first().text)
        } else {
            null
        }
        val rules = if (surgeTopic.isNullOrBlank()) {
            currentRules
        } else {
            InboxTriageHeapUserPolicy.withoutIgnoredSurge(currentRules, surgeTopic)
        }
        _inboxTriageUiState.update {
            it.copy(
                debugInjectedAlerts = injected,
                anomalyReadSignatures = it.anomalyReadSignatures - signatures,
                listMode = HomeFeedListMode.AI,
                userRules = rules,
            )
        }
        syncVisibleHeapsFromCurrentFeed(allowReorder = true)
        if (rules != currentRules) {
            viewModelScope.launch(ioDispatcher) {
                runCatching { deps.process.inboxTriageDataStore.setUserRules(rules) }
            }
        }
        viewModelScope.launch(ioDispatcher) {
            runCatching { deps.process.inboxTriageDataStore.setHomeListMode(HomeFeedListMode.AI) }
        }
        val tip = when (scenario) {
            DebugInboxAnomalyScenario.CLEAR -> "已清空异常组调试注入"
            DebugInboxAnomalyScenario.SURGE -> "已注入：话题骤增"
            DebugInboxAnomalyScenario.REVERSAL -> "已注入：结论反转"
            DebugInboxAnomalyScenario.DEBUNK -> "已注入：辟谣"
        }
        showDisplayToast(deps.process.appContext, tip)
    }
}
