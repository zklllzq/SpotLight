package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.reportHdrSampleBackdropOrigin

import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.LocalFloatingChromePortalEnabled
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.shouldPublishForegroundPageBackdrop
/**
 * 竖屏全屏 overlay（文章 / 设置 L2 / 子栈等）的前台 Page 采样宿主。
 *
 * 这些 overlay 是 [AdaptiveScaffold] 的**兄弟节点**，不在 Scaffold 的
 * layerBackdrop 子树内。若不在此注册前台 Page 源，[UnifiedDialog] 会采到被盖住的
 * Tab 底层（「上一级页面」）。
 *
 * 回顶等 OuterTransform chrome 经本 Host 内 [LayerBackdropFloatingChromeHost] 画在
 * 本层 layerBackdrop **外**，避免实况 HDR Surface 跟手形变。
 *
 * 横屏父子级勿包此 Host（子页仍在 Scaffold 内容区内，共用全页源即可）。
 *
 * @param active false 时不注册 layerBackdrop / shellChrome 采样，
 *   但仍以同一路径渲染 [content]，避免 active 切换吞掉进退场动画。
 */
@Composable
fun PortraitForegroundPageCaptureHost(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    /** 为假时仍可录采样源，但不登记成菜单要采的前台页。 */
    publishAsForeground: Boolean = active,
    content: @Composable () -> Unit,
) {
    val orientation = LocalConfiguration.current.orientation
    val pageBg = contentAreaBackground()
    val pageBackdrop = if (active) {
        key(orientation) {
            rememberLayerBackdrop {
                drawRect(pageBg)
                drawContent()
            }
        }
    } else {
        null
    }
    val shellChrome = LocalAdaptiveShellChromeState.current
    val hdrSlotRegistry = remember { HdrGlassSampleSlotRegistry() }
    SideEffect {
        val shell = shellChrome
        val publish = shouldPublishForegroundPageBackdrop(
            recordsSource = pageBackdrop != null,
            coversPage = publishAsForeground,
        )
        if (shell != null) {
            if (publish && pageBackdrop != null) {
                shell.activeForegroundPageContentBackdrop = pageBackdrop
                shell.foregroundPageCoversContent = true
            } else if (shell.activeForegroundPageContentBackdrop === pageBackdrop) {
                shell.activeForegroundPageContentBackdrop = null
                shell.foregroundPageCoversContent = false
            }
        }
        shell?.chromeOrientation = orientation
    }
    DisposableEffect(pageBackdrop, shellChrome) {
        onDispose {
            if (shellChrome != null &&
                shellChrome.activeForegroundPageContentBackdrop === pageBackdrop
            ) {
                shellChrome.activeForegroundPageContentBackdrop = null
                shellChrome.foregroundPageCoversContent = false
            }
        }
    }
    CompositionLocalProvider(
        LocalPageContentBackdrop provides pageBackdrop,
        LocalFloatingChromePortalEnabled provides false,
        LocalHdrGlassSampleSlotRegistry provides hdrSlotRegistry,
    ) {
        Box(modifier.fillMaxSize().graphicsLayer { clip = false }) {
            CompositionLocalProvider(
                LocalInsidePageHazeSource provides active,
                LocalInsidePageBackdropSource provides (pageBackdrop != null),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (active) Modifier.graphicsLayer { clip = false } else Modifier)
                        .then(
                            if (pageBackdrop != null) {
                                Modifier
                                    .reportHdrSampleBackdropOrigin(pageBackdrop)
                                    .layerBackdrop(pageBackdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    content()
                }
            }
        }
    }
}
