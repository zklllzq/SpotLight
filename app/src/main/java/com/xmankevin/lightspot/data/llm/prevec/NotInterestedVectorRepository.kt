package com.xmankevin.lightspot.data.llm.prevec
import android.util.Log
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.xmankevin.lightspot.data.insight.store.cosineSimilarityFloatVectors
import com.xmankevin.lightspot.data.insight.store.normalizeFloatVector
private const val TAG = "LightSpot/NotInterestedVec"
private const val CONSOLIDATE_COSINE_MERGE = 0.94f

/**
 * 「不感兴趣」资讯的向量副本：与主 [VectorStore] 分离，避免随资讯缓存清理被删；AI 分流仅从此处读取负样本向量。
 *
 * [copyOrEncodeForLink]：主库已有向量时复制到不感兴趣库；主库无向量时不前台 encode，
 * 返回 [NotInterestedCopyResult.NeedsBackgroundPreVectorization]，由后台预向量化调度写入主库后再复制。
 */
object NotInterestedVectorRepository {
    private val stores get() = PreVecGraph.requireStores()
    private val runtime get() = PreVecGraph.requireRuntime()
    private val notifier get() = PreVecGraph.requireNotifier()

    enum class NotInterestedCopyResult {
        /** 已从主库复制到不感兴趣库 */
        Copied,
        /** 不感兴趣库中已存在 */
        AlreadyPresent,
        /** 已按用户标注方向 custom 文本 encode 并写入 NI 库 */
        EncodedCustom,
        /** 主库无向量，需走后台预向量化（遵循预向量化 gate / 后台限制） */
        NeedsBackgroundPreVectorization,
        /** AI 搜索已关闭且主库无向量 */
        SkippedCapabilityDisabled,
        /** 无法解析 FeedItem */
        SkippedNoFeedItem,
    }

