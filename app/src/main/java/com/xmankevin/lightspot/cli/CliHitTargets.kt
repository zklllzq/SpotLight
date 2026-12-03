package com.xmankevin.lightspot.cli

import android.view.View
import androidx.annotation.MainThread
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentKeys
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentValues
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 命令目录登记的真实命中框（窗口坐标）。
 * 供 [CliFinger] 注入 DOWN/MOVE/UP，禁止用截图让模型猜点。
 */
object CliHitTargets {
    data class Box(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        fun centerX(): Float = (left + right) / 2f
        fun centerY(): Float = (top + bottom) / 2f
        fun isValid(): Boolean = right > left && bottom > top
        fun area(): Float = (right - left).coerceAtLeast(0f) * (bottom - top).coerceAtLeast(0f)
        fun contains(x: Float, y: Float): Boolean =
            isValid() && x in left..right && y in top..bottom
        fun height(): Float = (bottom - top).coerceAtLeast(0f)
        fun containsBox(other: Box): Boolean =
            isValid() && other.isValid() &&
                other.left >= left && other.right <= right &&
                other.top >= top && other.bottom <= bottom
        fun isOnScreen(frame: CliWindowFrame?): Boolean {
            if (!isValid()) return false
            val host = frame ?: return true
            return CliHitGeometry.windowPointInView(centerX(), centerY(), host.left, host.top, host.width, host.height)
        }
    }

    /**
     * 目标去掉顶/底 chrome 遮挡后的可点区域；完全被压住则 null。
     *
     * 列表滑到中途时，第一张卡的上沿会落到顶栏底下：[Box.isOnScreen] 只看中心点在不在窗口里，
     * 于是 CLI 会对着顶栏按下去，按压光晕亮了但产品动作不发生（实测 article.open 稳定
     * `缺少真实内容:article.close`）。可点判定必须与 [CliListFlingLane.open] 用同一套避让几何。
     */
    fun tappable(id: String, frame: CliWindowFrame?): Box? {
        if (id == "home.refresh") return pullOnNewsList(frame)
        val raw = get(id) ?: return null
        // 先丢掉画到屏幕外的那截，避免中心被拉到 y≈0 或贴着屏幕底。
        val box = CliHitGeometry.intersectWindow(raw, frame) ?: return null
        // 查看更多只剩贴在屏幕底的一条时，也必须用列表空档判断。
        // 整段高度不到 80 就改走下面的裁切，会按进系统手势区，专题页不会开。
        if (frame != null &&
            (id.startsWith("home.heap.more.") ||
                (id.startsWith("article.card.") && box.height() >= 80f))
        ) {
            val visible = CliHitGeometry.visibleListRow(
                box = box,
                topBar = occlusion("top_bar"),
                bottomBar = occlusion("bottom_bar"),
                navRail = occlusion("nav_rail"),
                viewTop = frame.top.toFloat(),
                viewHeight = frame.height.toFloat(),
                bottomInset = maxOf(48f, frame.gestureStartThresholdPx.toFloat()),
                minHeight = if (id.startsWith("home.heap.more.")) 48f else 80f,
            )
            if (visible != null) {
                if (!id.startsWith("article.card.")) return visible
                val lane = viewport("news")?.let { CliListFlingLane.open(it, "news") }
                val inLane = if (lane != null) {
                    CliHitGeometry.pressInsideListLane(visible, lane, minHeight = 80f)
                } else {
                    visible
                }
                if (inLane != null) return inLane
                return null
            }
            if (id.startsWith("article.card.")) {
                val top = occlusion("top_bar")
                val bottom = occlusion("bottom_bar")
                val rail = occlusion("nav_rail")
                android.util.Log.i(
                    "LightSpotCli",
                    "visible row null cy=${box.centerY()} viewH=${frame.height} " +
                        "topBar=${top?.bottom} bottomBar=${bottom?.top} " +
                        "railR=${rail?.right} cardX=${box.left}-${box.right}",
                )
            }
            if (id.startsWith("home.heap.more.")) {
                android.util.Log.i(
                    "LightSpotCli",
                    "heap more not tappable id=$id top=${box.top} bottom=${box.bottom} cy=${box.centerY()}",
                )
                return null
            }
        }
        val clipped = CliHitGeometry.clipAgainstChrome(
            targetId = id,
            box = box,
            occlusions = snapshotOcclusions(),
            chromeHits = snapshotHits().filter { CliListFlingLane.isChromeHitId(it.first) },
            listViewports = snapshotViewports(),
        ) ?: return null
        if (frame != null && id.startsWith("article.card.")) {
            val cy = clipped.centerY() - frame.top
            val edge = 120f
            if (cy < edge || cy > frame.height - edge) return null
        }
        return clipped.takeIf { it.isOnScreen(frame) }
    }

