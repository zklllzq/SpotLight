package com.xmankevin.lightspot.data.llm.aiprofile

import android.util.Log
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.qualifyReadingInsightPhrases
import com.xmankevin.lightspot.data.insight.profile.readingInsightBlindSpots
import com.xmankevin.lightspot.data.insight.profile.snapshotLabel
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import java.util.UUID

private const val TAG = "LightSpot/AiProfileRunner"

internal suspend fun generateReadingInsightLayer(
    router: LlmTaskRouter,
    store: ReadingInsightsDataStore,
    profile: AiUserProfile,
    favoriteTitles: List<String>,
    readLaterTitles: List<String>,
    notInterestedTitles: List<String>,
    podcastTitles: List<String>,
    foregroundTaskId: String?,
): Unit = PerfTrace.asyncSection("AiProfileRunner.generateReadingInsightLayer") {
    if (router.isCapabilityDisabled(AiCapability.AI_USER_PROFILE)) return
    val input = buildString {
        append("画像结论：").append(profile.readerSummary).append('\n')
        append("关注主题：").append(profile.topFollowTopics.joinToString("、")).append('\n')
        append("关注标签：").append(profile.topFollowTags.joinToString("、")).append('\n')
        append("排斥主题：").append(profile.notInterestedThemes.joinToString("、")).append('\n')
        append("近期阅读：").append(profile.readingFacts.take(12).joinToString("、") { it.title }).append('\n')
        append("收藏：").append(favoriteTitles.take(8).joinToString("、")).append('\n')
        append("稍后读：").append(readLaterTitles.take(8).joinToString("、")).append('\n')
        append("不感兴趣：").append(notInterestedTitles.take(8).joinToString("、")).append('\n')
        append("播客收听：").append(podcastTitles.take(8).joinToString("、"))
    }
    // 与画像总结同一条任务：有任务号时挂在它名下，不另起一条。
    suspend fun requestInsightLines(): Result<String> = router.runCapabilityPrompt(
        capability = AiCapability.AI_USER_PROFILE,
        taskLabel = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
        taskType = LlmTaskRouter.TaskType.FAVORITE_SUMMARY,
        userPrompt = "根据下列读者材料，分别给出本周、上周、近 30 天的关注主题、兴趣漂移和盲点。每周期三行，格式：周期|主题1,主题2|漂移|盲点。主题和漂移必须是完整短语，单独拿出来能看懂，不超过16个字，禁止半截标题、禁止省略号。\n$input",
        reportToInferenceTaskList = foregroundTaskId == null,
    )
    val result = if (foregroundTaskId != null) {
        InferenceBatchTelemetry.withBatchTask(foregroundTaskId) { requestInsightLines() }
    } else {
        requestInsightLines()
    }
    val raw = result.onFailure { e ->
        // 只有真正取消才往上抛；超时按这一层没生成处理，画像本身已写好。
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
        Log.w(TAG, "reading insight prompt failed, use computed values", e)
    }.getOrDefault("")
    val parsed = parseInsightLines(raw)
    val nowMs = System.currentTimeMillis()
    ReadingInsightPeriod.entries.forEach { period ->
        val line = parsed[period.snapshotLabel]
        val sourceTitles = profile.readingFacts.map { it.title }
        val topics = qualifyReadingInsightPhrases(
            line?.topics ?: profile.topFollowTopics.take(6),
            sourceTitles,
        )
        store.upsertByPeriod(
            ReadingInsightSnapshot(
                id = UUID.randomUUID().toString(),
                periodLabel = period.snapshotLabel,
                generatedAt = nowMs,
                focusTopics = topics,
                driftTopics = qualifyReadingInsightPhrases(line?.drift ?: emptyList(), sourceTitles),
                blindSpots = readingInsightBlindSpots(
                    facts = profile.readingFacts,
                    followTopics = profile.topFollowTopics,
                    period = period,
                    nowMs = nowMs,
                ).ifEmpty { line?.blind ?: emptyList() },
            ),
        )
    }
}

private data class ParsedInsightLine(
    val topics: List<String>,
    val drift: List<String>,
    val blind: List<String>,
)

private fun parseInsightLines(raw: String): Map<String, ParsedInsightLine> {
    val out = mutableMapOf<String, ParsedInsightLine>()
    raw.lineSequence().forEach { line ->
        val parts = line.split('|')
        if (parts.size < 4) return@forEach
        val period = parts[0].trim()
        out[period] = ParsedInsightLine(
            topics = parts[1].split(',', '，').map { it.trim() }.filter { it.isNotEmpty() },
            drift = listOf(parts[2].trim()).filter { it.isNotEmpty() },
            blind = listOf(parts[3].trim()).filter { it.isNotEmpty() },
        )
    }
    return out
}
