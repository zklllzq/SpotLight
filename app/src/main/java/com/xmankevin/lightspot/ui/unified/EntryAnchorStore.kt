package com.xmankevin.lightspot.ui.unified

import android.view.Choreographer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import com.xmankevin.lightspot.core.motion.OffscreenSide
import com.xmankevin.lightspot.ui.unified.field.unclippedBoundsInWindowByCoordinateChain

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.scrollBy

val LocalEntryAnchorKey = compositionLocalOf<String?> { null }

/** 卡片属于哪一栏的列表。父栏和子栏各记各的，收回不能拿最后布局的那一栏当所有卡片的可视区。 */
val LocalEntryListId = compositionLocalOf { EntryAnchorStore.LIST_UNSPECIFIED }

/**
 * 卡片所在的列表页（按页面语义命名，横竖屏同名）。同一篇文章会同时出现在首页、查看更多、
 * 搜索结果、关注主题里，入口键带上列表页才不会互相顶掉落点。根列表不设，键保持原样。
 */
val LocalEntryScope = compositionLocalOf<String?> { null }

/** 二级列表页：本页卡片的入口键带上 [name]，列表编号与可视区按本页单独记，横竖屏宿主共用同一个名字。 */
@androidx.compose.runtime.Composable
fun EntryListScope(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
    val listId = androidx.compose.runtime.remember(name) { EntryAnchorStore.listIdForScope(name) }
    androidx.compose.runtime.DisposableEffect(listId) {
        onDispose { EntryAnchorStore.forgetListViewport(listId) }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalEntryScope provides name,
        LocalEntryListId provides listId,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .reportEntryListViewport(listId),
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}

/** 栏目正在上下切换。这段时间子页不要露出右侧圆角和背后的压暗。 */
val LocalFluxColumnTraveling = compositionLocalOf { false }

/** 入口在屏幕上的位置。列表项还组合着时持续更新，滑出组合后只留最后一帧，转屏后新树再报一次。 */
object EntryAnchorStore {
    private val centerYByKey = HashMap<String, Float>()
    private val rectByKey = HashMap<String, Rect>()
    private val radiiByKey = HashMap<String, FloatArray>()
    /** 这张卡此刻的入口底色。主题切换后卡片重画，收回要用新色，不能停在点开那一帧。 */
    private val fillByKey = HashMap<String, Color>()
    private val anchorByKey = HashMap<String, java.lang.ref.WeakReference<LayoutCoordinates>>()
    private val exitSideByKey = HashMap<String, OffscreenSide>()
    private val attachedKeys = HashSet<String>()
    private val aliasSourceByKey = HashMap<String, String>()
    private val travelYByKey = HashMap<String, Float>()
    /** 最后一次还在列表可视区里的中心。滑出屏幕后不再改，换页方向才不会一律变成从上往下。 */
    private val visibleCenterYByKey = HashMap<String, Float>()
    /** 曾经和列表可视区相交过。迷你播放器这类不在列表里的锚点不记离开方向。 */
    private val seenInViewport = HashSet<String>()
    private val generationByKey = HashMap<String, Long>()
    private val reportSerialByKey = HashMap<String, Long>()
    private val reportedEpochByKey = HashMap<String, Int>()
    private var nextGeneration = 1L
    private var reportSerialClock = 1L
    private var orientationEpoch = 0
    private var listViewport: Rect? = null
    private val viewportByList = HashMap<Int, Rect>()
    private val listIdByKey = HashMap<String, Int>()
    /** 这张卡最后一次还在自己那一栏里的左缘。滑出或被别的列表改写后，收回仍要回到这一列。 */
    private val restLeftByKey = HashMap<String, Float>()
    private var orientationStamp: Int = -1
    /** 列表项在自己列表里的序号。和方向无关，转屏后入口没组合时靠它判断在可视区上方还是下方。 */
    private val indexByKey = HashMap<String, Int>()
    /** 各列表此刻可见的序号范围。 */
    private val visibleRangeByList = HashMap<Int, () -> IntRange?>()
    /** 各列表这个方向下最近一张还在可视区里的卡。转屏后入口没量过时，横向位置和宽度照这一列。 */
    private val rowTemplateByList = HashMap<Int, Rect>()

    const val LIST_UNSPECIFIED = 0
    const val LIST_HOME = 1
    const val LIST_PODCAST = 2
    const val LIST_SETTINGS = 3
    const val LIST_HOME_CHILD = 11
    const val LIST_PODCAST_CHILD = 12
    const val LIST_SETTINGS_CHILD = 13
    /** 不在任何列表里的固定入口（迷你播放器在底栏 / 侧栏）。不借列表可视区，也不被拉回列表那一栏。 */
    const val LIST_CHROME = 90
    private const val LIST_SCOPE_BASE = 1000
    private val listIdByScope = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** 二级列表页的列表编号：同名同号，与根列表常量不重叠。 */
    fun listIdForScope(scope: String): Int =
        listIdByScope.getOrPut(scope) { LIST_SCOPE_BASE + listIdByScope.size }

    /** [scope] 为空（根列表）时键不变。 */
    fun scoped(scope: String?, key: String): String = if (scope == null) key else "$scope|$key"

    /**
     * 这张卡这一次组合的代次。转屏时旧树的注销可能晚于新树的登记，
     * 代次对不上就不再拆，避免把还在眼前的卡记成从下方滑走。
     */
    fun acquire(key: String): Long {
        val token = nextGeneration++
        generationByKey[key] = token
        return token
    }

    fun release(key: String, token: Long) {
        if (generationByKey[key] != token) return
        generationByKey.remove(key)
        detach(key)
    }

    /**
     * 下一帧再注销。转屏时新树会先报一次位置；这一帧里的新位置取消旧树的注销，
     * 避免还在眼前的卡被记成从下方滑走。
     */
    fun scheduleRelease(key: String, token: Long) {
        if (generationByKey[key] != token) return
        val serial = reportSerialByKey[key] ?: 0L
        Choreographer.getInstance().postFrameCallback {
            if (generationByKey[key] != token) return@postFrameCallback
            if ((reportSerialByKey[key] ?: 0L) != serial) return@postFrameCallback
            release(key, token)
        }
    }

    /** 这次转屏之后有没有重新量过。转屏前的窗口坐标不能拿来当落点。 */
    fun isCurrent(key: String): Boolean = reportedEpochByKey[key] == orientationEpoch

    fun onOrientation(orientation: Int) {
        if (orientationStamp == orientation) return
        orientationStamp = orientation
        orientationEpoch++
        // 旧方向的中心不能拿来挡新树的第一帧，否则转屏后的真实位置会被当成「跳太远」丢掉。
        centerYByKey.clear()
        travelYByKey.clear()
        rowTemplateByList.clear()
    }

    fun noteListIndex(key: String, index: Int) {
        indexByKey[key] = index
    }

    fun registerVisibleRange(listId: Int, range: () -> IntRange?) {
        visibleRangeByList[listId] = range
    }

    fun unregisterVisibleRange(listId: Int, range: () -> IntRange?) {
        if (visibleRangeByList[listId] === range) visibleRangeByList.remove(listId)
    }

    /** 按列表顺序：入口在可见范围之前是上方，之后是下方；在范围里或不知道时为 null。 */
    fun orderSide(key: String): OffscreenSide? {
        val id = listIdByKey[key] ?: return null
        val index = indexByKey[key] ?: return null
        val range = visibleRangeByList[id]?.invoke() ?: return null
        return when {
            index < range.first -> OffscreenSide.Above
            index > range.last -> OffscreenSide.Below
            else -> null
        }
    }

    /** 各二级列表把某个入口滚进可视区的办法（参数是不带列表页前缀的入口键）。 */
    private val revealByList = HashMap<Int, suspend (String) -> Boolean>()

    fun registerReveal(listId: Int, reveal: suspend (String) -> Boolean) {
        revealByList[listId] = reveal
    }

    fun unregisterReveal(listId: Int, reveal: suspend (String) -> Boolean) {
        if (revealByList[listId] === reveal) revealByList.remove(listId)
    }

    /**
     * 让入口所在的列表把它滚进可视区。带列表页前缀的按前缀找二级列表；不带前缀的按入口登记时所在的根列表找。
     * 列表没登记或找不到这一项时返回 false。
     */
    suspend fun revealForReturn(key: String): Boolean {
        val scope = key.substringBefore('|', missingDelimiterValue = "")
        if (scope.isEmpty()) {
            val reveal = listIdByKey[key]?.let { revealByList[it] } ?: return false
            return reveal(key)
        }
        val reveal = revealByList[listIdForScope(scope)] ?: return false
        return reveal(key.substringAfter('|'))
    }

    /** 入口上次在列表里可见时的序号。 */
    fun listIndex(key: String): Int? = indexByKey[key]

    fun rowTemplate(listId: Int): Rect? = rowTemplateByList[listId]

    fun reportListViewport(rect: Rect) = reportListViewport(LIST_UNSPECIFIED, rect)

    fun reportListViewport(listId: Int, rect: Rect) {
        if (rect.width <= 1f || rect.height <= 1f) return
        viewportByList[listId] = rect
        if (listId == LIST_UNSPECIFIED) listViewport = rect
    }

    /** 二级列表页卸掉后它的可视区作废，不能再拿来判断别的卡。 */
    fun forgetListViewport(listId: Int) {
        viewportByList.remove(listId)
    }

    /** 这张卡自己那一栏此刻的可视区。没有归属时才用最后一次上报的那块。 */
    fun listIdOf(key: String): Int? = listIdByKey[key]

    fun restLeft(key: String): Float? = restLeftByKey[key]

    fun viewportFor(key: String): Rect? {
        val id = listIdByKey[key]
        if (id == LIST_CHROME) return null
        if (id != null) viewportByList[id]?.let { return it }
        return listViewport
    }

    fun currentListViewport(): Rect? = listViewport

    fun report(
        key: String,
        rect: Rect,
        radii: FloatArray? = null,
        coordinates: LayoutCoordinates? = null,
        listId: Int = LIST_UNSPECIFIED,
    ) {
        val resolved = resolveListId(key, rect, listId)
        listIdByKey[key] = resolved
        place(key, rect, resolved)
        if (radii != null && radii.size >= 4) radiiByKey[key] = radii
        if (coordinates != null && anchorByKey[key]?.get() !== coordinates) {
            anchorByKey[key] = java.lang.ref.WeakReference(coordinates)
        }
        reportSerialByKey[key] = ++reportSerialClock
        reportedEpochByKey[key] = orientationEpoch
        attachedKeys.add(key)
        // 列表滚动只移动卡片，不会让别名那一侧重组。位置必须在这里一起跟上，换页方向才不会反。
        for ((alias, source) in aliasSourceByKey) {
            if (source != key) continue
            listIdByKey[alias] = resolved
            place(alias, rect, resolved)
            if (radii != null && radii.size >= 4) radiiByKey[alias] = radiiByKey[key] ?: radii
            reportedEpochByKey[alias] = orientationEpoch
            attachedKeys.add(alias)
        }
    }

    /**
     * 还和列表可视区相交就清掉离开方向；整块已经离开时记下从上还是从下离开。
     * 方向只记一次，避免滑出顶之后又被复用到列表下方的位置改成「向下」。
     */
    /** 卡片还在自己那一栏里就留在那一栏。滑出后不改投到另一栏，避免一次向下离开把后面的收回全判成向下。 */
    private fun resolveListId(key: String, rect: Rect, requested: Int): Int {
        if (requested != LIST_UNSPECIFIED) return requested
        val previous = listIdByKey[key]
        if (previous != null && viewportByList[previous]?.overlaps(rect) == true) return previous
        var tighter = LIST_UNSPECIFIED
        var tighterArea = Float.POSITIVE_INFINITY
        for ((id, viewport) in viewportByList) {
            // 二级列表页的卡片自己带编号；它的可视区跟着长出 / 盖住动画缩放，不能拿来认领没写编号的卡。
            if (id == LIST_UNSPECIFIED || id >= LIST_SCOPE_BASE || !rect.overlaps(viewport)) continue
            val area = viewport.width * viewport.height
            if (area < tighterArea) {
                tighter = id
                tighterArea = area
            }
        }
        if (tighter != LIST_UNSPECIFIED) return tighter
        return previous ?: LIST_UNSPECIFIED
    }

    private fun place(key: String, rect: Rect, listId: Int) {
        val previous = centerYByKey[key]
        val viewport = viewportByList[listId] ?: if (listId == LIST_UNSPECIFIED) listViewport else null
        // 列表复用把同一张卡一下子甩到屏幕外时，不改落点，避免一次向下离开把后面的返回全变成向下飞。
        val overlapsSomeList = viewportByList.values.any { rect.overlaps(it) }
        if (
            previous != null && viewport != null &&
            kotlin.math.abs(rect.center.y - previous) > viewport.height &&
            !rect.overlaps(viewport) &&
            !overlapsSomeList
        ) {
            return
        }
        if (previous != null) travelYByKey[key] = rect.center.y - previous
        rectByKey[key] = rect
        centerYByKey[key] = rect.center.y
        if (viewport == null) return
        if (rect.overlaps(viewport)) {
            if (listId != LIST_UNSPECIFIED && listId != LIST_CHROME) rowTemplateByList[listId] = rect
            seenInViewport.add(key)
            visibleCenterYByKey[key] = rect.center.y
            restLeftByKey[key] = rect.left
            exitSideByKey.remove(key)
            return
        }
        if (key !in seenInViewport) return
        // 离开方向只记一次。滑出顶部后再被复用到列表下方，不能改成向下。
        if (exitSideByKey[key] != null) return
        val delta = travelYByKey[key] ?: 0f
        exitSideByKey[key] = when {
            rect.bottom <= viewport.top + 1f -> OffscreenSide.Above
            rect.top >= viewport.bottom - 1f -> OffscreenSide.Below
            delta < 0f -> OffscreenSide.Above
            delta > 0f -> OffscreenSide.Below
            else -> exitSideByKey[key]
                ?: if (rect.center.y < viewport.center.y) OffscreenSide.Above else OffscreenSide.Below
        }
    }

    /** 同一块入口的另一个键（播客卡片 id 和它打开的文章链接）共用位置和圆角。 */
    fun alias(aliasKey: String, sourceKey: String) {
        aliasSourceByKey[aliasKey] = sourceKey
        val rect = rectByKey[sourceKey] ?: return
        report(aliasKey, rect, radiiByKey[sourceKey], listId = listIdByKey[sourceKey] ?: LIST_UNSPECIFIED)
    }

    /** 列表项离开组合。按当时列表可视区记下是从上沿还是下沿滑走的。 */
    fun detach(key: String) {
        attachedKeys.remove(key)
        anchorByKey.remove(key)
        if (exitSideByKey.containsKey(key)) return
        if (reportedEpochByKey[key] != orientationEpoch) return
        if (key !in seenInViewport) return
        val rect = rectByKey[key] ?: return
        val viewport = viewportFor(key) ?: return
        val delta = travelYByKey[key] ?: 0f
        // 还和可视区相交：列表被卸掉或只是滑过，不是整块离开。不要记成向下离开。
        if (rect.overlaps(viewport)) return
        exitSideByKey[key] = when {
            rect.bottom <= viewport.top + 1f || delta < -8f -> OffscreenSide.Above
            rect.top >= viewport.bottom - 1f || delta > 8f -> OffscreenSide.Below
            rect.center.y < viewport.center.y -> OffscreenSide.Above
            else -> OffscreenSide.Below
        }
    }

    fun exitSide(key: String): OffscreenSide? = exitSideByKey[key]

    fun liveAnchor(key: String): LayoutCoordinates? {
        anchorByKey[key]?.get()?.takeIf { it.isAttached }?.let { return it }
        val source = aliasSourceByKey[key] ?: return null
        return anchorByKey[source]?.get()?.takeIf { it.isAttached }
    }

    fun isAttached(key: String): Boolean = key in attachedKeys

    fun centerY(key: String): Float? {
        // 文章链接同时挂在资讯卡和播客卡上。播客卡的别名才是这次点的那张。
        // 用最后一次还在屏幕里的中心，不用滑出后的位置。
        aliasSourceByKey[key]?.let { source ->
            visibleCenterYByKey[source]?.let { return it }
            centerYByKey[source]?.let { return it }
        }
        return visibleCenterYByKey[key] ?: centerYByKey[key]
    }

    /** 卡片还挂在树上时，用它此刻的窗口位置，不用转屏前记下的那一份。 */
    fun liveRect(key: String): Rect? {
        val node = liveAnchor(key) ?: aliasSourceByKey[key]?.let { liveAnchor(it) } ?: return null
        return windowRectForAnchor(node)
    }

    /**
     * 锚点此刻在窗口里的矩形。露出一截时用整张卡。
     * 整张卡的坐标和看得见的位置对不上（转屏后视图尺寸还没跟上）时，用看得见的那一块。
     */
    fun windowRectForAnchor(coords: LayoutCoordinates): Rect? {
        val visible = runCatching { coords.boundsInWindow() }.getOrNull() ?: return null
        if (visible.width <= 1f || visible.height <= 1f) return null
        val full = runCatching { unclippedWindowRect(coords) }.getOrNull()
        return preferVisibleAnchorRect(visible, full)
    }

    /**
     * 按轴取：被裁掉一截的那一轴用整张卡，没被裁的轴用看得见的位置。
     * 纵向列表只裁上下，横坐标始终跟画出来的卡片走。
     */
    internal fun preferVisibleAnchorRect(visible: Rect, full: Rect?): Rect {
        if (full == null || full.width <= 1f || full.height <= 1f) return visible
        val clippedX = full.width - visible.width > 2f
        val clippedY = full.height - visible.height > 2f
        if (!clippedX && !clippedY) {
            return if (sameAnchorPlace(visible, full)) full else visible
        }
        val left = if (clippedX) full.left else visible.left
        val top = if (clippedY) full.top else visible.top
        val width = if (clippedX) full.width else visible.width
        val height = if (clippedY) full.height else visible.height
        return Rect(left, top, left + width, top + height)
    }

    internal fun sameAnchorPlace(a: Rect, b: Rect): Boolean =
        kotlin.math.abs(a.center.x - b.center.x) <= 2f &&
            kotlin.math.abs(a.center.y - b.center.y) <= 2f &&
            kotlin.math.abs(a.width - b.width) <= 2f &&
            kotlin.math.abs(a.height - b.height) <= 2f

    /**
     * 整张卡在窗口里的矩形：带上父级缩放 / 位移，但不被列表裁掉。
     * 逐层换算：横屏列表伸进侧栏带是布局阶段往左摆一个侧栏宽，`localToWindow` 的到根偏移缓存漏掉它，会多算一个侧栏宽。
     */
    fun unclippedWindowRect(coords: LayoutCoordinates): Rect = coords.unclippedBoundsInWindowByCoordinateChain()

    fun rect(key: String): Rect? = rectByKey[key]

    /** 左上、右上、右下、左下，单位 px。没有记过时为 null。 */
    fun radii(key: String): FloatArray? = radiiByKey[key]

    fun reportFill(key: String, fill: Color) {
        if (fill == Color.Unspecified) return
        fillByKey[key] = fill
        for ((alias, source) in aliasSourceByKey) {
            if (source == key) fillByKey[alias] = fill
        }
    }

    fun fill(key: String): Color? = fillByKey[key]?.takeUnless { it == Color.Unspecified }
}

fun Modifier.reportEntryListViewport(listId: Int = EntryAnchorStore.LIST_UNSPECIFIED): Modifier = onGloballyPositioned {
    val bounds = it.boundsInWindow()
    EntryAnchorStore.reportListViewport(
        listId,
        Rect(bounds.left, bounds.top, bounds.right, bounds.bottom),
    )
}

/**
 * 二级列表登记「把入口滚进可视区」。上层页打开后转了屏，入口卡可能被挤出新方向的可视区；
 * 收回前列表（此时被上层整页盖着）先滚到这张卡，收回才落得回它。[indexOfAnchor] 给不带前缀的入口键，返回列表下标。
 */
@Composable
fun RevealEntryOnReturn(
    listState: androidx.compose.foundation.lazy.LazyListState,
    indexOfAnchor: (String) -> Int?,
) {
    val listId = LocalEntryListId.current
    val latestIndexOf = androidx.compose.runtime.rememberUpdatedState(indexOfAnchor)
    DisposableEffect(listState, listId) {
        val reveal: suspend (String) -> Boolean = reveal@{ key ->
            val index = latestIndexOf.value(key) ?: return@reveal false
            listState.scrollToItem(index)
            // 顶到可视区最上沿会压在顶栏下面，往下让出三分之一屏。
            val viewport = listState.layoutInfo.viewportSize.height
            if (viewport > 0) listState.scrollBy(-viewport / 3f)
            true
        }
        EntryAnchorStore.registerReveal(listId, reveal)
        onDispose { EntryAnchorStore.unregisterReveal(listId, reveal) }
    }
}

/** 列表登记可见序号范围和各项序号。转屏后入口不在可视区、没重新量过时，收回按顺序判断往上还是往下飞。 */
@Composable
fun ReportEntryListOrder(
    listId: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    /** 列表项键换成入口键；项键与入口键不同名的列表（首页资讯卡）传入，换不出的项不登记。 */
    anchorKeyOf: (Any) -> String? = { it as? String },
) {
    val entryScope = LocalEntryScope.current
    val latestAnchorKeyOf = androidx.compose.runtime.rememberUpdatedState(anchorKeyOf)
    LaunchedEffect(listState, listId, entryScope) {
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            (visible.firstOrNull()?.index ?: -1) to (visible.lastOrNull()?.index ?: -1)
        }.collect {
            for (item in listState.layoutInfo.visibleItemsInfo) {
                latestAnchorKeyOf.value(item.key)?.let { key ->
                    EntryAnchorStore.noteListIndex(EntryAnchorStore.scoped(entryScope, key), item.index)
                }
            }
        }
    }
    DisposableEffect(listState, listId) {
        val range: () -> IntRange? = {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) null else visible.first().index..visible.last().index
        }
        EntryAnchorStore.registerVisibleRange(listId, range)
        onDispose { EntryAnchorStore.unregisterVisibleRange(listId, range) }
    }
}