    /**
     * 这个编号自己还能按的区域。
     * 只挖掉中心落在目标里面、而且比目标小的子按钮。
     * 盖在下层页面上的命中框只是矩形重叠，不是这个按钮上的子控件，不能拿来把目标裁没。
     * 挖完没有够大的一块就返回 null，调用方不得退回中心点。
     */
    fun exclusivePress(id: String): Box? {
        val target = get(id) ?: return null
        val obstacles = snapshotHits().mapNotNull { (hit, box) ->
            if (hit == id || !box.isValid()) null
            else if (CliHitGeometry.isChildControl(target, box)) box
            else null
        }
        return CliHitGeometry.exclusivePress(target, obstacles)
    }

    /**
     * 只在已经看得见的那一块里挖掉子按钮。
     * 整张卡最大的空区可能藏在顶栏下，不能拿它和可见区域求交后变成空。
     */
    fun exclusivePressIn(id: String, region: Box): Box? {
        val full = get(id) ?: return null
        if (!region.isValid()) return null
        val obstacles = snapshotHits().mapNotNull { (hit, box) ->
            if (hit == id || !box.isValid()) null
            else if (CliHitGeometry.isChildControl(full, box) && CliHitGeometry.overlaps(region, box)) box
            else null
        }
        return CliHitGeometry.exclusivePress(region, obstacles)
    }

    /**
     * 播客卡的标题在星星左边。换栏后另外两个栏目的命中框仍叠在这张卡上，
     * 用整卡挖空会把标题挖没，于是对着列表空甩。标题行只按星星左边。
     */
    fun podcastTitlePress(id: String, frame: CliWindowFrame?): Box? {
        if (!id.startsWith("podcast.select.")) return null
        val card = get(id) ?: return null
        val episode = id.removePrefix("podcast.select.")
        val star = get("podcast.favorite.toggle.$episode") ?: return null
        if (!card.contains(star.centerX(), star.centerY())) return null
        var left = card.left
        var top = star.top
        var right = star.left
        var bottom = star.bottom
        occlusion("top_bar")?.let { bar ->
            if (bar.bottom > top && bar.top < bottom) top = bar.bottom
        }
        viewport("podcast")?.let { raw ->
            val lane = CliListFlingLane.open(raw, "podcast")
            if (lane.top > top) top = lane.top
            if (lane.bottom < bottom) bottom = lane.bottom
            if (lane.left > left) left = lane.left
            if (lane.right < right) right = lane.right
        }
        get("podcast.open.article.$episode")?.let { article ->
            if (article.top < bottom && article.bottom > top && article.left < right) {
                bottom = minOf(bottom, article.top)
            }
        }
        val band = Box(left, top, right, bottom)
        if (!band.isValid() || band.height() < 8f || band.right - band.left < 48f) return null
        return CliHitGeometry.intersectWindow(band, frame)?.takeIf { it.isOnScreen(frame) }
    }

