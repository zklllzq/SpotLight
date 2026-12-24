package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.hasPersistedProfile
import com.xmankevin.lightspot.data.insight.profile.readingInsightLiveBlindSpots
import com.xmankevin.lightspot.data.insight.profile.readingInsightPeriodMetrics
import com.xmankevin.lightspot.data.insight.profile.qualifyReadingInsightPhrases
import com.xmankevin.lightspot.data.insight.profile.readingInsightShareTopics
import com.xmankevin.lightspot.data.insight.profile.readingInsightShortHeadline
import com.xmankevin.lightspot.data.insight.profile.readingInsightTopicShares
import com.xmankevin.lightspot.data.insight.profile.readingInsightWeekChangeLine
import com.xmankevin.lightspot.data.insight.profile.snapshotLabel
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.usage.AppUsageDurationDisplayPolicy
import com.xmankevin.lightspot.data.usage.AppUsageDurationRuntime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsHabitLegendItem(
    val label: String,
    val colorIndex: Int,
)

data class SettingsHabitSummary(
    val generated: Boolean,
    val summary: String,
    val readCount: Int,
    val averageDepth: Float,
    val kicker: String = "",
    val changeLine: String = "",
    val blindSpotCount: Int = 0,
    val legend: List<SettingsHabitLegendItem> = emptyList(),
)

data class SettingsViewModelDependencies(
    val usageRuntime: AppUsageDurationRuntime,
    val profileStore: AiUserProfileDataStore,
    val insightsStore: ReadingInsightsDataStore,
)

class SettingsViewModel(
    private val deps: SettingsViewModelDependencies,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val ticker = AppUsageDurationDisplayPolicy()
    private val studyVisible = MutableStateFlow(false)
    private val _durationSubtitle = MutableStateFlow(ticker.onSample(false, 0L, 0L))
    val durationSubtitle: StateFlow<String> = _durationSubtitle.asStateFlow()

    val habitSummary: StateFlow<SettingsHabitSummary> = combine(
        deps.profileStore.profileFlow,
        deps.insightsStore.snapshotsFlow,
        studyVisible,
    ) { profile, snapshots, _ ->
        // 回到书房时按当前时间重算，跨周后不停在上一周的数。
        buildHabitSummary(profile, snapshots)
    }.flowOn(computeDispatcher).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsHabitSummary(
            generated = false,
            summary = "",
            readCount = 0,
            averageDepth = 0f,
        ),
    )

    init {
        viewModelScope.launch {
            studyVisible.collectLatest { visible ->
                while (visible) {
                    refreshDurationSubtitle()
                    delay(1_000L)
                }
            }
        }
    }

    fun setStudyVisible(visible: Boolean) {
        studyVisible.value = visible
        refreshDurationSubtitle()
    }

    private fun refreshDurationSubtitle() {
        val now = System.currentTimeMillis()
        _durationSubtitle.value = ticker.onSample(
            studyVisible = studyVisible.value,
            durationMs = deps.usageRuntime.displayedMs.value,
            nowMs = now,
        )
    }

    private fun buildHabitSummary(
        profile: AiUserProfile?,
        snapshots: List<ReadingInsightSnapshot>,
    ): SettingsHabitSummary {
        val generated = profile.hasPersistedProfile() && snapshots.isNotEmpty()
        if (!generated) {
            return SettingsHabitSummary(generated = false, summary = "", readCount = 0, averageDepth = 0f)
        }
        val now = System.currentTimeMillis()
        val facts = profile?.readingFacts.orEmpty()
        val metrics = readingInsightPeriodMetrics(
            facts = facts,
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
            generated = snapshots.hasPeriod(ReadingInsightPeriod.THIS_WEEK),
        )
        val lastWeek = readingInsightPeriodMetrics(
            facts = facts,
            period = ReadingInsightPeriod.LAST_WEEK,
            nowMs = now,
            generated = snapshots.hasPeriod(ReadingInsightPeriod.LAST_WEEK),
        )
        val week = snapshots.ofPeriod(ReadingInsightPeriod.THIS_WEEK) ?: snapshots.first()
        val month = snapshots.ofPeriod(ReadingInsightPeriod.LAST_30_DAYS) ?: week
        val liveBlindSpots = readingInsightLiveBlindSpots(
            facts = facts,
            profile = profile,
            snapshot = week,
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        val sourceTitles = facts.map { it.title }
        val shareTopics = readingInsightShareTopics(week, profile, sourceTitles)
        val shares = readingInsightTopicShares(
            facts = facts,
            topics = shareTopics,
            period = ReadingInsightPeriod.THIS_WEEK,
            nowMs = now,
        )
        return SettingsHabitSummary(
            generated = true,
            summary = readingInsightShortHeadline(
                topics = shareTopics.ifEmpty { qualifyReadingInsightPhrases(month.focusTopics, sourceTitles) },
            ),
            readCount = metrics.readCount,
            averageDepth = metrics.averageDepth,
            kicker = "我的习惯 · AI 画像 + 阅读洞察 · 本周",
            changeLine = readingInsightWeekChangeLine(
                thisWeekCount = metrics.readCount,
                lastWeekCount = lastWeek.readCount,
                drift = qualifyReadingInsightPhrases(week.driftTopics, sourceTitles).firstOrNull().orEmpty(),
            ),
            blindSpotCount = liveBlindSpots.size,
            legend = shares.mapIndexed { index, share ->
                SettingsHabitLegendItem("${share.topic} ${share.percent}%", index)
            },
        )
    }

    private fun List<ReadingInsightSnapshot>.ofPeriod(period: ReadingInsightPeriod) =
        firstOrNull { it.periodLabel == period.snapshotLabel }

    private fun List<ReadingInsightSnapshot>.hasPeriod(period: ReadingInsightPeriod) = ofPeriod(period) != null

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(
                        SettingsViewModelDependencies(
                            usageRuntime = com.xmankevin.lightspot.core.graph.UsageDurationGraph.requireRuntime(),
                            profileStore = AppContainer.aiUserProfileDataStore,
                            insightsStore = AppContainer.readingInsightsDataStore,
                        ),
                    ) as T
            }
    }
}
