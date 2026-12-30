package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.graph.readingInsightMatchStores
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightCentroidStore
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightMatchStores
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightPeriod
import com.xmankevin.lightspot.data.insight.profile.deriveReadingInsight
import com.xmankevin.lightspot.data.insight.profile.hasPersistedProfile
import com.xmankevin.lightspot.data.insight.profile.loadReadingInsightMatchInputs
import com.xmankevin.lightspot.data.insight.profile.qualifyReadingInsightPhrases
import com.xmankevin.lightspot.data.insight.profile.readingInsightFactsInComputeWindow
import com.xmankevin.lightspot.data.insight.profile.readingInsightShortHeadline
import com.xmankevin.lightspot.data.insight.profile.readingInsightWeekChangeLine
import com.xmankevin.lightspot.data.insight.profile.snapshotLabel
import com.xmankevin.lightspot.data.insight.store.ReadingInsightSnapshot
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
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
import kotlinx.coroutines.flow.map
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

private val NotGeneratedHabitSummary =
    SettingsHabitSummary(generated = false, summary = "", readCount = 0, averageDepth = 0f)

data class SettingsViewModelDependencies(
    val usageRuntime: AppUsageDurationRuntime,
    val profileStore: AiUserProfileDataStore,
    val matchStores: ReadingInsightMatchStores,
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
        deps.profileStore.insightSnapshotsFlow,
        studyVisible,
        ReadingInsightCentroidStore.centroids,
    ) { profile, snapshots, _, _ -> profile to snapshots }
        // 回到书房时按当前时间重算，跨周后不停在上一周的数。
        .map { (profile, snapshots) -> buildHabitSummary(profile, snapshots) }
        .flowOn(computeDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotGeneratedHabitSummary)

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

    /** 固定算本周；本周还没读过也照本周写，不换成别的周期。习惯页选「本周」读的是同一份结果。 */
    private suspend fun buildHabitSummary(
        profile: AiUserProfile?,
        snapshots: List<ReadingInsightSnapshot>,
    ): SettingsHabitSummary {
        if (!profile.hasPersistedProfile() || snapshots.isEmpty()) return NotGeneratedHabitSummary
        val nowMs = System.currentTimeMillis()
        val facts = profile?.readingFacts.orEmpty()
        val week = deriveReadingInsight(
            period = ReadingInsightPeriod.THIS_WEEK,
            facts = facts,
            profile = profile,
            snapshots = snapshots,
            nowMs = nowMs,
            matchInputs = loadReadingInsightMatchInputs(
                stores = deps.matchStores,
                facts = readingInsightFactsInComputeWindow(facts, ReadingInsightPeriod.THIS_WEEK, nowMs),
            ),
        )
        val month = snapshots.ofPeriod(ReadingInsightPeriod.LAST_30_DAYS)
        return SettingsHabitSummary(
            generated = true,
            summary = readingInsightShortHeadline(
                topics = week.shareTopics.ifEmpty {
                    qualifyReadingInsightPhrases(month?.focusTopics.orEmpty(), facts.map { it.title })
                },
            ),
            readCount = week.metrics.readCount,
            averageDepth = week.metrics.averageDepth,
            kicker = "本周我的习惯",
            changeLine = readingInsightWeekChangeLine(
                thisWeekCount = week.metrics.readCount,
                lastWeekCount = week.contrastMetrics.readCount,
                drift = week.driftRows.firstOrNull()?.value.orEmpty(),
            ),
            blindSpotCount = week.blindSpots.size,
            legend = week.topicShares.mapIndexed { index, share ->
                SettingsHabitLegendItem("${share.topic} ${share.percent}%", index)
            },
        )
    }

    private fun List<ReadingInsightSnapshot>.ofPeriod(period: ReadingInsightPeriod) =
        firstOrNull { it.periodLabel == period.snapshotLabel }

    companion object {
        fun Factory(): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(
                        SettingsViewModelDependencies(
                            usageRuntime = com.xmankevin.lightspot.core.graph.UsageDurationGraph.requireRuntime(),
                            profileStore = AppContainer.aiUserProfileDataStore,
                            matchStores = readingInsightMatchStores(AppContainer),
                        ),
                    ) as T
            }
    }
}