    /**
     * 下拉命中框铺满首页。横屏时它的中心会落到右栏或侧栏上，按普通按钮裁就会判成点不到。
     * 能拉的是左栏里那份资讯列表，避开侧栏、顶栏和底栏。
     */
    private fun pullOnNewsList(frame: CliWindowFrame?): Box? {
        val raw = get("home.refresh") ?: return null
        val windowed = CliHitGeometry.intersectWindow(raw, frame) ?: return null
        val news = viewport("news")
        var left = windowed.left
        var top = windowed.top
        var right = windowed.right
        var bottom = windowed.bottom
        if (news != null && news.isValid()) {
            left = maxOf(left, news.left)
            top = maxOf(top, news.top)
            right = minOf(right, news.right)
            bottom = minOf(bottom, news.bottom)
        }
        occlusion("nav_rail")?.let { rail ->
            if (rail.right > left && rail.left < right) left = maxOf(left, rail.right)
        }
        occlusion("top_bar")?.let { bar ->
            if (bar.bottom > top && bar.top < bottom) top = maxOf(top, bar.bottom)
        }
        occlusion("bottom_bar")?.let { bar ->
            if (bar.top < bottom && bar.bottom > top) bottom = minOf(bottom, bar.top)
        }
        val box = Box(left, top, right, bottom)
        if (!box.isValid() || box.height() < 80f || right - left < 80f) return null
        return box.takeIf { it.isOnScreen(frame) }
    }

    data class LayeredBox(
        val layer: String,
        val box: Box,
    )

    data class NamedScroller(
        val surface: String,
        val state: LazyListState,
    )

    private val boxes = ConcurrentHashMap<String, CopyOnWriteArrayList<LayeredBox>>()
    val scrollers = CopyOnWriteArrayList<NamedScroller>()
    private val viewports = ConcurrentHashMap<String, Box>()
    private val occlusions = ConcurrentHashMap<String, Box>()

    /** 本进程里刚点中的播客卡。播放键必须落在这一张上，不能改去点更靠上的另一张。 */
    @Volatile
    private var pinnedPodcastSelectId: String? = null

    fun pinPodcastSelect(id: String) {
        if (id.startsWith("podcast.select.")) pinnedPodcastSelectId = id
    }

    fun pinnedPodcastPlayId(): String? {
        val card = pinnedPodcastSelectId ?: return null
        if (!card.startsWith("podcast.select.")) return null
        val playId = "podcast.transport.play." + card.removePrefix("podcast.select.")
        return playId.takeIf { get(it) != null }
    }

    fun put(
        id: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        layer: String = "default",
    ) {
        if (id.isBlank()) return
        val next = LayeredBox(layer, Box(left, top, right, bottom))
        val list = boxes.getOrPut(id) { CopyOnWriteArrayList() }
        list.removeAll { it.layer == layer }
        list.add(next)
    }

    /**
     * 只撤掉这一层自己写下的那一框。
     * 同一编号被当前页重新登记后，离屏栏的注销不得把新框删掉。
     */
    fun unpublishOwnedHit(
        id: String,
        layer: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        valid: Boolean,
    ): Boolean {
        if (!valid) return false
        val mine = boxes[id]?.firstOrNull { it.layer == layer }?.box ?: return false
        if (kotlin.math.abs(mine.left - left) > 1f ||
            kotlin.math.abs(mine.top - top) > 1f ||
            kotlin.math.abs(mine.right - right) > 1f ||
            kotlin.math.abs(mine.bottom - bottom) > 1f
        ) {
            return false
        }
        remove(id, layer)
        return true
    }

    fun remove(id: String, layer: String? = null) {
        if (layer == null) {
            boxes.remove(id)
            return
        }
        boxes[id]?.removeAll { it.layer == layer }
        if (boxes[id].isNullOrEmpty()) boxes.remove(id)
    }

    fun get(id: String): Box? {
        val list = boxes[id] ?: return null
        val prefer = CliHost.preferredHitLayer
        if (!prefer.isNullOrBlank()) {
            list.firstOrNull { it.layer == prefer }?.box?.let { return it }
        }
        return list.maxByOrNull { it.box.area() }?.box
    }

    fun firstIdPrefix(prefix: String): String? =
        boxes.keys.firstOrNull { it.startsWith(prefix) }

