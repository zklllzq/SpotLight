package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 冷/热启动 feed 磁盘缓存预热协调器。
 * 将签名计算与内存快照发布从 [com.xmankevin.lightspot.AppContainer] 抽出，便于 HomeViewModel 与 init 顺序共用。
 */
class FeedCacheWarmupCoordinator {

    data class WarmupMeta(
        val revision: Long,
        val signature: String,
    )

    private val _warmedItems = MutableStateFlow<List<FeedItem>?>(null)
    val warmedItems: StateFlow<List<FeedItem>?> = _warmedItems.asStateFlow()

    private val _meta = MutableStateFlow(WarmupMeta(revision = 0L, signature = "0"))
    val meta: StateFlow<WarmupMeta> = _meta.asStateFlow()

    fun warmedSnapshot(): List<FeedItem>? = _warmedItems.value?.takeIf { it.isNotEmpty() }

    private var precomputedHomeSections: Pair<List<Pair<String, List<FeedItem>>>, List<String>>? = null

    fun precomputedHomeSections(): Pair<List<Pair<String, List<FeedItem>>>, List<String>>? =
        precomputedHomeSections

    fun setPrecomputedHomeSections(sections: Pair<List<Pair<String, List<FeedItem>>>, List<String>>) {
        precomputedHomeSections = sections
    }

    /** 资讯缓存清理：丢掉内存快照，避免重启同进程仍用旧列表灌首屏。 */
    fun clear() {
        precomputedHomeSections = null
        _warmedItems.value = null
        _meta.value = WarmupMeta(revision = 0L, signature = "0")
    }

    fun publish(items: List<FeedItem>, revision: Long = 0L): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("FeedCacheWarmupCoordinator.publish") {
        if (items.isEmpty()) return
        val warmed = _warmedItems.value
        // 新 link 或同 link 可见字段变化都必须发布；禁止仅比 link 集合导致 UI 永远吃旧快照
        if (warmed != null && isFeedUnchangedForRefresh(warmed, items)) return
        precomputedHomeSections = null
        _warmedItems.value = items
        val signature = buildSignature(items)
        val effectiveRevision = revision.takeIf { it > 0L } ?: signature.hashCode().toLong()
        _meta.value = WarmupMeta(revision = effectiveRevision, signature = signature)
    }

    companion object {
        fun buildSignature(items: List<FeedItem>): String {
            if (items.isEmpty()) return "0"
            val sizePart = items.size.toString()
            val head = items.take(8).joinToString("|") { "${it.link}#${it.pubDate}" }
            val tail = items.takeLast(2).joinToString("|") { "${it.link}#${it.pubDate}" }
            return "$sizePart:$head:$tail"
        }
    }
}
