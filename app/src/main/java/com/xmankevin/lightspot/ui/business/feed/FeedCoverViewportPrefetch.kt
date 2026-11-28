package com.xmankevin.lightspot.ui.business.feed

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.bitmapConfig
import coil3.size.Size
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.data.image.scheduleImageCachePersistFromCoil
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.home.feedItemPrimaryCoverUrl
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine

/** 视口下方（滑动方向）预热的卡片数。 */
internal const val FeedCoverPrefetchAhead = 8

/** 视口上方（反方向）预热的卡片数。 */
internal const val FeedCoverPrefetchBehind = 3

/** 预热结果累计到该数量即合并通知一次；队列清空时也会通知。 */
private const val FeedCoverPrefetchNotifyBatch = 4

/**
 * 资讯卡片列表中一张卡片的 Lazy key 与封面地址（按列表顺序）。
 * [coverUrl] 为 null 的卡片仍需列入，以保持顺序位置连续。
 */
@Immutable
data class FeedCoverPrefetchEntry(
    val lazyKey: Any,
    val coverUrl: String?,
)

fun feedCoverPrefetchEntries(
    items: List<FeedItem>,
    lazyKey: (FeedItem) -> Any,
): List<FeedCoverPrefetchEntry> = items.map { item ->
    FeedCoverPrefetchEntry(lazyKey(item), httpCoverUrlOrNull(feedItemPrimaryCoverUrl(item)))
}

internal fun httpCoverUrlOrNull(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val isHttp = trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    return trimmed.takeIf { isHttp }
}

internal data class FeedCoverPrefetchIndex(val entries: List<FeedCoverPrefetchEntry>) {
    private val positionByKey: Map<Any, Int> = HashMap<Any, Int>(entries.size * 2).also { map ->
        entries.forEachIndexed { i, entry -> map.putIfAbsent(entry.lazyKey, i) }
    }

    fun positionOf(lazyKey: Any): Int? = positionByKey[lazyKey]
}

/** 视口内资讯卡片在 [FeedCoverPrefetchIndex] 中的首末位置；视口内无卡片时为 [None]。 */
internal data class FeedCoverVisibleSpan(val first: Int, val last: Int) {
    companion object {
        val None = FeedCoverVisibleSpan(-1, -1)
    }
}

internal fun visibleFeedCoverSpan(
    index: FeedCoverPrefetchIndex,
    visibleKeys: List<Any>,
): FeedCoverVisibleSpan {
    var first = Int.MAX_VALUE
    var last = -1
    for (key in visibleKeys) {
        val pos = index.positionOf(key) ?: continue
        if (pos < first) first = pos
        if (pos > last) last = pos
    }
    return if (last < 0) FeedCoverVisibleSpan.None else FeedCoverVisibleSpan(first, last)
}

/**
 * 按滑动方向排出待预热封面（近者优先、去重、不含视口内卡片）。
 * 视口内没有卡片（页首摘要 / 标题区占满屏）时预热列表开头 [ahead] 张。
 */
internal fun planFeedCoverPrefetch(
    index: FeedCoverPrefetchIndex,
    span: FeedCoverVisibleSpan,
    towardStart: Boolean,
    ahead: Int = FeedCoverPrefetchAhead,
    behind: Int = FeedCoverPrefetchBehind,
): List<String> {
    val entries = index.entries
    if (entries.isEmpty()) return emptyList()
    val out = LinkedHashSet<String>()
    fun addPositions(positions: IntProgression) {
        for (i in positions) entries[i].coverUrl?.let(out::add)
    }
    if (span == FeedCoverVisibleSpan.None) {
        addPositions(0 until minOf(ahead, entries.size))
        return out.toList()
    }
    fun after(count: Int): IntProgression = (span.last + 1)..minOf(span.last + count, entries.lastIndex)
    fun before(count: Int): IntProgression = (span.first - 1) downTo maxOf(span.first - count, 0)
    if (towardStart) {
        addPositions(before(ahead))
        addPositions(after(behind))
    } else {
        addPositions(after(ahead))
        addPositions(before(behind))
    }
    return out.toList()
}

internal enum class FeedCoverPrefetchOutcome { Skipped, RepositoryWarmed, NetworkLoaded, Failed }

/**
 * 单张封面后台预热：Repository → Coil 磁盘，未命中则联网；
 * 再按与 [FeedCardCoverImage] 完全一致的 key / 尺寸 / RGB_565 解码进内存，卡片进视口首帧即命中。
 */
