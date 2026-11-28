package com.xmankevin.lightspot.ui.adaptive

import android.app.Activity
import android.content.res.Configuration
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/**
 * 统一的大屏自适应上下文，输出：
 * - 窗口尺寸级别 (Compact / Medium / Expanded)
 * - 横竖屏状态
 * - 折叠屏 Posture / Hinge 属性
 * - 是否推荐双窗格、列表列数、内容宽度上限等
 */
data class LightSpotAdaptiveInfo(
    val windowSizeClass: WindowSizeClass,
    val isLandscape: Boolean,
    val foldingFeature: FoldingFeature? = null,
    /** 当前窗口短边 dp（横竖屏取 min(宽,高)），不随直板机旋转把长边当成「大屏」。 */
    val shortestWindowDp: Int = 0,
    /** Debug：直板机强制横屏后启用父子级（仅 [com.xmankevin.lightspot.BuildConfig.DEBUG] 入口可开）。 */
    val forceCandybarLandscapeUi: Boolean = false,
) {
    val widthSizeClass: WindowWidthSizeClass = windowSizeClass.widthSizeClass
    val heightSizeClass: WindowHeightSizeClass = windowSizeClass.heightSizeClass

    /**
     * 是否允许使用双窗格（横屏父子级 / NavigationRail）。
     * 平板/折叠屏须横屏（或铰链分隔）；Expanded 竖屏仍走单栏竖屏方案。
     */
    val canUseDoublePane: Boolean = computeCanUseDoublePane(
        widthSizeClass = widthSizeClass,
        isLandscape = isLandscape,
        shortestWindowDp = shortestWindowDp,
        isHingeSeparating = foldingFeature?.isSeparating == true,
        forceCandybarLandscapeUi = forceCandybarLandscapeUi,
    )

    /**
     * 推荐的网格/列表列数 (例如播客卡片)
     */
    val recommendedColumns: Int = when (widthSizeClass) {
        WindowWidthSizeClass.Compact -> 1
        WindowWidthSizeClass.Medium -> if (isLandscape) 2 else 1
        WindowWidthSizeClass.Expanded -> if (isLandscape) 3 else 2
        else -> 1
    }

    /**
     * 文章或正文区域的推荐最大宽度，避免大屏下单行文字过长
     */
    val maxContentWidth: Dp = when (widthSizeClass) {
        WindowWidthSizeClass.Compact -> Dp.Unspecified
        WindowWidthSizeClass.Medium -> 720.dp
        WindowWidthSizeClass.Expanded -> 840.dp
        else -> Dp.Unspecified
    }

    /**
     * 折叠屏状态
     */
    val isHingeSeparating: Boolean = foldingFeature?.isSeparating == true
    val isFoldingVertical: Boolean = foldingFeature?.orientation == FoldingFeature.Orientation.VERTICAL
}

/**
 * 统一的 Local 变量，供各层界面直接消费，避免在页面中重新解析窗口尺寸
 */
val LocalAdaptiveInfo: ProvidableCompositionLocal<LightSpotAdaptiveInfo?> = staticCompositionLocalOf { null }

/**
 * 父子级双窗格门槛：铰链物理分隔强制启用；否则必须是大屏短边（平板/展开内屏），
 * 再叠加原有 Expanded / Medium+横屏 条件。禁止用直板机横屏宽边冒充大屏。
 */
fun computeCanUseDoublePane(
    widthSizeClass: WindowWidthSizeClass,
    isLandscape: Boolean,
    shortestWindowDp: Int,
    isHingeSeparating: Boolean,
    forceCandybarLandscapeUi: Boolean = false,
): Boolean {
    if (forceCandybarLandscapeUi && isLandscape) return true
    if (isHingeSeparating) return true
    if (shortestWindowDp < AdaptiveLayoutTokens.LargeScreenShortestWidthDp) return false
    return when {
        widthSizeClass == WindowWidthSizeClass.Expanded && isLandscape -> true
        widthSizeClass == WindowWidthSizeClass.Medium && isLandscape -> true
        else -> false
    }
}

/**
 * 在 Activity / App Shell 层记住并观察 [LightSpotAdaptiveInfo]
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun rememberLightSpotAdaptiveInfo(
    activity: Activity,
    forceCandybarLandscapeUi: Boolean = false,
): LightSpotAdaptiveInfo {
    val windowSizeClass = calculateWindowSizeClass(activity)
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val windowLayoutInfoState = remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity)
    }.collectAsStateWithLifecycle(initialValue = null)

    val foldingFeature = windowLayoutInfoState.value?.displayFeatures
        ?.filterIsInstance<FoldingFeature>()
        ?.firstOrNull()
    val containerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val shortestWindowDp = with(density) {
        minOf(containerSize.width.toDp().value, containerSize.height.toDp().value).roundToInt()
    }

    return remember(
        windowSizeClass,
        isLandscape,
        foldingFeature,
        shortestWindowDp,
        forceCandybarLandscapeUi,
    ) {
        LightSpotAdaptiveInfo(
            windowSizeClass,
            isLandscape,
            foldingFeature,
            shortestWindowDp,
            forceCandybarLandscapeUi,
        )
    }
}
