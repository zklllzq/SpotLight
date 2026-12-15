package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * 正文列表采样层里的圆钮，登记到顶栏那一层（采样层外）再画，复用列表已有的 Backdrop。
 * 每一颗封面各记各的位置和尺寸。滑动时只作废这一颗的绘制，补上它已经走过的距离。
 * 禁止在摆放回调里再 measure 整棵列表，否则圆钮和封面互相抢位置。
 */
internal class ArticleListChromeStore {
    private val content = HashMap<Any, @Composable () -> Unit>()
    private val anchors = HashMap<Any, LayoutCoordinates>()
    private val anchorBounds = HashMap<Any, Rect>()
    private val liveInHost = HashMap<Any, IntOffset>()
    private val appliedInHost = HashMap<Any, IntOffset>()
    private val followers = HashMap<Any, DrawModifierNode>()
    private val rects = mutableStateMapOf<Any, Rect>()
    internal val tokens = mutableStateListOf<Any>()
    private var hostCoordinates: LayoutCoordinates? = null
    private var hostBounds: Rect? = null

    fun contentOf(token: Any): (@Composable () -> Unit)? = content[token]

    fun register(token: Any) {
        if (tokens.none { it === token }) tokens.add(token)
    }

    fun set(token: Any, body: @Composable () -> Unit) {
        content[token] = body
        register(token)
    }

    fun remove(token: Any) {
        content.remove(token)
        anchors.remove(token)
        anchorBounds.remove(token)
        liveInHost.remove(token)
        appliedInHost.remove(token)
        followers.remove(token)
        rects.remove(token)
        tokens.removeAll { it === token }
    }

    fun attachFollower(token: Any, node: DrawModifierNode) {
        followers[token] = node
    }

    fun detachFollower(token: Any, node: DrawModifierNode) {
        if (followers[token] === node) followers.remove(token)
    }

    fun noteAnchor(token: Any, coords: LayoutCoordinates): Boolean {
        anchors[token] = coords
        if (!coords.isAttached) return false
        // 同一份 LayoutCoordinates 滑动后已经是新位置，不能再跟自己比，否则圆钮钉死在屏幕上。
        val next = coords.unclippedBoundsInRoot()
        val previous = anchorBounds[token]
        if (previous != null && !chromeBoundsMoved(previous, next)) return false
        anchorBounds[token] = Rect(next.left, next.top, next.right, next.bottom)
        publish(token)
        return true
    }

    fun noteHost(coords: LayoutCoordinates): Boolean {
        hostCoordinates = coords
        if (!coords.isAttached) return false
        val next = coords.unclippedBoundsInRoot()
        val previous = hostBounds
        if (previous != null && !chromeBoundsMoved(previous, next)) return false
        hostBounds = Rect(next.left, next.top, next.right, next.bottom)
        anchors.keys.forEach { publish(it) }
        return true
    }

    fun boundsInHost(token: Any): Rect? {
        val anchor = anchors[token]
        val host = hostCoordinates
        if (anchor == null || host == null || !anchor.isAttached || !host.isAttached) return null
        val rect = host.localBoundingBoxOf(anchor, clipBounds = false)
        if (rect.width < 1f || rect.height < 1f) return null
        return rect
    }

    /** 这一颗圆钮在采样层外的位置。测量和摆放都读它，后登记的封面不会停在 0 尺寸。 */
    fun rectInHost(token: Any): Rect? = rects[token]

    fun markApplied(token: Any, offset: IntOffset) {
        appliedInHost[token] = offset
    }

    /** 摆放还停在上一帧时，绘制要补的距离。摆放追上封面后是 0，不会再推一次。 */
    fun drawDelta(token: Any): IntOffset {
        val live = liveInHost[token] ?: return IntOffset.Zero
        val applied = appliedInHost[token] ?: return IntOffset.Zero
        return chromeDrawDelta(live, applied)
    }

    private fun publish(token: Any) {
        val inHost = boundsInHost(token) ?: return
        val next = Rect(inHost.left, inHost.top, inHost.right, inHost.bottom)
        liveInHost[token] = IntOffset(next.left.roundToInt(), next.top.roundToInt())
        val previous = rects[token]
        if (previous != null && !chromeBoundsMoved(previous, next)) return
        rects[token] = next
        followers[token]?.invalidateDraw()
    }
}

