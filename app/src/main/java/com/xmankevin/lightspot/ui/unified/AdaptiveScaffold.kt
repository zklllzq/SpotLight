package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.reportHdrSampleBackdropOrigin

import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeCoordinator
import com.xmankevin.lightspot.ui.unified.chrome.LayerBackdropFloatingChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.LocalLayerBackdropFloatingChromeCoordinator
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
/**
 * 自适应脚手架。
 * - 内容区 [layerBackdrop] → [LocalPageContentBackdrop]（底栏 / 顶栏 / 侧栏 / 回顶同采）。
 * - 底栏 / tabBar / 竖向底岛 / **回顶等浮动 chrome** 须在 layerBackdrop **外**绘制。
 * - [LocalHdrGlassSampleSlotRegistry] 在脚手架提供，供页内 HDR 上报与层外回顶玻璃挖洞共用。
 * - 采样源须铺满整屏（含 Rail 占位带）：否则靠近侧栏的 blur 核采到透明边 → 渐隐。
 * - 横屏时 [LocalListExtendsUnderNavigationRail] 为 true：父级列表视口伸进 Rail 带（卡片仍在列表里）。
 * - [MainActivity] `configChanges` 含 orientation：须按方向重建 Backdrop，禁止旋转后采废坐标。
 */
@Composable
fun AdaptiveScaffold(
    useNavigationRail: Boolean,
    modifier: Modifier = Modifier,
    contentPaddingStart: Dp = if (useNavigationRail) AdaptiveLayoutTokens.NavigationRailWidth else 0.dp,
    contentPaddingBottom: Dp = 0.dp,
    tabBarVisible: Boolean = true,
    tabBar: @Composable () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val orientation = LocalConfiguration.current.orientation
    val backgroundColor = contentAreaBackground()
    val pageBackdrop = key(orientation) {
        rememberLayerBackdrop {
            drawRect(backgroundColor)
            drawContent()
        }
    }
    val shellChrome = LocalAdaptiveShellChromeState.current
    val floatingChrome = remember { LayerBackdropFloatingChromeCoordinator() }
    val hdrSlotRegistry = remember { HdrGlassSampleSlotRegistry() }
    SideEffect {
        shellChrome?.activePageContentBackdrop = pageBackdrop
        shellChrome?.chromeOrientation = orientation
    }
    DisposableEffect(pageBackdrop, shellChrome) {
        onDispose {
            if (shellChrome != null && shellChrome.activePageContentBackdrop === pageBackdrop) {
                shellChrome.activePageContentBackdrop = null
            }
        }
    }

    val topPlateOccluder = remember { LandscapeTopPlateOccluderStore() }
    Box(modifier = modifier.fillMaxSize().graphicsLayer { clip = false }) {
        CompositionLocalProvider(
            LocalPageContentBackdrop provides pageBackdrop,
            LocalLayerBackdropFloatingChromeCoordinator provides floatingChrome,
            LocalHdrGlassSampleSlotRegistry provides hdrSlotRegistry,
            LocalListExtendsUnderNavigationRail provides useNavigationRail,
            LocalLandscapeTopPlateOccluder provides if (useNavigationRail) topPlateOccluder else null,
        ) {
            CompositionLocalProvider(
                LocalInsidePageHazeSource provides true,
                LocalInsidePageBackdropSource provides true,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { clip = false }
                        .background(backgroundColor)
                        .reportHdrSampleBackdropOrigin(pageBackdrop)
                        .layerBackdrop(pageBackdrop),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = contentPaddingStart, bottom = contentPaddingBottom)
                            .zIndex(9f)
                            .graphicsLayer { clip = false },
                        content = content,
                    )
                }
            }
            LayerBackdropFloatingChromeHost(coordinator = floatingChrome)
            if (useNavigationRail && tabBarVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(AdaptiveLayoutTokens.NavigationRailWidth)
                        .zIndex(8f),
                ) {
                    tabBar()
                }
            } else if (tabBarVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(8f)
                        .graphicsLayer { clip = false },
                ) {
                    tabBar()
                }
            }
        }
    }
}