/** 卡片滚动时每帧都会上报位置；圆角只随尺寸 / 形状 / 密度变，按这三样缓存，不在每帧重建轮廓。 */
internal class CardAnchorRadiiCache {
    private var size = androidx.compose.ui.geometry.Size.Unspecified
    private var shape: androidx.compose.ui.graphics.Shape? = null
    private var density: androidx.compose.ui.unit.Density? = null
    private var radii: FloatArray? = null

    fun radii(
        shape: androidx.compose.ui.graphics.Shape,
        size: androidx.compose.ui.geometry.Size,
        density: androidx.compose.ui.unit.Density,
    ): FloatArray? {
        if (shape == this.shape && size == this.size && density == this.density) return radii
        this.shape = shape
        this.size = size
        this.density = density
        return FluxGrowOriginStore.cornerRadii(shape, size, density).also { radii = it }
    }
}

internal fun reportCardAnchor(
    key: String?,
    coords: androidx.compose.ui.layout.LayoutCoordinates,
    shape: androidx.compose.ui.graphics.Shape,
    density: androidx.compose.ui.unit.Density,
    radiiCache: CardAnchorRadiiCache,
    listId: Int = EntryAnchorStore.LIST_UNSPECIFIED,
) {
    if (key == null || !coords.isAttached) return
    val visual = EntryAnchorStore.windowRectForAnchor(coords) ?: return
    EntryAnchorStore.report(
        key,
        visual,
        radiiCache.radii(shape, visual.size, density),
        coords,
        listId,
    )
}
