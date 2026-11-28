package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 大屏父子级左栏宽度 Layout Modifier。
 * 通过在 layout 测量/布局阶段读取 [AdaptivePaneWidthHolder.visualWidthDp]，
 * 避免拖动时触发整个 HomeScreen/PodcastScreen/SettingsScreen 大列表的重新组合（Recomposition），
 * 只触发重测量（Measurement）与重布局（Placement）。
 *
 * 子树必须按 **live 栏宽**测量，禁止冻结测量再 scaleX 冒充跟手。
 *
 * [graphicsLayer] `clip = false`：贴分割线时 blur 核可越栏采样；
 * 禁止再对整栏做水平 frostedDrawExtend（会把实色背板画进邻栏）。
 * 父级不裁水平绘制：资讯/播客左滑、摘要区左右滑要能画出栏宽，与 Main 一致。
 */
fun Modifier.adaptiveListPaneWidth(holder: AdaptivePaneWidthHolder): Modifier =
    this
        .graphicsLayer { clip = false }
        .layout { measurable, constraints ->
            val widthDp = holder.visualWidthDp()
            val widthPx = widthDp.roundToPx()
            val childConstraints = constraints.copy(
                minWidth = widthPx,
                maxWidth = widthPx,
            )
            val placeable = measurable.measure(childConstraints)
            // 报告栏宽；子级采样 bleed 可画出 layout 边界（父级须 clip=false）
            layout(widthPx, placeable.height) {
                placeable.placeRelative(0, 0)
            }
        }

/**
 * 大屏右栏宽度：父宽 − 左栏宽，layout 阶段读取 holder，拖动时仅 remeasure/relayout 不触发重组。
 * 子树必须按 live 右栏宽测量。
 */
fun Modifier.adaptiveRightPaneWidth(
    holder: AdaptivePaneWidthHolder,
    parentMaxWidthPx: Int,
): Modifier =
    this
        .clipHorizontalDrawToLayout()
        .graphicsLayer { clip = false }
        .layout { measurable, constraints ->
            val leftWidthPx = holder.visualWidthDp().roundToPx()
            val rightWidthPx = (parentMaxWidthPx - leftWidthPx).coerceAtLeast(0)
            val childConstraints = constraints.copy(
                minWidth = rightWidthPx,
                maxWidth = rightWidthPx,
            )
            val placeable = measurable.measure(childConstraints)
            layout(rightWidthPx, placeable.height) {
                placeable.placeRelative(0, 0)
            }
        }

/**
 * 转屏后第一帧：配置已换方向，窗口约束还是旧方向（如横屏双栏拿着 1440×3168 来量），
 * 右栏会被量成 0 宽，重列表在 0 宽下白算一遍。宽高比明显与配置方向相反时按转好后的尺寸（宽高对调）量，
 * 下一帧真尺寸到来时约束相同，子树直接复用。近方形屏（折叠屏内屏）不受影响。
 */
internal fun Modifier.measureAtConfiguredOrientation(configuredLandscape: Boolean): Modifier =
    this.layout { measurable, constraints ->
        val stale = constraints.hasBoundedWidth && constraints.hasBoundedHeight &&
            if (configuredLandscape) {
                constraints.maxHeight > constraints.maxWidth * StaleOrientationAspect
            } else {
                constraints.maxWidth > constraints.maxHeight * StaleOrientationAspect
            }
        val measured = if (stale) {
            androidx.compose.ui.unit.Constraints(
                minWidth = constraints.minHeight,
                maxWidth = constraints.maxHeight,
                minHeight = constraints.minWidth,
                maxHeight = constraints.maxWidth,
            )
        } else {
            constraints
        }
        val placeable = measurable.measure(measured)
        layout(
            placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth),
            placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {
            placeable.place(0, 0)
        }
    }

private const val StaleOrientationAspect = 1.3f

/** 右栏内容和进出场都收在本栏宽度内，不盖住父栏。玻璃仍可采样邻栏。 */
internal fun Modifier.clipToPaneHorizontally(): Modifier = clipHorizontalDrawToLayout()