    /**
     * 优先屏幕上最靠上、且没被 chrome 压住的前缀命中；一个都点不到时再退回任意一条
     * （由调用方的 ensureVisible 滑出来）。
     */
    fun firstLivePrefix(prefix: String): String? {
        if (prefix.isBlank()) return null
        // 刚选中的那张卡优先。没选过时，播放键必须是自己还能点中的那一颗：
        // 卡的标题露出来、播放键却被盖住时，不能拿这张卡的键去打在上一张的位置上。
        if (prefix == "podcast.transport.play.") pinnedPodcastPlayId()?.let { return it }
        val frame = CliWindowFrame.capture()
        if (prefix == "podcast.transport.play.") {
            val card = firstLivePrefix("podcast.select.")
            if (card != null && card.startsWith("podcast.select.")) {
                val playId = "podcast.transport.play." + card.removePrefix("podcast.select.")
                if (podcastPlayPress(playId, frame) != null) return playId
            }
        }
        val matches = boxes.keys.filter { it.startsWith(prefix) }
        val tappable = matches
            .mapNotNull { id -> tappable(id, frame)?.let { id to it } }
            .minByOrNull { it.second.top }
            ?.first
        if (tappable != null) return tappable
        // 最靠上的那颗还被顶栏/底栏压住时，就甩这一颗，不要改去点哈希序里更靠后的一张。
        val onScreen = matches
            .mapNotNull { id -> get(id)?.takeIf { box -> box.isOnScreen(frame) }?.let { id to it } }
            .minByOrNull { it.second.top }
            ?.first
        if (prefix == "home.heap.more.") return onScreen
        return onScreen ?: matches.minByOrNull { get(it)?.top ?: Float.MAX_VALUE }
    }

    /**
     * 选中那张卡上的播放键。中心落在这张卡里才算。
     * 找不到就别去甩列表：甩开会把刚选中的卡划走。
     */
    fun playButtonOnCard(playId: String): Box? {
        if (!playId.startsWith("podcast.transport.play.")) return null
        val episode = playId.removePrefix("podcast.transport.play.")
        val card = get("podcast.select.$episode") ?: return null
        val button = get(playId) ?: return null
        if (!card.contains(button.centerX(), button.centerY())) return null
        if (!card.isOnScreen(CliWindowFrame.capture())) return null
        return button
    }

    /**
     * 这张卡上的播放键还能按的区域。
     * 别的栏目留在树上的命中框（设置行、首页卡）会叠在同一坐标上，不能拿来把播放键判成被盖住。
     * 只躲开真的顶栏、底栏、侧栏，以及播客页自己的控件。
     */
    fun podcastPlayPress(id: String, frame: CliWindowFrame?): Box? {
        val button = playButtonOnCard(id) ?: return null
        val chrome = snapshotHits().filter { (hit, _) ->
            hit != id &&
                CliListFlingLane.isChromeHitId(hit) &&
                CliListFlingLane.hitCoversThisList(hit, "podcast")
        }
        return CliHitGeometry.clipAgainstChrome(
            targetId = id,
            box = button,
            occlusions = snapshotOcclusions(),
            chromeHits = chrome,
            listViewports = snapshotViewports(),
        )?.takeIf { it.isOnScreen(frame) }
    }

    fun clear() {
        boxes.clear()
        viewports.clear()
        occlusions.clear()
        pinnedPodcastSelectId = null
    }

    fun registerScroller(state: LazyListState, surface: String = "lazy") {
        if (scrollers.none { it.state === state }) {
            scrollers.add(NamedScroller(surface, state))
        }
    }

    fun unregisterScroller(state: LazyListState) {
        scrollers.removeAll { it.state === state }
    }

    fun putViewport(surface: String, left: Float, top: Float, right: Float, bottom: Float) {
        if (surface.isBlank()) return
        viewports[surface] = Box(left, top, right, bottom)
    }

    fun removeViewport(surface: String) {
        viewports.remove(surface)
    }

    fun viewportNames(): Set<String> = snapshotConcurrentKeys(viewports)

