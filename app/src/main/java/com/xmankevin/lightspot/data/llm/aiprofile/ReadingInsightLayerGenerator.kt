package com.xmankevin.lightspot.data.llm.aiprofile

import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightMatchStores
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.loadReadingInsightMatchInputs
import com.xmankevin.lightspot.data.insight.profile.qualifyReadingInsightPhrases
import com.xmankevin.lightspot.data.insight.profile.readingInsightBlindSpots
import com.xmankevin.lightspot.data.insight.profile.readingInsightFactsInMaxComputeWindow
import com.xmankevin.lightspot.data.insight.profile.readingInsightFollowNeedles
import com.xmankevin.lightspot.data.insight.profile.snapshotLabel
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.util.perf.PerfTrace
import java.util.UUID

/**
 * 阅读洞察展示已按周期现算。这里只落周期快照，不再为读过、深度、主题占比、漂移、盲点跑模型。
 * 画像读者总结仍由画像任务自己跑模型。
 */
internal suspend fun generateReadingInsightLayer(
    store: AiUserProfileDataStore,
    profile: AiUserProfile,
    stores: ReadingInsightMatchStores,
): Unit = PerfTrace.asyncSection("AiProfileRunner.generateReadingInsightLayer") {
    val nowMs = System.currentTimeMillis()
    val windowFacts = readingInsightFactsInMaxComputeWindow(profile.readingFacts, nowMs)
    val matchInputs = loadReadingInsightMatchInputs(stores, windowFacts)
    val sourceTitles = windowFacts.map { it.title }
    val topics = qualifyReadingInsightPhrases(readingInsightFollowNeedles(profile), sourceTitles)
    store.upsertInsightSnapshots(
        ReadingInsightPeriod.entries.map { period ->
            ReadingInsightSnapshot(
                id = UUID.randomUUID().toString(),
                periodLabel = period.snapshotLabel,
                generatedAt = nowMs,
                focusTopics = topics,
                driftTopics = emptyList(),
                blindSpots = readingInsightBlindSpots(
                    facts = windowFacts,
                    followTopics = readingInsightFollowNeedles(profile),
                    period = period,
                    nowMs = nowMs,
                    matchInputs = matchInputs,
                ),
            )
        },
    )
}
