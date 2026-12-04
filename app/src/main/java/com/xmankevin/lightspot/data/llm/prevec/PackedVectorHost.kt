package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator
import com.xmankevin.lightspot.core.startup.ColdStartFeedGate
import com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import kotlinx.coroutines.delay
/** 主向量 / 不感兴趣向量 packed index 升级与首帧水合。从进程装配层抽出。 */
class PackedVectorHost(
    private val processLifecycle: ProcessLifecycleCoordinator,
    private val mainStore: () -> VectorStore,
    private val notInterestedStore: () -> VectorStore?,
) {
    suspend fun rebuildPackedVectorIndexesForUpgrade() {
        mainStore().rebuildPackedIndexForUpgrade()
        notInterestedStore()?.rebuildPackedIndexForUpgrade()
    }

    fun packedIndexesNeedRebuildForUpgrade(): Boolean {
        val main = mainStore().packedNeedsRebuildForUpgrade()
        val ni = notInterestedStore()?.packedNeedsRebuildForUpgrade() ?: false
        return main || ni
    }

    fun hydratePackedVectorIndexesAfterFirstFrame() {
        processLifecycle.launchIo {
            delay(ColdStartWorkPolicy.remainingPackedVectorHydrateDelayMs(ColdStartFeedGate.processUptimeMs()))
            runCatching { mainStore().hydratePackedIndexAfterFirstFrame() }
                .onFailure { e -> Log.w(LOG, "hydrate packed vector index failed", e) }
            notInterestedStore()?.let { store ->
                runCatching { store.hydratePackedIndexAfterFirstFrame() }
                    .onFailure { e -> Log.w(LOG, "hydrate NI packed vector index failed", e) }
            }
        }
    }

    private companion object {
        const val LOG = "AppContainer"
    }
}
