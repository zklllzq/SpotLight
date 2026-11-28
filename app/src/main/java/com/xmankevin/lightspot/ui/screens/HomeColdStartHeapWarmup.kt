package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.core.startup.ColdStartFeedBootstrap
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

internal data class ColdStartVisibleHeaps(
    val unfiltered: List<HomeTopicVisibleHeap>,
    val visible: List<HomeTopicVisibleHeap>,
    val readSignatures: Set<String>,
    val itemCount: Int,
    val recordCount: Int,
)

/** 快照读完后在后台装好首屏分组，避免 HomeViewModel 在主线程再算一遍。 */
internal object HomeColdStartHeapWarmup {
    private val started = AtomicBoolean(false)
    private val deferred = CompletableDeferred<ColdStartVisibleHeaps?>()

    fun launch(
        boot: ColdStartFeedBootstrap,
        readSignatures: () -> Set<String>,
        start: (suspend () -> Unit) -> Unit,
    ) {
        if (!started.compareAndSet(false, true)) return
        val layout = boot.inboxLayout
        if (layout == null || boot.items.isEmpty()) {
            deferred.complete(null)
            return
        }
        start {
            val heaps = withContext(Dispatchers.Default) {
                val signatures = readSignatures()
                val records = layout.trustedHeapRecords().ifEmpty { layout.heapRecords }
                val (unfiltered, visible, _) = buildColdStartVisibleHeaps(
                    items = boot.items,
                    memberItems = layout.memberItems,
                    records = records,
                    feed = FeedState(items = boot.items),
                    alerts = layout.anomalyAlerts,
                    readSignatures = signatures,
                    followedTitles = emptySet(),
                    userRules = layout.userRules,
                    reorder = false,
                    restoreFinished = true,
                )
                ColdStartVisibleHeaps(
                    unfiltered = unfiltered,
                    visible = if (visible.isEmpty()) unfiltered else visible,
                    readSignatures = signatures,
                    itemCount = boot.items.size,
                    recordCount = records.size,
                )
            }
            deferred.complete(heaps)
        }
    }

    fun joinIfStarted(
        readSignatures: Set<String>,
        itemCount: Int,
        recordCount: Int,
    ): ColdStartVisibleHeaps? {
        if (!started.get()) return null
        val heaps = runBlocking { deferred.await() } ?: return null
        if (heaps.readSignatures != readSignatures) return null
        if (heaps.itemCount != itemCount || heaps.recordCount != recordCount) return null
        return heaps
    }
}
