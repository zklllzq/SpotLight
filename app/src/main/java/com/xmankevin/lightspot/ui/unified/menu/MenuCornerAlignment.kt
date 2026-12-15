package com.xmankevin.lightspot.ui.unified.menu

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 菜单与触发控件**共享的那个角**，同时也是菜单的生长原点。
 *
 * 命名以**菜单自身**的角为准：
 * - [TopStart]：菜单顶起始角贴锚点底起始角 → 向下、向结束方向生长
 * - [TopEnd]：菜单顶结束角贴锚点底结束角 → 向下、向起始方向生长
 * - [BottomStart] / [BottomEnd]：同上，改为向上生长
 *
 * 该角即 `TransformOrigin`（见 [menuTransformOriginFor]），§7 融球桥直接复用同一值，不另算。
 */
enum class MenuCorner {
    TopStart,
    TopEnd,
    BottomStart,
    BottomEnd,
}

/** 菜单四周不可侵占的窗口边距（px）：屏幕边缘留白 + 系统 insets 取并后的结果。 */
@Immutable
data class MenuWindowMargins(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/**
 * 全站**唯一**的菜单对齐决策（design D7 · spec `unified-menu-metaball-transition`）。
 *
 * 判据只有几何：锚点中心落在窗口的哪个象限，就取该象限对应的共享角。函数签名里没有 Screen / 页面 /
 * 调用点身份，因此结构上不可能按 Screen 分叉（mem-049 由此收紧而非放宽）。
 *
 * **「象限」与「空间更大的一侧」是同一判据**（对称边距下可证）：
 * ```
 * roomDown > roomUp
 *   ⟺ windowH − margin − anchor.bottom − gap > anchor.top − gap − margin
 *   ⟺ anchor.top + anchor.bottom < windowH
 *   ⟺ 锚点中心 < windowH / 2
 * ```
 * 水平同理。故**不存在**「象限首选放不下、需翻到另一侧」的情形——首选侧本就是余量最大的一侧。这条性质
 * 让 [menuTransformOriginFor] 的结果稳定可预测，是 §7 融球桥能直接复用 origin 的前提。菜单仍可能比两侧
 * 空间都大（超长菜单），此时由位置提供者按边距 clamp，共享角不变。
 *
 * 边界（锚点正中）取向下 + 起始边，保证测量抖动时结果不抽搐。
 *
 * @param anchorRect 触发控件在窗口坐标系的矩形
 * @param menuSize 菜单**已测量**的尺寸；首帧未测量时不应调用本函数
 * @param gapPx 菜单与锚点之间的间距（统一 4dp，见 `unified-components` 铁律）
 */
fun resolveMenuCornerAlignment(
    anchorRect: IntRect,
    menuSize: IntSize,
    windowSize: IntSize,
    margins: MenuWindowMargins,
    gapPx: Int,
    layoutDirection: LayoutDirection,
): MenuCorner {
    val roomBelow = windowSize.height - margins.bottom - anchorRect.bottom - gapPx
    val roomAbove = anchorRect.top - gapPx - margins.top
    val growsDown = roomBelow >= roomAbove
    // 「左边缘对齐」= 菜单左边与锚点左边齐、向右生长
    val roomRightward = windowSize.width - margins.right - anchorRect.left
    val roomLeftward = anchorRect.right - margins.left
    val leftEdgeAligned = roomRightward >= roomLeftward
    val startAligned = when (layoutDirection) {
        LayoutDirection.Ltr -> leftEdgeAligned
        LayoutDirection.Rtl -> !leftEdgeAligned
    }
    return when {
        growsDown && startAligned -> MenuCorner.TopStart
        growsDown -> MenuCorner.TopEnd
        startAligned -> MenuCorner.BottomStart
        else -> MenuCorner.BottomEnd
    }
}

/**
 * 共享角那一侧留给菜单的高度（px）：与 [resolveMenuCornerAlignment] 同一组余量，取较大的一侧即生长侧。
 * 菜单面板按它限高、内部滚动；不限高时超长菜单会被位置提供者往回推，盖住锚点、丢掉统一间距。
 */
fun menuRoomInGrowDirection(
    anchorRect: IntRect,
    windowSize: IntSize,
    margins: MenuWindowMargins,
    gapPx: Int,
): Int {
    val roomBelow = windowSize.height - margins.bottom - anchorRect.bottom - gapPx
    val roomAbove = anchorRect.top - gapPx - margins.top
    return maxOf(roomBelow, roomAbove).coerceAtLeast(0)
}

/**
 * 展开/收起时 alpha < 1 会把菜单画进离屏缓冲，缓冲只有布局框那么大，拖出的形变和阴影会被裁掉。
 * 缓冲四周留出这段空位；视觉位置和点击坐标仍落在原来的菜单框上。
 */
internal val MenuMotionRoomDp = 96.dp

/** 把菜单角的缩放原点，换算到「四周多了 [roomPx] 缓冲」的图层上。 */
internal fun menuMotionLayerOrigin(
    origin: TransformOrigin,
    layerWidth: Float,
    layerHeight: Float,
    roomPx: Float,
): TransformOrigin {
    val width = layerWidth.coerceAtLeast(1f)
    val height = layerHeight.coerceAtLeast(1f)
    val innerW = (width - 2f * roomPx).coerceAtLeast(1f)
    val innerH = (height - 2f * roomPx).coerceAtLeast(1f)
    return TransformOrigin(
        (roomPx + origin.pivotFractionX * innerW) / width,
        (roomPx + origin.pivotFractionY * innerH) / height,
    )
}

internal fun Modifier.menuEnterExitLayer(
    origin: TransformOrigin,
    roomPx: Float,
    block: GraphicsLayerScope.() -> Unit,
): Modifier = offset { IntOffset(-roomPx.roundToInt(), -roomPx.roundToInt()) }
    .graphicsLayer {
        transformOrigin = menuMotionLayerOrigin(origin, size.width, size.height, roomPx)
        block()
    }
    .padding(MenuMotionRoomDp)

/** 共享角 → 缩放/融球桥的 [TransformOrigin]（菜单自身坐标系，故 RTL 下起始边是右边）。 */
fun menuTransformOriginFor(
    corner: MenuCorner,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): TransformOrigin {
    val startFraction = if (layoutDirection == LayoutDirection.Rtl) 1f else 0f
    val x = when (corner) {
        MenuCorner.TopStart, MenuCorner.BottomStart -> startFraction
        MenuCorner.TopEnd, MenuCorner.BottomEnd -> 1f - startFraction
    }
    val y = when (corner) {
        MenuCorner.TopStart, MenuCorner.TopEnd -> 0f
        MenuCorner.BottomStart, MenuCorner.BottomEnd -> 1f
    }
    return TransformOrigin(x, y)
}

/**
 * 共享角 → 面板在 `widthIn` 约束内的横向贴边方向。
 *
 * 菜单宽度受 `widthIn(min, max)` 约束，实际内容常窄于 max；不贴边会让面板与锚点的共享角错开。
 */
fun menuHorizontalWrapAlignment(corner: MenuCorner): Alignment.Horizontal =
    when (corner) {
        MenuCorner.TopStart, MenuCorner.BottomStart -> Alignment.Start
        MenuCorner.TopEnd, MenuCorner.BottomEnd -> Alignment.End
    }

/** 共享角是否向下生长（菜单在锚点下方）。 */
fun MenuCorner.growsDown(): Boolean =
    this == MenuCorner.TopStart || this == MenuCorner.TopEnd

/**
 * 共享角 → 菜单左上角在窗口坐标系的落点（**未** clamp 边距，clamp 由位置提供者负责）。
 *
 * 纵向恒为「锚点边 ± gap」：这保证无论落在哪个象限，菜单与触发控件的可见间距都恰好是同一个 gap
 * （统一 4dp）。原先由各 call site 传 `popupOffset.y = 按钮高度 + 4dp` 来达到同样效果，那种写法把间距
 * 语义散落在 27 处、且与自动象限互相打架，已由本函数收口。
 */
fun menuTopLeftFor(
    corner: MenuCorner,
    anchorRect: IntRect,
    menuSize: IntSize,
    gapPx: Int,
    layoutDirection: LayoutDirection,
): IntOffset {
    val startAligned = corner == MenuCorner.TopStart || corner == MenuCorner.BottomStart
    val leftEdgeAligned = when (layoutDirection) {
        LayoutDirection.Ltr -> startAligned
        LayoutDirection.Rtl -> !startAligned
    }
    val x = if (leftEdgeAligned) anchorRect.left else anchorRect.right - menuSize.width
    val y = if (corner.growsDown()) {
        anchorRect.bottom + gapPx
    } else {
        anchorRect.top - gapPx - menuSize.height
    }
    return IntOffset(x, y)
}

/**
 * 一级菜单绕共享角缩到 [scale] 时，锚点应跟着挪的位移。
 * 只有一级也在收起（[enabled]）时才跟；单独收二级时位移为 0。
 */
fun menuJointCollapseTranslation(
    anchor: Float,
    pivot: Float,
    scale: Float,
    enabled: Boolean,
): Float = if (!enabled) 0f else (anchor - pivot) * (scale - 1f)

/** 一级收起弹簧的当前缩放，供二级锚点在绘制阶段跟着走，不逐帧重组。 */
internal class MenuJointCollapseFollowStore {
    var pivotX = 0f
    var pivotY = 0f
    var anchorX = 0f
    var anchorY = 0f
    var enabled = false
    var scale: () -> Float = { 1f }

    fun place(
        menuX: Int,
        menuY: Int,
        menuW: Int,
        menuH: Int,
        origin: TransformOrigin,
        primaryClosing: Boolean,
    ) {
        pivotX = menuX + origin.pivotFractionX * menuW
        pivotY = menuY + origin.pivotFractionY * menuH
        enabled = primaryClosing
    }

    /** 贴住一级菜单的是二级菜单靠过去的那条边，不是菜单项中心。 */
    fun trackContact(x: Float, y: Float) {
        anchorX = x
        anchorY = y
    }

    fun translationX(): Float = menuJointCollapseTranslation(anchorX, pivotX, scale(), enabled)
    fun translationY(): Float = menuJointCollapseTranslation(anchorY, pivotY, scale(), enabled)
}

internal fun Modifier.jointCollapseTranslation(follow: MenuJointCollapseFollowStore): Modifier = graphicsLayer {
    translationX = follow.translationX()
    translationY = follow.translationY()
}