    fun snapshotViewports(): List<Box> = snapshotConcurrentValues(viewports)

    fun viewport(surfaceContains: String?): Box? {
        if (surfaceContains.isNullOrBlank()) {
            return viewports.values.maxByOrNull { it.area() }
        }
        return viewports.entries
            .filter { it.key.contains(surfaceContains) }
            .maxByOrNull { it.value.area() }
            ?.value
    }

    fun putOcclusion(role: String, left: Float, top: Float, right: Float, bottom: Float) {
        if (role.isBlank()) return
        occlusions[role] = Box(left, top, right, bottom)
    }

    fun removeOcclusion(role: String) {
        occlusions.remove(role)
    }

    fun occlusion(role: String): Box? = occlusions[role]

    fun snapshotOcclusions(): List<Box> = snapshotConcurrentValues(occlusions)

    fun snapshotHits(): List<Pair<String, Box>> =
        boxes.flatMap { (id, list) -> list.map { id to it.box } }
}

object CliHitGeometry {
    /** 裁剩这么高才算点得到；再薄的一条按下去会命中 chrome。 */
    const val MinTapHeight = 24f

    /**
     * 只裁上下边，不在中间挖洞：顶栏压住上沿就把 top 推到遮挡下沿，底栏压住下沿同理。
     *
     * **仅对落在列表视口（[Modifier.cliListViewport]）内的滚动内容生效**。overlay 上的固定控件
     * （竖屏文章的 article.close / article.menu）不参与：它盖在首页之上，而下层首页的
     * top_bar 遮挡框仍常驻注册，一并裁会把 overlay 按钮整块判死（实测 article.close 连 tap
     * 都不发）。chrome 自身与整块落在遮挡内的子元素同样不裁。
     */
    fun clipAgainstChrome(
        targetId: String,
        box: CliHitTargets.Box,
        occlusions: List<CliHitTargets.Box>,
        chromeHits: List<Pair<String, CliHitTargets.Box>>,
        listViewports: List<CliHitTargets.Box>,
    ): CliHitTargets.Box? {
        if (!box.isValid()) return null
        if (CliListFlingLane.isChromeHitId(targetId)) return box
        val listRow = targetId.startsWith("article.card.") ||
            targetId.startsWith("podcast.select.") ||
            targetId.startsWith("podcast.transport.")
        if (!listRow && occlusions.any { it.containsBox(box) }) return box
        val insideList = listViewports.any { it.contains(box.centerX(), box.centerY()) }
        if (!insideList && !listRow) {
            // 卡的中心已经滑出列表视口、进了顶栏或底栏：不能拿视口外的中心去点 chrome。
            val slippedOut = listViewports.any { viewport ->
                box.centerX() in viewport.left..viewport.right &&
                    (box.centerY() < viewport.top || box.centerY() > viewport.bottom)
            }
            if (slippedOut) return null
            return box
        }
        var top = box.top
        var bottom = box.bottom
        val blockers = occlusions.asSequence() +
            chromeHits.asSequence().filter { it.first != targetId }.map { it.second }
        for (occ in blockers) {
            if (!occ.isValid()) continue
            if (occ.right <= box.left || occ.left >= box.right) continue
            if (occ.contains(box.centerX(), box.centerY())) {
                // 布局中心落在顶栏或底栏里：只留视口里、遮挡外的那一段。
                fun visibleLen(edgeTop: Float, edgeBottom: Float): Float =
                    listViewports.maxOfOrNull { viewport ->
                        (minOf(edgeBottom, viewport.bottom) - maxOf(edgeTop, viewport.top)).coerceAtLeast(0f)
                    } ?: (edgeBottom - edgeTop).coerceAtLeast(0f)
                val belowVisible = visibleLen(occ.bottom, box.bottom)
                val aboveVisible = visibleLen(box.top, occ.top)
                if (belowVisible >= MinTapHeight && belowVisible >= aboveVisible) {
                    top = maxOf(top, occ.bottom)
                } else if (aboveVisible >= MinTapHeight) {
                    bottom = minOf(bottom, occ.top)
                } else {
                    top = bottom
                }
                continue
            }
            // 卡片从顶栏上方伸下来时，中心会落在 y≈0。把可点区域推到遮挡下沿，别去点屏幕顶。
            val cutsTop = occ.bottom > top && occ.bottom < bottom &&
                (occ.top <= top || box.centerY() < occ.bottom)
            if (cutsTop) top = maxOf(top, occ.bottom)
            if (occ.bottom >= bottom && occ.top < bottom && occ.top > top) {
                bottom = minOf(bottom, occ.top)
            }
        }
        if (bottom - top < MinTapHeight) return null
        return CliHitTargets.Box(box.left, top, box.right, bottom)
    }