private fun Modifier.clipHorizontalDrawToLayout(): Modifier = drawWithContent {
    // 展开、静止、收回一律收在本栏：子栏动效不盖住父栏。
    // 播客全页对迷你播放器不走这里，否则飞向父栏的前段会被栏边切掉。
    clipRect(
        left = 0f,
        top = -size.height,
        right = size.width,
        bottom = size.height * 2f,
    ) {
        this@drawWithContent.drawContent()
    }
}

/**
 * 分割线触控 overlay 水平位置：在 **placement** 读 [AdaptivePaneWidthHolder.visualWidthDp]
 *（与内容栏同一橡胶宽）。拖动只触发 relayout，不重组
 * [com.xmankevin.lightspot.ui.LightSpotHomeTabPagerLayers]。
 * 禁止未阻尼跟手拉到屏边；禁止改回 composition 期 `offset(x = leftPaneWidth)`。
 */
fun Modifier.adaptivePaneDividerOverlayOffset(
    holder: AdaptivePaneWidthHolder,
    touchWidth: Dp,
): Modifier = offset {
    val visualWidthPx = holder.visualWidthDp().roundToPx()
    IntOffset(x = visualWidthPx - touchWidth.roundToPx() / 2, y = 0)
}

/**
 * 分割线触控区 [LayoutCoordinates] 非 Snapshot 引用。
 * 布局回调只登记字段；手势闭包读取。禁止 `mutableStateOf<LayoutCoordinates>`。
 */
internal class PaneDividerTouchZoneCoordinatesHolder {
    var coordinates: LayoutCoordinates? = null
}

/**
 * 分割线拖动会话（非 Snapshot）。**一份实例**由 Activity 级
 * [com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel.paneDrag] 持有，
 * 经 [LocalAdaptivePaneDrag] 在 `LightSpotShellRoot` 下发；禁止再退回进程级 object。
 *
 * [LocalAdaptivePaneDragging] 目前只包在滑块 overlay 内，正文/HDR SurfaceView 读不到。
 * 图片解码冻结与 HDR [SurfaceHolder.setFixedSize] 门控须读本会话，避免每像素重建 Coil/SC。
 * 非组合期读点（View / object）由调用方传入 `isPaneDragInProgress: () -> Boolean`。
 */
class AdaptivePaneDragSession {
    private val dragging = AtomicBoolean(false)
    private val lastIdleElapsedMs = AtomicLong(0L)

    /**
     * 分割线松手代际：只在拖动结束 bump 一次。
     * 资讯/播客卡订阅本值做宽高 flush，禁止每张卡在 Lazy 进出时登记/注销松手回调
     * （会频繁改 CopyOnWriteArrayList，竖屏资讯列表掉帧）。
     */
    var idleEpoch by mutableIntStateOf(0)
        private set

    fun inProgress(): Boolean = dragging.get()

    fun recentlyIdle(windowMs: Long = 400L): Boolean {
        val last = lastIdleElapsedMs.get()
        if (last <= 0L) return false
        return SystemClock.elapsedRealtime() - last < windowMs
    }

    fun setInProgress(value: Boolean) {
        if (value) {
            val was = dragging.getAndSet(true)
            if (!was) lastIdleElapsedMs.set(0L)
            return
        }
        val was = dragging.getAndSet(false)
        if (was) {
            lastIdleElapsedMs.set(SystemClock.elapsedRealtime())
            idleEpoch++
        }
    }
}

/** 唯一 Provide 点：`LightSpotShellRoot`（实例来自 `AppShellNavigationViewModel.paneDrag`）。 */
val LocalAdaptivePaneDrag = staticCompositionLocalOf<AdaptivePaneDragSession> {
    error("LocalAdaptivePaneDrag 必须由 Activity（LightSpotShellRoot）提供")
}

/** 拖动中未展开滑动操作时，卡片宽高只记 atomic，禁止写 Snapshot 以免每帧重组 Feed/播客卡。 */
internal fun shouldSkipPaneDragSizeSnapshot(
    sessionInProgress: Boolean,
    swipeExpanded: Boolean,
): Boolean = sessionInProgress && !swipeExpanded