    suspend fun copyOrEncodeForLink(
        link: String,
        feedItem: FeedItem?,
        vectorText: String? = null,
    ): NotInterestedCopyResult = withContext(Dispatchers.IO) {
        val main = stores.vectorStore
        val ni = stores.notInterestedVectorStore
        if (link.isBlank() || !ni.isAvailable()) return@withContext NotInterestedCopyResult.SkippedNoFeedItem
        try {
            val customText = vectorText?.trim()?.takeIf { it.isNotBlank() }
            if (customText != null && !stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
                val encoded = encodeCustomVector(customText)
                if (encoded != null) {
                    ni.insert(link, encoded)
                    Log.i(TAG, "copyOrEncodeForLink: encoded custom link=${link.take(48)} dim=${encoded.size}")
                    return@withContext NotInterestedCopyResult.EncodedCustom
                }
                Log.i(TAG, "copyOrEncodeForLink: custom encode failed, fallback to main copy link=${link.take(48)}")
            }
            if (ni.containsIds(setOf(link)).contains(link)) {
                return@withContext NotInterestedCopyResult.AlreadyPresent
            }
            val fromMain = if (main.isAvailable()) {
                main.getVectorsByIds(setOf(link))[link]
            } else null
            if (fromMain == null || fromMain.isEmpty()) {
                if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
                    Log.i(TAG, "copyOrEncodeForLink: AI 搜索已关闭，主库无向量则等待跳过 link=${link.take(48)}")
                    return@withContext NotInterestedCopyResult.SkippedCapabilityDisabled
                }
                val item = feedItem ?: resolveFeedFromCache(link)
                if (item == null) {
                    Log.i(TAG, "copyOrEncodeForLink: no feed item for link=${link.take(48)}")
                    return@withContext NotInterestedCopyResult.SkippedNoFeedItem
                }
                Log.i(
                    TAG,
                    "copyOrEncodeForLink: 主库无向量，交由后台预向量化 link=${link.take(48)}",
                )
                return@withContext NotInterestedCopyResult.NeedsBackgroundPreVectorization
            }
            ni.insert(link, fromMain)
            Log.i(TAG, "copyOrEncodeForLink: copied link=${link.take(48)} dim=${fromMain.size}")
            NotInterestedCopyResult.Copied
        } catch (e: Exception) {
            Log.e(TAG, "copyOrEncodeForLink failed", e)
            NotInterestedCopyResult.SkippedNoFeedItem
        }
    }

    private suspend fun encodeCustomVector(text: String): FloatArray? {
        val embedding = runtime.onDeviceEmbedding
        if (!embedding.isLoaded()) return null
        val batch = embedding.encodeBatch(listOf(text)) ?: return null
        return batch.firstOrNull()?.takeIf { it.isNotEmpty() }
    }

    /**
     * 将主库中已有、但未写入不感兴趣库的向量补齐复制。
     * @return 新复制的条数
     */
    suspend fun syncPendingCopiesFromMain(): Int = withContext(Dispatchers.IO) {
        val ni = stores.notInterestedVectorStore
        val main = stores.vectorStore
        if (!ni.isAvailable() || !main.isAvailable()) return@withContext 0
        val links = stores.notInterestedDataStore.getNotInterestedLinks()
        if (links.isEmpty()) return@withContext 0
        val missingInNi = links.filter { link ->
            !ni.containsIds(setOf(link)).contains(link)
        }
        if (missingInNi.isEmpty()) return@withContext 0
        val fromMain = main.getVectorsByIds(missingInNi.toSet())
        var copied = 0
        for ((link, vec) in fromMain) {
            if (vec.isEmpty()) continue
            ni.insert(link, vec)
            copied++
        }
        if (copied > 0) Log.i(TAG, "syncPendingCopiesFromMain: copied=$copied")
        copied
    }

    /**
     * 已标记不感兴趣、但主库与不感兴趣库均无向量的 link（需后台预向量化 encode 完成后才能整理）。
     */
    suspend fun linksAwaitingBackgroundPreVectorization(): Set<String> = withContext(Dispatchers.IO) {
        val ni = stores.notInterestedVectorStore
        val main = stores.vectorStore
        val links = stores.notInterestedDataStore.getNotInterestedLinks()
        if (links.isEmpty()) return@withContext emptySet()
        val result = links.filter { link ->
            if (ni.isAvailable() && ni.containsIds(setOf(link)).contains(link)) {
                return@filter false
            }
            val mainVec = if (main.isAvailable()) main.getVectorsByIds(setOf(link))[link] else null
            mainVec == null || mainVec.isEmpty()
        }.toSet()
        Log.i(
            TAG,
            "linksAwaitingBackgroundPreVectorization: marked=${links.size} awaiting=${result.size} " +
                "sample=${result.take(2).joinToString { it.take(48) }}",
        )
        if (links.isNotEmpty() && result.isEmpty()) {
            val niHas = if (ni.isAvailable()) ni.containsIds(links) else emptySet()
            links.take(4).forEach { link ->
                val mainVec = if (main.isAvailable()) main.getVectorsByIds(setOf(link))[link] else null
                Log.i(
                    TAG,
                    "linksAwaiting audit: link=${link.take(48)} niHas=${link in niHas} " +
                        "mainHasVec=${mainVec != null && mainVec.isNotEmpty()}",
                )
            }
        }
        result
    }

    /** 从候选 link 中筛出主库仍缺向量的条目（供 NI priority 与 awaiting 合并判定）。 */
    suspend fun filterLinksNeedingMainVectorEncode(links: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext emptySet()
        val main = stores.vectorStore
        links.filter { link ->
            val mainVec = if (main.isAvailable()) main.getVectorsByIds(setOf(link))[link] else null
            mainVec == null || mainVec.isEmpty()
        }.toSet()
    }

    suspend fun removeLink(link: String) = withContext(Dispatchers.IO) {
        if (link.isBlank()) return@withContext
        runCatching {
            if (stores.notInterestedVectorStore.isAvailable()) {
                stores.notInterestedVectorStore.removeIds(setOf(link))
            }
            stores.notInterestedFeedItemSnapshotStore.remove(link)
        }
    }

    /** 移出不感兴趣：DataStore → 向量/快照 → 取消 NI 预向量化 priority → 标记整理。 */
    suspend fun completeNotInterestedRemoval(link: String) = withContext(Dispatchers.IO) {
        if (link.isBlank()) return@withContext
        stores.notInterestedDataStore.remove(link)
        removeLink(link)
        if (notifier.isPreVecSchedulerInitialized()) {
            PreVecGraph.requireScheduler().unregisterNiPreVectorizationPriority(link)
        }
        stores.notInterestedVectorPendingDataStore.setPendingConsolidation(true)
        if (notifier.isPreVecSchedulerInitialized()) {
            PreVecGraph.requireScheduler().wakeNotInterestedConsolidation()
        }
    }

    suspend fun clearAllVectors() = withContext(Dispatchers.IO) {
        val ni = stores.notInterestedVectorStore
        if (ni.isAvailable()) ni.clear()
        stores.notInterestedVectorPendingDataStore.setPendingConsolidation(false)
    }

    /** 当前待整理的不感兴趣链接数（供历史指标「处理条数」展示）。 */
    suspend fun consolidationScopeCount(): Int = withContext(Dispatchers.IO) {
        stores.notInterestedDataStore.getNotInterestedLinks().size
    }

    /**
     * 对不感兴趣副本中余弦相似度 >= [CONSOLIDATE_COSINE_MERGE] 的向量做合并：保留字典序最小的 id 为桶代表，写入代表向量（组内归一化后均值再归一化），删除组内其余 id。
     * @return 合并掉的条数（删除行数）
     */
    suspend fun consolidateStoredVectors(): Int = withContext(Dispatchers.IO) {
        val ni = stores.notInterestedVectorStore
        if (!ni.isAvailable()) return@withContext 0
        val links = stores.notInterestedDataStore.getNotInterestedLinks()
        if (links.size < 2) return@withContext 0
        val vectors = ni.getVectorsByIds(links)
        if (vectors.size < 2) return@withContext 0
        val ids = vectors.keys.toList()
        val vecs = ids.map { vectors.getValue(it) }
        val n = ids.size
        val parent = IntArray(n) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) x = parent[x]
            var v = i
            while (parent[v] != x) {
                val p = parent[v]
                parent[v] = x
                v = p
            }
            return x
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (cosine(vecs[i], vecs[j]) >= CONSOLIDATE_COSINE_MERGE) union(i, j)
            }
        }
        val groups = ids.indices.groupBy { find(it) }
        var removed = 0
        for ((_, idxs) in groups) {
            if (idxs.size < 2) continue
            val groupIds = idxs.map { ids[it] }
            val canonical = groupIds.min()
            val mean = FloatArray(vecs[idxs.first()].size)
            for (idx in idxs) {
                val v = normalize(vecs[idx])
                for (k in mean.indices) mean[k] += v[k]
            }
            val sz = idxs.size.toFloat()
            for (k in mean.indices) mean[k] /= sz
            val merged = normalize(mean)
            for (lid in groupIds) {
                if (lid != canonical) {
                    ni.removeIds(setOf(lid))
                    removed++
                }
            }
            ni.insert(canonical, merged)
        }
        if (removed > 0) Log.i(TAG, "consolidateStoredVectors: merged_removed_rows=$removed")
        removed
    }

    private suspend fun resolveFeedFromCache(link: String): FeedItem? =
        stores.feedRepository.getCachedItemByLink(link)
            ?: stores.notInterestedFeedItemSnapshotStore.get(link)
            ?: stores.feedRepository
                .recoverNotInterestedFeedItemsForPreVectorization(setOf(link))
                .firstOrNull()

    private fun cosine(a: FloatArray, b: FloatArray): Float = cosineSimilarityFloatVectors(a, b)

    private fun normalize(a: FloatArray): FloatArray = normalizeFloatVector(a)

    /**
     * 升级迁移：将当前「不感兴趣」链接在主库中已有向量复制到专属库。
     */
    suspend fun migrateFromMainVectorStoreForLinks(links: Set<String>) = withContext(Dispatchers.IO) {
        val main = stores.vectorStore
        val ni = stores.notInterestedVectorStore
        if (!main.isAvailable() || !ni.isAvailable() || links.isEmpty()) return@withContext
        val existing = main.getVectorsByIds(links)
        var n = 0
        for ((link, vec) in existing) {
            if (vec.isEmpty()) continue
            if (ni.containsIds(setOf(link)).contains(link)) continue
            ni.insert(link, vec)
            n++
        }
        if (n > 0) Log.i(TAG, "migrateFromMainVectorStoreForLinks: copied $n vectors")
    }
}
