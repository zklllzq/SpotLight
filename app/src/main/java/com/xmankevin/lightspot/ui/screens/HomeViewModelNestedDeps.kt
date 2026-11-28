package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.llm.summary.SummaryState
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.HomeFeedFilterPeek
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/** 冷启动快照：值对象，不是服务定位器。 */
data class HomeColdStartSnapshot(
    val coldStartFeedSectionsSeed: Pair<List<Pair<String, List<FeedItem>>>, List<String>>? = null,
    val coldStartFeedItems: List<FeedItem> = emptyList(),
    val coldStartFormattedTitles: Map<String, String> = emptyMap(),
    val coldStartHomeListMode: HomeFeedListMode = HomeFeedListMode.ORDINARY,
    val coldStartHeapRecords: List<InboxTriageHeapRecord> = emptyList(),
    val coldStartAnomalyAlerts: List<AnomalyAlert> = emptyList(),
    val coldStartAnomalyReadSignatures: Set<String> = emptySet(),
    val coldStartInboxRestoreReady: Boolean = false,
    val coldStartLastAutoBumpKey: String? = null,
    val coldStartSummary: SummaryState = SummaryState(),
    val coldStartHeapMemberItems: List<FeedItem> = emptyList(),
    val coldStartHomeFeedFilter: HomeFeedFilterPeek = HomeFeedFilterPeek(),
    val coldStartUserRules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules =
        com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
)
