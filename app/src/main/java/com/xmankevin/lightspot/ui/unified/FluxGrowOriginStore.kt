package com.xmankevin.lightspot.ui.unified

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCapsuleButtonShadowElevation

/**
 * 长出 / 收回的源：窗口里的那一块（静止位置）和它四角的圆角（px）。
 * [anchor] 是那一块自己的布局节点：还挂着时按它此刻在窗口里的位置走（点下时祖先还在切栏 / 退回缩放，
 * 记下的位置会偏），卸掉了才用点下时记的 [rect]。
 */
data class FluxGrowSource(
    val rect: Rect,
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
    /** 入口卡片看出来的底色。没记到时为 [Color.Unspecified]，页面用统一卡片底色。 */
    val fill: Color = Color.Unspecified,
    /** 入口自己的静止投影。贴回去时长出层用这一套，卸掉才不会跳。 */
    val shadowElevation: androidx.compose.ui.unit.Dp = CardRestingShadowElevation,
    val shadowAmbient: Color = CardShadowAmbientColor,
    val shadowSpot: Color = CardShadowSpotColor,
    private val anchor: java.lang.ref.WeakReference<LayoutCoordinates>? = null,
    /** 控件记源量的是可见中心（节点在按压缩放里面），按中心换算左上角。 */
    private val anchorCentered: Boolean = false,
) {
    internal val followsLiveAnchor: Boolean get() = anchor?.get()?.isAttached == true

    /**
     * 这一块在 [host] 里的位置。收回的位移直接用这个数：锚点还挂着就用它此刻的位置，
     * 卸了才用点下时记的窗口位置换算。用本层坐标，不拿窗口坐标相减（祖先有缩放时会缩不回卡片）。
     */
    fun rectInHost(host: LayoutCoordinates?, followLive: Boolean = true): Rect {
        val placed = host?.takeIf { it.isAttached }
        val c = if (followLive) anchor?.get()?.takeIf { it.isAttached } else null
        if (c != null && placed != null) {
            if (!anchorCentered) {
                // 和记录入口同一个口径：被裁的那一轴跟整张卡，没被裁的轴跟画出来的位置。
                val visual = EntryAnchorStore.windowRectForAnchor(c)
                if (visual != null && visual.width > 1f && visual.height > 1f) {
                    val tl = runCatching {
                        placed.windowToLocal(androidx.compose.ui.geometry.Offset(visual.left, visual.top))
                    }.getOrNull()
                    val br = runCatching {
                        placed.windowToLocal(androidx.compose.ui.geometry.Offset(visual.right, visual.bottom))
                    }.getOrNull()
                    if (tl != null && br != null) {
                        return Rect(
                            minOf(tl.x, br.x),
                            minOf(tl.y, br.y),
                            maxOf(tl.x, br.x),
                            maxOf(tl.y, br.y),
                        )
                    }
                }
            }
            val local = runCatching {
                if (anchorCentered) {
                    val center = placed.localPositionOf(
                        c,
                        androidx.compose.ui.geometry.Offset(c.size.width / 2f, c.size.height / 2f),
                    )
                    androidx.compose.ui.geometry.Offset(center.x - rect.width / 2f, center.y - rect.height / 2f)
                } else {
                    placed.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero)
                }
            }.getOrNull()
            if (local != null) {
                return Rect(local, rect.size)
            }
        }
        val origin = placed?.positionInWindowByCoordinateChain() ?: return rect
        return Rect(
            rect.left - origin.x,
            rect.top - origin.y,
            rect.right - origin.x,
            rect.bottom - origin.y,
        )
    }

    /** 换成新的窗口矩形，丢掉已经卸掉的锚点，圆角和投影沿用这一次打开时记下的。 */
    fun movedTo(rect: Rect): FluxGrowSource = copy(rect = rect, anchor = null)

    fun anchorIsAttached(): Boolean = anchor?.get()?.isAttached == true

    internal fun attachedAnchor(): LayoutCoordinates? = anchor?.get()?.takeIf { it.isAttached }

    /** 还是打开时那一个布局节点，不是列表后来复用到别的卡片上的节点。 */
    fun holds(node: LayoutCoordinates): Boolean = anchor?.get() === node
}

/**
 * 点卡片 / 行时记下窗口里的那一块，正文和子页从这块长出去。
 * [left]/[top]/[width]/[height] 是这一块静止时的位置（不含它自己的按压缩放）。
 */
internal const val PODCAST_MINI_ANCHOR_KEY = "podcast.mini"

