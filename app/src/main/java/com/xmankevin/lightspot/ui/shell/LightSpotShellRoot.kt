package com.xmankevin.lightspot.ui.shell

import android.widget.Toast
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession
import com.xmankevin.lightspot.ui.adaptive.CandybarOrientationState
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.LocalCandybarOrientation
import com.xmankevin.lightspot.ui.business.LocalPodcastPlayback
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.LocalUiPerformanceGate
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlowOverlayCoordinator
import java.util.concurrent.atomic.AtomicBoolean

private val FallbackToastShown = AtomicBoolean(false)

/**
 * 唯一 CompositionLocal Provide 点（MainActivity / VideoPlayerActivity / debug Activity 均须包住）。
 *
 * @param paneDrag 横屏分割线拖动会话；MainActivity 传 `AppShellNavigationViewModel.paneDrag`，
 *   无分栏的宿主（视频全屏 / debug）传各自 `remember` 的独立实例。
 * @param candybarOrientation 直板机方向状态（图片全屏计数 + Debug 横屏开关），由宿主 Activity 持有。
 */
@Composable
fun LightSpotShellRoot(
    hdrDisplayEnabled: Boolean,
    hdrGlowOverlayCoordinator: HdrGlowOverlayCoordinator,
    paneDrag: AdaptivePaneDragSession,
    candybarOrientation: CandybarOrientationState,
    overscrollFactory: OverscrollFactory? = null,
    content: @Composable () -> Unit,
) {
    val snapshot = remember {
        LightSpotShellDependencies.resolveLocals(debug = BuildConfig.DEBUG)
    }
    val context = LocalContext.current
    LaunchedEffect(snapshot.fallback) {
        if (snapshot.fallback && !BuildConfig.DEBUG && FallbackToastShown.compareAndSet(false, true)) {
            Toast.makeText(context, "媒体缓存暂不可用", Toast.LENGTH_SHORT).show()
        }
    }
    if (overscrollFactory != null) {
        CompositionLocalProvider(
            LocalHdrDisplayEnabled provides hdrDisplayEnabled,
            LocalHdrGlowOverlayCoordinator provides hdrGlowOverlayCoordinator,
            LocalOverscrollFactory provides overscrollFactory,
            LocalAdaptivePaneDrag provides paneDrag,
            LocalCandybarOrientation provides candybarOrientation,
            LocalArticleMedia provides snapshot.articleMedia,
            LocalPodcastPlayback provides snapshot.podcastPlayback,
            LocalUiPerformanceGate provides snapshot.uiPerformanceGate,
            LocalHdrCapabilities provides snapshot.hdrCapable,
            content = content,
        )
    } else {
        CompositionLocalProvider(
            LocalHdrDisplayEnabled provides hdrDisplayEnabled,
            LocalHdrGlowOverlayCoordinator provides hdrGlowOverlayCoordinator,
            LocalAdaptivePaneDrag provides paneDrag,
            LocalCandybarOrientation provides candybarOrientation,
            LocalArticleMedia provides snapshot.articleMedia,
            LocalPodcastPlayback provides snapshot.podcastPlayback,
            LocalUiPerformanceGate provides snapshot.uiPerformanceGate,
            LocalHdrCapabilities provides snapshot.hdrCapable,
            content = content,
        )
    }
}