    /**
     * 资讯卡 / 查看更多可点的那一块。
     * 横屏 [navRail] 从屏幕顶拉到屏幕底，不能拿它的底边当顶栏，否则每张卡的中心都会被判进顶栏。
     * 侧栏只从左右裁掉盖住的一截。
     */
    fun visibleListRow(
        box: CliHitTargets.Box,
        topBar: CliHitTargets.Box?,
        bottomBar: CliHitTargets.Box?,
        navRail: CliHitTargets.Box?,
        viewTop: Float,
        viewHeight: Float,
        bottomInset: Float = 48f,
        minHeight: Float = 80f,
    ): CliHitTargets.Box? {
        if (!box.isValid() || viewHeight <= 0f) return null
        var left = box.left
        var right = box.right
        if (navRail != null && navRail.isValid() && navRail.right > left && navRail.left < right) {
            val rightOfRail = right - navRail.right
            val leftOfRail = navRail.left - left
            if (rightOfRail >= 48f) left = maxOf(left, navRail.right)
            else if (leftOfRail >= 48f) right = minOf(right, navRail.left)
        }
        if (right - left < 48f) return null
        val topLimit = topBar?.bottom ?: viewTop
        val insetLimit = viewTop + viewHeight - bottomInset
        val bottomLimit = minOf(bottomBar?.top ?: insetLimit, insetLimit)
        val top = maxOf(box.top, topLimit)
        val bottom = minOf(box.bottom, bottomLimit)
        if (bottom - top < minHeight) return null
        return CliHitTargets.Box(left, top, right, bottom)
    }

    /**
     * 按下区域必须落在列表空档里。
     * 横屏底栏遮挡比系统手势区更高时，卡片中心会落在空档下面，点下去页面不会开。
     */
    fun pressInsideListLane(
        row: CliHitTargets.Box,
        lane: CliHitTargets.Box,
        minHeight: Float,
    ): CliHitTargets.Box? {
        if (!row.isValid() || !lane.isValid()) return null
        val left = maxOf(row.left, lane.left)
        val right = minOf(row.right, lane.right)
        val top = maxOf(row.top, lane.top)
        val bottom = minOf(row.bottom, lane.bottom)
        if (right - left < 48f || bottom - top < minHeight) return null
        return CliHitTargets.Box(left, top, right, bottom)
    }

    /** 目标中心在空档中线之下，才往列表末尾甩，把它往上送。 */
    fun scrollTowardEnd(centerY: Float, laneTop: Float, laneBottom: Float): Boolean =
        centerY > (laneTop + laneBottom) / 2f

    /**
     * 一次把目标中心送进空档中线。行程封顶在空档高度的 85%，避免甩出列表；
     * 空档比 120px 的地板还矮时，以封顶为准。
     */
    fun revealTravelPx(centerY: Float, laneTop: Float, laneBottom: Float): Float {
        val mid = (laneTop + laneBottom) / 2f
        val cap = (laneBottom - laneTop).coerceAtLeast(1f) * 0.85f
        val need = kotlin.math.abs(centerY - mid)
        return need.coerceIn(minOf(120f, cap), cap)
    }

