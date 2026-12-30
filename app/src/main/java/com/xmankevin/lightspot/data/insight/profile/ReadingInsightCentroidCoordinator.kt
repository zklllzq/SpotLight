package com.xmankevin.lightspot.data.insight.profile

import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 与 AiProfileRunner 同域日志标签（LogTagInventory 只许删不许增）。 */
private const val TAG = "LightSpot/AiProfileRunner"

/** SQLite 单条语句绑定参数有上限，按这个数分批查。 */
private const val IdBatchSize = 500

/**
 * 关注名、收藏、收藏标签、标签归属或已存向量一变，就在后台更新关注名对照平均。只读已有向量，不跑 Embedding。
 * 由 [com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator] 启动。
 */
class ReadingInsightCentroidCoordinator(
    private val profileStore: AiUserProfileDataStore,
    private val stores: ReadingInsightMatchStores,
) {
    private val ledger = ReadingInsightCentroidLedgerStore()

    /** 账本里每篇向量的写入时间，用来认出哪几篇换过向量。 */
    private var vectorStamps: Map<String, Long> = emptyMap()

    /** 一直收集到作用域取消。预向量化连写很多篇时只按最新状态补算，不逐篇排队。 */
    suspend fun run() {
        combine(
            profileStore.profileFlow
                .map { it?.topFollowTags.orEmpty() to it?.topFollowTopics.orEmpty() }
                .distinctUntilChanged(),
            stores.favorites.favoriteLinks,
            stores.favoriteSummaries.allEntriesFlow,
            stores.topicClassification.tagToTopic,
            stores.vectors.contentRevisionFlow(),
        ) { _, _, _, _, _ -> }
            .conflate()
            .collect {
                // 这一次失败只丢这一次，下一次变化照常更新。
                runCatchingCancellable { refresh() }
                    .onFailure { Log.w(TAG, "reading insight centroid refresh failed", it) }
            }
    }

    internal suspend fun refresh() = PerfTrace.asyncSection("ReadingInsight.centroidRefresh") {
        val profile = profileStore.getProfile()
        val tagsByLink = stores.favoriteTagsByLink()
        val stamps = storedVectorStamps(tagsByLink.keys)
        val known = ledger.snapshotVectors()
        val changed = stamps.filter { (link, stamp) -> link !in known || vectorStamps[link] != stamp }.keys
        val vectors = known.filterKeys { it in stamps && it !in changed } + stores.storedVectors(changed)
        ReadingInsightCentroidStore.save(
            ledger.sync(
                followTags = profile?.topFollowTags.orEmpty(),
                followTopics = profile?.topFollowTopics.orEmpty(),
                tagToTopic = stores.topicClassification.getTagToTopic(),
                favoriteTagsByLink = tagsByLink,
                articleVectorsByLink = vectors,
            ),
        )
        vectorStamps = stamps
    }

    /** 库里现在还有向量的文章和写入时间；没记时间的旧行记 0。只查键和时间，不取向量。 */
    private suspend fun storedVectorStamps(links: Set<String>): Map<String, Long> {
        if (links.isEmpty() || !stores.vectors.isAvailable()) return emptyMap()
        return buildMap {
            links.chunked(IdBatchSize).forEach { chunk ->
                val batch = chunk.toSet()
                val times = stores.vectors.updatedAtByIds(batch)
                stores.vectors.containsIds(batch).forEach { link -> put(link, times[link] ?: 0L) }
            }
        }
    }
}
