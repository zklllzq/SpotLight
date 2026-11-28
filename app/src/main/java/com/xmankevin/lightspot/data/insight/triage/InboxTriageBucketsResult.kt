package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
/**
 * 首页 AI 分流结果：三组资讯。
 * [readLaterOrderFromSameRun]：与分流**同一次**模型输出中一并给出的稍后阅读阅读顺序（避免首页再单独跑「稍后阅读整理」推理）。
 * [anomalyAlertsFromSameRun]：本轮统计规则给出的异常变化提醒（≤2 条）；空列表表示本批无新的可信异常。
 * 空列表表示**本批**无新的可信异常；调用方须与上一轮未到期、未已读的组合并，禁止整表清空。
 */
data class InboxTriageBucketsResult(
    val buckets: Map<String, List<FeedItem>>,
    val readLaterOrderFromSameRun: List<FeedItem>? = null,
    val anomalyAlertsFromSameRun: List<AnomalyAlert> = emptyList(),
    /** 仅端侧分批分流；云路径恒为 null。 */
    val onDeviceRunOutcome: OnDeviceTriageRunOutcome? = null,
    /** 同一次分流给出的堆；空列表表示本轮无堆字段（旧格式/启发式）。 */
    val heapRecords: List<com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord> = emptyList(),
) {
    companion object {
        const val BUCKET_NOW = "现在读"
        /** 与「稍后阅读」列表、文章页加入用语一致，避免「稍后读 / 稍后阅读」混用。 */
        const val BUCKET_LATER = "稍后阅读"
        const val BUCKET_SKIP = "可跳过"
    }
}
