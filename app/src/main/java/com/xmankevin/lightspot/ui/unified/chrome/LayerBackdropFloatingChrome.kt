package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsideTopBarBackdropSource
/**
 * 把带 [unifiedInteractiveChromeOuterTransform] 的浮动 chrome（回顶等）画在
 * **最近一层** Kyant [layerBackdrop] **外**（与底栏同级），避免与页内 HDR SurfaceView
 * 同树重录导致「容器不动、图在里面跟手形变」。
 *
 * 绑定在 [AdaptiveScaffold] / [PortraitForegroundPageCaptureHost] 各自一份 coordinator，
 * **禁止**挂到 MainActivity 全局一层（多 TAB 抢栈、切 TAB 回顶消失）。
 *
 * Host **禁止**对全屏根节点挂 [graphicsLayer]：全屏 RenderNode 盖在 SurfaceView 上会
 * 破坏挖洞/HDR 合成（采样回归），并在子级 OuterTransform 时让实况看起来跟手形变。
 *
 * 横屏定位：**禁止**按 TAB/页面枚举左/右栏。Portal 在调用处用 0×0 探针读取
 * **直接父布局** root bounds，与 Host root bounds 求相对矩形后约束 chrome——
 * 任意新父级/子级页面只要回顶挂在栏内 overlay 上即自动正确。
 *
 * 登记须 [LocalLayerBackdropFloatingChromeActive]=true（仅前台 TAB / 未盖住页）。
 */
@Stable
class LayerBackdropFloatingChromeCoordinator {
    /**
     * 禁止改成 data class。
     * [androidx.compose.runtime.mutableStateListOf] 的 set 在新旧值 equals 时直接跳过，不通知读取方。
     * 同一 token、同一槽位的重复登记在 data class 下判相等，[set] 的「每次写入」就成了空操作。
     */
    private class StackEntry(
        val token: Any,
        val content: @Composable BoxScope.() -> Unit,
    )

    private val stacks = mutableStateMapOf<String, SnapshotStateList<StackEntry>>()

    /** Host 根在 window root 中的 bounds；与 Portal 父布局 bounds 求差得 Host 内锚点。 */
    var hostBoundsInRoot by mutableStateOf<Rect?>(null)

    fun set(overlayKey: String, token: Any, content: @Composable BoxScope.() -> Unit) {
        val stack = stacks.getOrPut(overlayKey) { mutableStateListOf() }
        val idx = stack.indexOfFirst { it.token === token }
        val entry = StackEntry(token, content)
        // 每次写入新条目，Host 随登记重组；显隐等会变的值仍须在 content 内读 State（见 Portal KDoc），不能只靠这里。
        if (idx >= 0) {
            stack[idx] = entry
        } else {
            stack.add(entry)
        }
    }

    fun remove(overlayKey: String, token: Any) {
        val stack = stacks[overlayKey] ?: return
        val idx = stack.indexOfFirst { it.token === token }
        if (idx < 0) return
        stack.removeAt(idx)
        if (stack.isEmpty()) stacks.remove(overlayKey)
    }

    /**
     * 同 key 可多实例并存（横屏左列表 + 右文章各一颗回顶）；
     * 未选中 TAB 靠 [LocalLayerBackdropFloatingChromeActive]=false 从栈移除。
     *
     * [LayerBackdropFloatingChromeKeyTopBar] 仅渲染栈顶一项（避免双层 TopBar portal）。
     */
    @Composable
    fun BoxScope.Render() {
        stacks.forEach { (id, stack) ->
            val entries = if (id == LayerBackdropFloatingChromeKeyTopBar) {
                stack.lastOrNull()?.let { listOf(it) } ?: emptyList()
            } else {
                stack
            }
            entries.forEach { entry ->
                key(id, entry.token) {
                    val body = entry.content
                    body()
                }
            }
        }
    }
}

val LocalLayerBackdropFloatingChromeCoordinator =
    staticCompositionLocalOf<LayerBackdropFloatingChromeCoordinator?> { null }

/**
 * 本层是否允许登记浮动 chrome。未选中 TAB / 被上层盖住须 false，否则抢栈。
 * 横屏错位靠 Portal 布局锚定，**禁止**靠关掉父级 active 躲定位。
 */
val LocalLayerBackdropFloatingChromeActive = compositionLocalOf { true }

/**
 * 上层 detail/子栈盖住本页时为 true：本页 [UnifiedBackToTop] 禁止绘制（L2→L3、列表→竖屏详情等）。
 */
val LocalBackToTopSuppressed = compositionLocalOf { false }

/**
 * 回顶是否登记 [LayerBackdropFloatingChromeHost]。默认 false（页内 overlay，随 Nav slide 进退）；
 * 仅资讯 Feed（HDR 实况）在 [ProvideLayerBackdropFloatingChrome] 内设 true。
 */
val LocalFloatingChromePortalEnabled = compositionLocalOf { false }

/**
 * 浮动 chrome 登记门控（仅 active）。定位由 [LayerBackdropFloatingChromePortal] 布局锚定，
 * **禁止**再按页面枚举左/右栏。
 */
@Composable
fun ProvideLayerBackdropFloatingChrome(
    active: Boolean,
    /** 资讯 Feed 等须 true；设置 L2/L3 等保持默认 false。 */
    portalEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalLayerBackdropFloatingChromeActive provides active,
        LocalFloatingChromePortalEnabled provides portalEnabled,
        content = content,
    )
}

