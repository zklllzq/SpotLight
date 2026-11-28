package com.xmankevin.lightspot.ui.screens.home
import androidx.compose.runtime.Immutable
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/** 首页 AI 分流卡片展示状态（置于 ViewModel，避免 Compose remember 在重组/息屏恢复时丢失导致空白闪烁）。 */
@Immutable
data class InboxTriageUiState(
    val buckets: Map<String, List<FeedItem>>? = null,
    val usingFallback: Boolean = false,
    val running: Boolean = false,
    /** 分流任务本身已经在跑，而不是还排在别的任务后面。 */
    val triageExecuting: Boolean = false,
    /**
     * 列表排队提示锁存。一旦为 true，前序任务交接空档仍保持，
     * 直到分流开始执行或分流卡离开队列。不是每一帧队列快照的原样。
     */
    val anotherTaskAhead: Boolean = false,
    val lastAutoBumpKey: String? = null,
    val restoreFinished: Boolean = false,
    /**
     * 当前仍挂着的异常提醒（≤2 条）。增量空结果不得整表清空；已读或组内最新资讯超过 24h 的不在此列。
     */
    val anomalyAlerts: List<AnomalyAlert> = emptyList(),
    /**
     * 堆分流候选（当前首页资讯全集），VM 单源计算；Screen 不再用 LaunchedEffect 重算。
     */
    val inboxAiCandidates: List<FeedItem> = emptyList(),
    /** 与 [inboxAiCandidates] 同步的稳定去重键（排序后的链接集合）。 */
    val triageCandidateKey: String = "",
    val listMode: HomeFeedListMode = HomeFeedListMode.ORDINARY,
    val heapRecords: List<InboxTriageHeapRecord> = emptyList(),
    val unfilteredHeaps: List<HomeTopicVisibleHeap> = emptyList(),
    val visibleHeaps: List<HomeTopicVisibleHeap> = emptyList(),
    val anomalyReadSignatures: Set<String> = emptySet(),
    /** 「AI 分流」能力未关。关了不能切 AI 列表、也不能入队分流。 */
    val capabilityEnabled: Boolean = true,
    val userRules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules =
        com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
    val debugInjectedAlerts: List<AnomalyAlert> = emptyList(),
    /**
     * 更换分组导致可见组序变化时 +1。
     * 首页用它跳过「分流重跑后把视口锚回原组」；组本身的位移仍走列表弹簧。
     */
    val memberMoveHeapOrderEpoch: Int = 0,
    /** 这一轮分流以失败结束。胶囊披露后清掉。 */
    val capsuleFailure: Boolean = false,
) {
    /**
     * 列表顶部刷新提示的唯一来源：显示、动效 key、回顶与组定位下标都读这里。
     * 不看 [running]：收尾交接会先清 running，再写快照，提示条要等分流真正结束才离开。
     * [anotherTaskAhead] 在前序任务交接时空档保持为 true，避免提示条先卸再装、把下面的列表顶来顶去。
     */
    val refreshTip: String?
        get() = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.listTip(triageExecuting, anotherTaskAhead)
}

/** 资讯 TAB 子级 L2：AI 搜索全量结果与专题资讯列表互斥。 */
sealed class HomeNewsL2Route {
    data object None : HomeNewsL2Route()
    data object AiSearch : HomeNewsL2Route()
    data class TopicHeap(val heapId: String) : HomeNewsL2Route()
}