internal object FeedCoverWarmup {
    suspend fun prefetch(context: Context, url: String, sizePx: Int): FeedCoverPrefetchOutcome {
        if (FeedCoverLoadCoordinator.coverUrlUiState(url).coverLoadFailed) {
            return FeedCoverPrefetchOutcome.Skipped
        }
        val cacheKey = FeedCoverImageCacheKeys.forHttpCoverUrl(url)
        val loader = SingletonImageLoader.get(context)
        if (loader.memoryCache?.get(MemoryCache.Key(cacheKey)) != null) {
            return FeedCoverPrefetchOutcome.Skipped
        }
        val warmed = FeedCoverDependencies.warmFeedCoverCoilFromRepository(context, url, sizePx)
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(if (warmed) CachePolicy.DISABLED else CachePolicy.ENABLED)
            .size(Size(sizePx, sizePx))
            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
            .build()
        if (loader.execute(request) !is SuccessResult) return FeedCoverPrefetchOutcome.Failed
        FeedCoverLoadCoordinator.seedL1ResolvedModel(url, url)
        if (warmed) return FeedCoverPrefetchOutcome.RepositoryWarmed
        scheduleImageCachePersistFromCoil(context, url, cacheKey)
        return FeedCoverPrefetchOutcome.NetworkLoaded
    }
}

/**
 * 资讯卡片列表「前方预热」：只读布局信息（不触发重组）定位视口内卡片，
 * 在 IO 上逐张预热滑动方向前方 [FeedCoverPrefetchAhead] 张、反方向 [FeedCoverPrefetchBehind] 张封面。
 *
 * - 首页首帧之后才启动，不占冷启动；串行执行，最多占 Coil 解码池一个槽位。
 * - 卡片自身「滑动中不解析 / 不联网」门控保持不变，本组件只负责提前把图放进内存。
 * - 离开组合即取消。所有包含资讯卡片的 Lazy 列表都必须接入（见 FeedCoverPrefetchCoverageGuardTest）。
 *
 * @param entries 建表函数（捕获当前列表），在首页就绪后于 [ioDispatcher] 上调用；列表变化时调用方换一个新函数。
 *   页面组合阶段只 remember 函数本身，不得遍历列表建表。
 */
@Composable
fun FeedCoverViewportPrefetch(
    listState: LazyListState,
    entries: () -> List<FeedCoverPrefetchEntry>,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    if (LocalInspectionMode.current) return
    val appContext = LocalContext.current.applicationContext
    val sizePx = with(LocalDensity.current) { FeedCardCoverDecodeSize.roundToPx() }
    val entriesState = rememberUpdatedState(entries)
    LaunchedEffect(listState, appContext, sizePx, ioDispatcher) {
        FeedCoverDependencies.awaitHomeReady()
        val targets = MutableStateFlow<List<String>>(emptyList())
        launch(ioDispatcher) { runFeedCoverPrefetchWorker(appContext, sizePx, targets) }
        val indexFlow = snapshotFlow { entriesState.value }
            .map { build -> withContext(ioDispatcher) { FeedCoverPrefetchIndex(build()) } }
        val visibleKeysFlow = snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }
        var previousFirst = -1
        combine(indexFlow, visibleKeysFlow) { idx, keys -> idx to visibleFeedCoverSpan(idx, keys) }
            .distinctUntilChanged()
            .collect { (idx, span) ->
                val towardStart = previousFirst >= 0 && span.first in 0 until previousFirst
                if (span.first >= 0) previousFirst = span.first
                targets.value = planFeedCoverPrefetch(idx, span, towardStart)
            }
    }
}

private suspend fun runFeedCoverPrefetchWorker(
    context: Context,
    sizePx: Int,
    targets: StateFlow<List<String>>,
) {
    val attempted = HashSet<String>()
    val warmed = HashSet<String>()
    val loaded = HashSet<String>()
    fun flush() {
        if (warmed.isEmpty() && loaded.isEmpty()) return
        FeedCoverLoadCoordinator.notifyCoversPrefetched(warmed.toSet(), loaded.toSet())
        warmed.clear()
        loaded.clear()
    }
    try {
        while (true) {
            val plan = targets.value
            val next = plan.firstOrNull { it !in attempted }
            if (next == null) {
                flush()
                targets.first { it != plan }
                continue
            }
            attempted += next
            when (FeedCoverWarmup.prefetch(context, next, sizePx)) {
                FeedCoverPrefetchOutcome.RepositoryWarmed -> warmed += next
                FeedCoverPrefetchOutcome.NetworkLoaded -> loaded += next
                FeedCoverPrefetchOutcome.Skipped, FeedCoverPrefetchOutcome.Failed -> Unit
            }
            if (warmed.size + loaded.size >= FeedCoverPrefetchNotifyBatch) flush()
        }
    } finally {
        flush()
    }
}