const val LayerBackdropFloatingChromeKeyBackToTop = "unified_back_to_top"

/** 历史 key：顶栏已改页内 inline；保留常量以防遗留登记。 */
const val LayerBackdropFloatingChromeKeyTopBar = "unified_top_bar"

/**
 * 调用处父布局 → Host 内锚框。0×0 探针不抢 hit-test。
 */
internal fun floatingChromeAnchorInHost(
    parentBoundsInRoot: Rect?,
    hostBoundsInRoot: Rect?,
): Rect? {
    if (parentBoundsInRoot == null || hostBoundsInRoot == null) return null
    if (parentBoundsInRoot.width < 1f || parentBoundsInRoot.height < 1f) return null
    return Rect(
        left = parentBoundsInRoot.left - hostBoundsInRoot.left,
        top = parentBoundsInRoot.top - hostBoundsInRoot.top,
        right = parentBoundsInRoot.right - hostBoundsInRoot.left,
        bottom = parentBoundsInRoot.bottom - hostBoundsInRoot.top,
    )
}

/**
 * [content] 在 Host 里组合：会变的值（显隐、回调）须在调用处 rememberUpdatedState、在 content 内读 `.value`，
 * Host 才会订阅到；只靠闭包捕获的值不保证传到 Host。
 */
@Composable
fun LayerBackdropFloatingChromePortal(
    overlayKey: String,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!LocalFloatingChromePortalEnabled.current) return
    val coordinator = LocalLayerBackdropFloatingChromeCoordinator.current
    if (coordinator == null) {
        // 无 Host：就地画；禁止全屏 graphicsLayer，以免盖住 HDR SurfaceView
        Box(Modifier.fillMaxSize(), content = content)
        return
    }
    val token = remember { Any() }
    val active = LocalLayerBackdropFloatingChromeActive.current
    val latest = rememberUpdatedState(content)
    var parentBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier = Modifier.onGloballyPositioned { probe ->
            val parent = probe.parentLayoutCoordinates ?: return@onGloballyPositioned
            if (!parent.isAttached) return@onGloballyPositioned
            val next = parent.boundsInRoot()
            if (parentBoundsInRoot != next) {
                parentBoundsInRoot = next
            }
        },
    )
    val hostBoundsInRoot = coordinator.hostBoundsInRoot
    val anchorInHost = floatingChromeAnchorInHost(parentBoundsInRoot, hostBoundsInRoot)
    // anchor 用 State 在 layout 内读取，勿作为 remember/DisposableEffect key——
    // 否则 TAB 切换时 bounds 抖动会 remount 槽位，重播 AnimatedVisibility 进场（回顶闪移/闪现）。
    val anchorState = rememberUpdatedState(anchorInHost)
    val anchorReady = anchorInHost != null
    val anchoredSlot: @Composable BoxScope.() -> Unit = remember(token) {
        {
            val anchor = anchorState.value
            if (anchor != null) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(anchor.left.roundToInt(), anchor.top.roundToInt())
                        }
                        .layout { measurable, _ ->
                            val w = anchor.width.roundToInt().coerceAtLeast(0)
                            val h = anchor.height.roundToInt().coerceAtLeast(0)
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(w, h) { placeable.place(0, 0) }
                        },
                ) {
                    latest.value.invoke(this)
                }
            }
            // anchor 未就绪时不入栈绘制，避免全屏 fallback 闪一帧后再跳到 BottomEnd。
        }
    }
    LaunchedEffect(active, anchorReady, token) {
        if (active && anchorReady) {
            coordinator.set(overlayKey, token, anchoredSlot)
        } else if (!active) {
            coordinator.remove(overlayKey, token)
        }
    }
    SideEffect {
        if (active && anchorInHost != null) {
            coordinator.set(overlayKey, token, anchoredSlot)
        } else if (!active) {
            coordinator.remove(overlayKey, token)
        }
    }
    DisposableEffect(coordinator, overlayKey, active, token) {
        if (active && anchorState.value != null) {
            coordinator.set(overlayKey, token, anchoredSlot)
        } else if (!active) {
            coordinator.remove(overlayKey, token)
        }
        onDispose { coordinator.remove(overlayKey, token) }
    }
}

/**
 * 画在 layerBackdrop **外**。调用方须已提供可采的 [LocalPageContentBackdrop] /
 * [LocalTopBarBackdrop]，并清掉 InsidePage 源内标记（与底栏采样一致）。
 *
 * 全屏容器**不得** [graphicsLayer]：空区域也不得造 RenderNode 盖住页内 SurfaceView。
 */
@Composable
internal fun LayerBackdropFloatingChromeHost(
    coordinator: LayerBackdropFloatingChromeCoordinator,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(
        LocalInsidePageBackdropSource provides false,
        LocalInsidePageHazeSource provides false,
        LocalInsideTopBarBackdropSource provides false,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .zIndex(LayerBackdropFloatingChromeHostZIndex)
                .onGloballyPositioned { coords ->
                    val next = coords.boundsInRoot()
                    if (coordinator.hostBoundsInRoot != next) {
                        coordinator.hostBoundsInRoot = next
                    }
                },
        ) {
            with(coordinator) { Render() }
        }
        DisposableEffect(coordinator) {
            onDispose { coordinator.hostBoundsInRoot = null }
        }
    }
}

/** 低于 Dialog(96)，高于页内容；在 Scaffold 内与 TAB 同级即可。 */
internal const val LayerBackdropFloatingChromeHostZIndex = 15f