object FluxGrowOriginStore {
    @Volatile var x: Float = 0.5f
    @Volatile var y: Float = 0.42f
    @Volatile var left: Float = 0f
    @Volatile var top: Float = 0f
    @Volatile var width: Float = 0f
    @Volatile var height: Float = 0f
    @Volatile private var radii: FloatArray? = null
    @Volatile private var capturedAt: Long = 0L
    @Volatile private var anchor: java.lang.ref.WeakReference<LayoutCoordinates>? = null
    @Volatile private var anchorCentered: Boolean = false
    @Volatile private var fillPacked: Long = Color.Unspecified.value.toLong()
    @Volatile private var fillOverridden: Boolean = false
    @Volatile private var shadowElevationDp: Float = CardRestingShadowElevation.value
    @Volatile private var shadowAmbientPacked: Long = CardShadowAmbientColor.value.toLong()
    @Volatile private var shadowSpotPacked: Long = CardShadowSpotColor.value.toLong()
    @Volatile var openedAnchorKey: String? = null

    /** 这次打开的资讯链接。入口键不是链接本身时，子栏换页按这个入口的位置决定方向。 */
    @Volatile var openedArticleLink: String? = null

    /** 这一次播客全页是从迷你播放器那一颗长出来的；收起播完或别的路径关掉全页时清掉。 */
    var podcastMiniArmed by mutableStateOf(false)
    @Volatile private var suspendedContentAnchor: String? = null
    @Volatile private var orientationStamp: Int = -1

    fun noteOpenedAnchor(key: String?) {
        if (key == null) return
        if (key == PODCAST_MINI_ANCHOR_KEY) {
            if (openedAnchorKey != PODCAST_MINI_ANCHOR_KEY) suspendedContentAnchor = openedAnchorKey
            openedAnchorKey = key
        } else {
            openedAnchorKey = key
            suspendedContentAnchor = null
            if (openedArticleLink != null && !articlePaneMotionKeyMatches(key, openedArticleLink)) {
                openedArticleLink = null
            }
        }
    }

    /** 子栏换篇时用的入口键：从证据卡打开就用证据卡，从资讯卡打开就用资讯卡。 */
    fun articlePaneMotionKey(link: String): String {
        val opened = openedAnchorKey
        val openedLink = openedArticleLink
        if (!opened.isNullOrEmpty() && openedLink == link && opened != link) return opened
        return link
    }

    private fun articlePaneMotionKeyMatches(key: String, link: String?): Boolean {
        if (link.isNullOrEmpty()) return false
        return key == link || key.endsWith("|$link")
    }

    /**
     * 每一层自己的入口：打开时登记，转屏重挂按层身份取回；不读全局最近入口（那是最后打开的那张卡）。
     * 层真正收回后删掉，同一层下次从别的卡打开时重新登记。
     */
    private val layerAnchors = java.util.concurrent.ConcurrentHashMap<Any, String>()

    fun bindLayerAnchor(identity: Any?, key: String?) {
        if (identity != null && key != null) layerAnchors[identity] = key
    }

    fun layerAnchor(identity: Any?): String? = identity?.let { layerAnchors[it] }

    fun releaseLayerAnchor(identity: Any?) {
        if (identity != null) layerAnchors.remove(identity)
    }

    /** 播客全页收起后，文章/子页收回仍回到原来的卡片，不跟迷你播放器走。 */
    fun restoreContentAnchor() {
        val back = suspendedContentAnchor ?: return
        if (openedAnchorKey == PODCAST_MINI_ANCHOR_KEY) openedAnchorKey = back
        suspendedContentAnchor = null
    }

    /**
     * [coordinates] 须量在这一块自己的按压缩放 / 抬起之前；[shape] 为它的外形，用来取四角圆角，
     * 不传时按方案稿 20dp。
     */
    fun capture(
        coordinates: LayoutCoordinates?,
        windowWidth: Float,
        windowHeight: Float,
        shape: Shape? = null,
        density: Density? = null,
        fill: Color = Color.Unspecified,
        shadowElevation: androidx.compose.ui.unit.Dp = CardRestingShadowElevation,
        shadowAmbient: Color = CardShadowAmbientColor,
        shadowSpot: Color = CardShadowSpotColor,
    ) {
        if (coordinates == null || !coordinates.isAttached) return
        if (windowWidth <= 1f || windowHeight <= 1f) return
        val visual = EntryAnchorStore.windowRectForAnchor(coordinates) ?: return
        left = visual.left
        top = visual.top
        width = visual.width
        height = visual.height
        radii = if (shape != null && density != null) cornerRadii(shape, Size(width, height), density) else null
        x = (visual.center.x / windowWidth).coerceIn(0.08f, 0.92f)
        y = (visual.center.y / windowHeight).coerceIn(0.08f, 0.92f)
        anchor = java.lang.ref.WeakReference(coordinates)
        anchorCentered = false
        fillPacked = fill.value.toLong()
        fillOverridden = false
        shadowElevationDp = shadowElevation.value
        shadowAmbientPacked = shadowAmbient.value.toLong()
        shadowSpotPacked = shadowSpot.value.toLong()
        capturedAt = SystemClock.uptimeMillis()
    }

