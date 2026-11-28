package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.core.motion.ArticleTransitionTiming
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 子级全屏页盖住底层 Lazy 列表时为 true：跳过 [rememberListItemMotionSpecs] 的位移动画，
 * 避免与进/退子页 slide 叠帧抢主线程。
 */
val LocalListUnderOverlayActive = compositionLocalOf { false }

/**
 * 文章/子级覆盖层落下后，再把 [LocalListUnderOverlayActive] 多压一段时间：
 * 对齐底层 Home 快照退出 blit 窗，避免 overlay 末帧、VM 卸树与列表 item 位移动画同帧抢主线程。
 */
object ListUnderOverlayHold {
    val SETTLE_AFTER_CLOSE_MS: Int =
        ArticleTransitionTiming.HOME_SNAPSHOT_FREEZE_EXIT_MS +
            ArticleTransitionTiming.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS

    fun isActive(overlayActive: Boolean, settling: Boolean): Boolean =
        overlayActive || settling
}

@Composable
fun rememberListUnderOverlayHold(overlayActive: Boolean): Boolean {
    var wasCovering by remember { mutableStateOf(overlayActive) }
    if (overlayActive) {
        wasCovering = true
    }
    LaunchedEffect(overlayActive) {
        if (overlayActive) return@LaunchedEffect
        if (!wasCovering) return@LaunchedEffect
        delay(ListUnderOverlayHold.SETTLE_AFTER_CLOSE_MS.toLong())
        wasCovering = false
    }
    return ListUnderOverlayHold.isActive(overlayActive, wasCovering)
}

/**
 * 子级页打开时冻结底层列表的 measure/layout/draw：仅 GPU 离屏纹理 blit，不再每帧 record 整棵 Lazy 树。
 * 进/退场短窗内同样只 blit，与 [ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS] 对齐。
 */
@Composable
fun OverlayCompositionFreezeHost(
    freezeActive: Boolean,
    modifier: Modifier = Modifier,
    blockTouches: Boolean = freezeActive,
    transitionMs: Int = ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS,
    content: @Composable () -> Unit,
) {
    val snapshotLayer = rememberGraphicsLayer()
    var enterBlitWindow by remember { mutableStateOf(false) }
    var exitBlitWindow by remember { mutableStateOf(false) }
    var wasActive by remember { mutableStateOf(false) }

    LaunchedEffect(freezeActive) {
        if (freezeActive && !wasActive) {
            enterBlitWindow = true
            delay(transitionMs.toLong())
            enterBlitWindow = false
        } else if (!freezeActive && wasActive) {
            exitBlitWindow = true
            delay(transitionMs.toLong())
            exitBlitWindow = false
        }
        wasActive = freezeActive
    }

    val blitOnly = freezeActive || enterBlitWindow || exitBlitWindow
    val underOverlay = LocalListUnderOverlayActive.current || blitOnly

    CompositionLocalProvider(LocalListUnderOverlayActive provides underOverlay) {
        val gpuLayerModifier = Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
        if (blitOnly) {
            Box(
                modifier = modifier
                    .then(gpuLayerModifier)
                    .drawWithContent {
                        val cw = size.width.roundToInt()
                        val ch = size.height.roundToInt()
                        val ls = snapshotLayer.size
                        if (ls.width == cw && ls.height == ch && cw > 0 && ch > 0) {
                            drawLayer(snapshotLayer)
                        }
                    }
                    .then(
                        if (blockTouches) {
                            Modifier.pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent()
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        } else {
            Box(
                modifier = modifier
                    .then(gpuLayerModifier)
                    .drawWithContent {
                        snapshotLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(snapshotLayer)
                    },
            ) {
                content()
            }
        }
    }
}

/**
 * 横屏分栏子父级：子栈/全屏 overlay **完全盖住**列表时，冻结 compose 并 GPU blit（如设置子页、播客 overlay）。
 * 不用于首页「左列表 + 右文章」同屏分栏——该场景用 [LandscapeSplitHomeListHost]。
 */
@Composable
fun LandscapePaneUnderDetailHost(
    detailOverlayActive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalPaneActive provides (LocalPaneActive.current && !detailOverlayActive),
        LocalSettingsChildOverlayActive provides detailOverlayActive,
    ) {
        OverlayCompositionFreezeHost(
            freezeActive = detailOverlayActive,
            modifier = modifier.testTag("landscape_pane_under_detail_host"),
        ) {
            content()
        }
    }
}

/**
 * 横屏首页分栏：右栏文章打开时左栏列表仍可见且须可滚动/点选。
 * 不做整树 GPU 冻结、不吞触摸；仅 [LocalListUnderOverlayActive] 跳过列表项位移动画，
 * 减轻 prevec 等后台更新在阅读期触发列表重组导致的主线程卡顿/返回闪退。
 */
@Composable
fun LandscapeSplitHomeListHost(
    articlePaneOpen: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val listUnderOverlay = rememberListUnderOverlayHold(articlePaneOpen)
    CompositionLocalProvider(
        LocalListUnderOverlayActive provides listUnderOverlay,
    ) {
        Box(
            modifier = modifier
                .graphicsLayer { clip = false }
                .testTag("landscape_split_home_list_host"),
        ) {
            content()
        }
    }
}