    fun overlaps(a: CliHitTargets.Box, b: CliHitTargets.Box): Boolean =
        a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    /**
     * 子按钮：中心在目标里，并且不比目标更大。
     * 父页面、底栏、旁边的控件中心都在目标外面，不算子按钮。
     */
    fun isChildControl(target: CliHitTargets.Box, other: CliHitTargets.Box): Boolean {
        if (!target.contains(other.centerX(), other.centerY())) return false
        return other.area() <= target.area() * 1.02f
    }

    /**
     * 目标矩形里不与任何其他按钮重叠的最大一块。
     * 没有够 8×8 的空区就返回 null。
     */
    fun exclusivePress(
        target: CliHitTargets.Box,
        obstacles: List<CliHitTargets.Box>,
    ): CliHitTargets.Box? = largestClear(target, obstacles)

    private fun largestClear(
        region: CliHitTargets.Box,
        obstacles: List<CliHitTargets.Box>,
    ): CliHitTargets.Box? {
        if (region.right - region.left < 8f || region.height() < 8f) return null
        val blocking = obstacles.filter { overlaps(region, it) }
        if (blocking.isEmpty()) return region
        val obstacle = blocking.maxBy { overlapArea(region, it) }
        val rest = obstacles.filter { it !== obstacle }
        val pieces = arrayOf(
            CliHitTargets.Box(region.left, region.top, region.right, obstacle.top.coerceAtMost(region.bottom)),
            CliHitTargets.Box(region.left, obstacle.bottom.coerceAtLeast(region.top), region.right, region.bottom),
            CliHitTargets.Box(region.left, region.top, obstacle.left.coerceAtMost(region.right), region.bottom),
            CliHitTargets.Box(obstacle.right.coerceAtLeast(region.left), region.top, region.right, region.bottom),
        )
        var best: CliHitTargets.Box? = null
        for (piece in pieces) {
            val found = largestClear(piece, rest)
            if (found != null && (best == null || found.area() > best.area())) best = found
        }
        return best
    }

    private fun overlapArea(region: CliHitTargets.Box, obstacle: CliHitTargets.Box): Float {
        val width = (minOf(region.right, obstacle.right) - maxOf(region.left, obstacle.left)).coerceAtLeast(0f)
        val height = (minOf(region.bottom, obstacle.bottom) - maxOf(region.top, obstacle.top)).coerceAtLeast(0f)
        return width * height
    }

    /**
     * 底部上滑回桌面的起始距离。点进这一条会被系统手势吃掉。
     * ColorOS 横屏不把它写进 WindowInsets（底部 inset 全是 0），只有框架 dimen 里有，没有公开 API。
     */
    @MainThread
    @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource")
    fun systemGestureStartThresholdPx(view: View): Int {
        val fromView = androidDimenPx(view.resources)
        if (fromView > 0) return fromView
        return androidDimenPx(android.content.res.Resources.getSystem())
    }

    @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun androidDimenPx(resources: android.content.res.Resources): Int {
        val id = resources.getIdentifier("system_gestures_start_threshold", "dimen", "android")
        if (id == 0) return 0
        return runCatching { resources.getDimensionPixelSize(id) }.getOrDefault(0)
    }

    fun intersectWindow(box: CliHitTargets.Box, frame: CliWindowFrame?): CliHitTargets.Box? {
        if (!box.isValid()) return null
        if (frame == null) return box
        val top = maxOf(box.top, frame.top.toFloat())
        val bottom = minOf(box.bottom, frame.top + frame.height.toFloat())
        val left = maxOf(box.left, frame.left.toFloat())
        val right = minOf(box.right, frame.left + frame.width.toFloat())
        if (bottom - top < 1f || right - left < 1f) return null
        return CliHitTargets.Box(left, top, right, bottom)
    }

    fun windowPointInView(
        windowX: Float,
        windowY: Float,
        viewLocX: Int,
        viewLocY: Int,
        viewW: Int,
        viewH: Int,
    ): Boolean {
        if (viewW <= 0 || viewH <= 0) return false
        val x = windowX - viewLocX
        val y = windowY - viewLocY
        return x in 0f..viewW.toFloat() && y in 0f..viewH.toFloat()
    }
}