    /**
     * 按钮等控件：按它静止时的范围（可见中心 + 未缩放尺寸）记源，圆角取短边一半（胶囊 / 圆钮）。
     * 同一次点击里外层卡片已经记过（[CONTROL_DEFER_MS] 内）时不覆盖，卡内按钮打开的页仍从整张卡长出。
     */
    fun captureControl(coordinates: LayoutCoordinates?) {
        if (coordinates == null || !coordinates.isAttached) return
        if (hasRect() && SystemClock.uptimeMillis() - capturedAt <= CONTROL_DEFER_MS) return
        val root = coordinates.findRootCoordinates().size
        if (root.width <= 1 || root.height <= 1) return
        val c = coordinates.boundsInWindow().center
        val w = coordinates.size.width.toFloat()
        val h = coordinates.size.height.toFloat()
        if (w <= 1f || h <= 1f) return
        left = c.x - w / 2f
        top = c.y - h / 2f
        width = w
        height = h
        val r = minOf(w, h) / 2f
        radii = floatArrayOf(r, r, r, r)
        x = (c.x / root.width).coerceIn(0.08f, 0.92f)
        y = (c.y / root.height).coerceIn(0.08f, 0.92f)
        anchor = java.lang.ref.WeakReference(coordinates)
        anchorCentered = true
        fillPacked = Color.Unspecified.value.toLong()
        shadowElevationDp = UnifiedCapsuleButtonShadowElevation.value
        shadowAmbientPacked = Color.Black.value.toLong()
        shadowSpotPacked = Color.Black.value.toLong()
        capturedAt = SystemClock.uptimeMillis()
    }

    private const val CONTROL_DEFER_MS = 400L

    fun origin(): TransformOrigin = TransformOrigin(x, y)

    /** 只改这一条收回的填充色，不改落点。 */
    fun replaceFillOnly(fill: Color) {
        if (fill == Color.Unspecified) return
        fillPacked = fill.value.toLong()
        fillOverridden = true
    }

    fun currentFillOrNull(): Color? =
        if (fillOverridden) Color(fillPacked.toULong()) else null

    fun hasRect(): Boolean = width > 1f && height > 1f

    fun isFresh(): Boolean =
        hasRect() && SystemClock.uptimeMillis() - capturedAt <= FluxFrameMotionPolicy.GROW_ORIGIN_FRESH_MS

    /** 转屏后点下前的窗口坐标作废，避免第一次打开从旧位置长出。 */
    fun onOrientation(orientation: Int) {
        if (orientationStamp == orientation) return
        orientationStamp = orientation
        capturedAt = 0L
    }

    /** 源这一块左上角圆角（px）；没记外形时为 null。 */
    fun topLeftRadius(): Float? = radii?.get(0)

    /** 这一次打开用的源（窗口坐标）。没有新鲜记录时返回 null，由层按方案稿取栏中 120×56。 */
    fun take(): FluxGrowSource? {
        if (!isFresh()) return null
        capturedAt = 0L
        val r = radii
        return FluxGrowSource(
            rect = Rect(left, top, left + width, top + height),
            topLeft = r?.get(0) ?: -1f,
            topRight = r?.get(1) ?: -1f,
            bottomRight = r?.get(2) ?: -1f,
            bottomLeft = r?.get(3) ?: -1f,
            fill = Color(fillPacked.toULong()),
            shadowElevation = shadowElevationDp.dp,
            shadowAmbient = Color(shadowAmbientPacked.toULong()),
            shadowSpot = Color(shadowSpotPacked.toULong()),
            anchor = anchor,
            anchorCentered = anchorCentered,
        )
    }

    internal fun cornerRadii(shape: Shape, size: Size, density: Density): FloatArray? {
        if (size.width <= 1f || size.height <= 1f) return null
        return when (val o = shape.createOutline(size, LayoutDirection.Ltr, density)) {
            is Outline.Rounded -> floatArrayOf(
                o.roundRect.topLeftCornerRadius.x,
                o.roundRect.topRightCornerRadius.x,
                o.roundRect.bottomRightCornerRadius.x,
                o.roundRect.bottomLeftCornerRadius.x,
            )
            is Outline.Rectangle -> floatArrayOf(0f, 0f, 0f, 0f)
            else -> null
        }
    }
}
