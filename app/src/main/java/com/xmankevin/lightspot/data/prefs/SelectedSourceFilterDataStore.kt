package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

private val Context.selectedSourceFilterDataStore by preferencesDataStore(name = "selected_source_filter")

/** 首页列表筛选。只活在本次进程；冷启动回到全部来源、全部日期、全部状态。 */
data class HomeFeedFilterPeek(
    val selectedSources: Set<String> = emptySet(),
    val selectedDateLabels: Set<String> = emptySet(),
    val selectedFilterModes: Set<String> = emptySet(),
)

/**
 * 旧磁盘字段的解析。运行时不再读这些字段。
 * 缺日期视为空集。
 */
fun homeFeedFilterFromStoredSets(
    selectedSources: Set<String>?,
    selectedDateLabels: Set<String>?,
    selectedFilterModes: Set<String>? = null,
): HomeFeedFilterPeek = HomeFeedFilterPeek(
    selectedSources = selectedSources.orEmpty(),
    selectedDateLabels = selectedDateLabels.orEmpty(),
    selectedFilterModes = selectedFilterModes.orEmpty(),
)

class SelectedSourceFilterDataStore(private val context: Context) {

    private val memory = MutableStateFlow(HomeFeedFilterPeek())

    @Volatile
    private var diskCleared: Boolean = false

    val selectedSources = memory.map { it.selectedSources }

    val homeFeedFilter: StateFlow<HomeFeedFilterPeek> = memory

    suspend fun preloadHomeFeedFilter() {
        if (diskCleared) return
        diskCleared = true
        runCatching { context.selectedSourceFilterDataStore.edit { it.clear() } }
    }

    suspend fun getSelectedSources(): Set<String> = memory.value.selectedSources

    suspend fun setSelectedSources(sources: Set<String>) {
        writeFilter(memory.value.copy(selectedSources = sources))
    }

    suspend fun setHomeFeedFilter(
        selectedSources: Set<String>,
        selectedDateLabels: Set<String>,
        selectedFilterModes: Set<String> = emptySet(),
    ) {
        writeFilter(
            HomeFeedFilterPeek(
                selectedSources = selectedSources,
                selectedDateLabels = selectedDateLabels,
                selectedFilterModes = selectedFilterModes,
            ),
        )
    }

    suspend fun clearSelectedSources() {
        writeFilter(HomeFeedFilterPeek())
    }

    private fun writeFilter(next: HomeFeedFilterPeek) {
        memory.value = next
    }
}