internal val LocalArticleListChromeStore = staticCompositionLocalOf<ArticleListChromeStore?> { null }

@Composable
internal fun ArticleListChromePortal(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val store = LocalArticleListChromeStore.current
    if (store == null) {
        Box(modifier) { content() }
        return
    }
    val token = remember { Any() }
    val latest = rememberUpdatedState(content)
    Box(
        modifier.onGloballyPositioned { coords ->
            store.noteAnchor(token, coords)
        },
    )
    val slot: @Composable () -> Unit = remember(token) {
        { latest.value.invoke() }
    }
    SideEffect { store.set(token, slot) }
    DisposableEffect(store, token) {
        onDispose { store.remove(token) }
    }
}

@Composable
internal fun ArticleListChromeHost() {
    val store = LocalArticleListChromeStore.current ?: return
    val tokens = store.tokens
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                store.noteHost(coords)
            },
    ) {
        tokens.forEach { token ->
            key(token) {
                val body = store.contentOf(token)
                if (body != null) {
                    val follow = remember(token) { articleListChromeFollow(store, token) }
                    Box(
                        Modifier
                            .offset {
                                val rect = store.rectInHost(token)
                                val target = if (rect == null) {
                                    IntOffset.Zero
                                } else {
                                    IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
                                }
                                store.markApplied(token, target)
                                target
                            }
                            .layout { measurable, _ ->
                                val rect = store.rectInHost(token)
                                val w = rect?.width?.roundToInt()?.coerceAtLeast(0) ?: 0
                                val h = rect?.height?.roundToInt()?.coerceAtLeast(0) ?: 0
                                if (w < 1 || h < 1) {
                                    layout(0, 0) {}
                                } else {
                                    val placeable = measurable.measure(Constraints.fixed(w, h))
                                    layout(w, h) { placeable.place(0, 0) }
                                }
                            }
                            .then(follow),
                    ) { body() }
                }
            }
        }
    }
}

/**
 * 父级 graphicsLayer 在子节点只换位置时会平移上一帧的缓存，圆钮就会相对封面抖。
 * 位置一变就作废这一层，绘制时按这颗封面的最新位置重画。
 */
private fun articleListChromeFollow(store: ArticleListChromeStore, token: Any): Modifier =
    object : ModifierNodeElement<Modifier.Node>() {
        override fun create(): Modifier.Node =
            object : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
                override fun onAttach() {
                    store.attachFollower(token, this)
                }

                override fun onDetach() {
                    store.detachFollower(token, this)
                }

                override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
                    invalidateDraw()
                }

                override fun ContentDrawScope.draw() {
                    val delta = store.drawDelta(token)
                    if (delta.x == 0 && delta.y == 0) {
                        drawContent()
                    } else {
                        translate(delta.x.toFloat(), delta.y.toFloat()) {
                            this@draw.drawContent()
                        }
                    }
                }
            }

        override fun update(node: Modifier.Node) = Unit

        override fun equals(other: Any?): Boolean = other === this

        override fun hashCode(): Int = System.identityHashCode(this)

        override fun InspectorInfo.inspectableProperties() {
            name = "articleListChromeFollow"
        }
    }

/**
 * 封面贴着屏幕边或滑出去时，[boundsInRoot] 会把它裁到可见区：位置卡在边上、尺寸被压扁，
 * 圆钮就钉住并变形。圆钮要跟封面整块走，必须用不裁切的外框。
 */
private fun LayoutCoordinates.unclippedBoundsInRoot(): Rect =
    findRootCoordinates().localBoundingBoxOf(this, clipBounds = false)

internal fun chromeDrawDelta(live: IntOffset, applied: IntOffset): IntOffset =
    IntOffset(live.x - applied.x, live.y - applied.y)

internal fun chromeBoundsMoved(previous: Rect, next: Rect): Boolean =
    previous.left.roundToInt() != next.left.roundToInt() ||
        previous.top.roundToInt() != next.top.roundToInt() ||
        previous.width.roundToInt() != next.width.roundToInt() ||
        previous.height.roundToInt() != next.height.roundToInt()
