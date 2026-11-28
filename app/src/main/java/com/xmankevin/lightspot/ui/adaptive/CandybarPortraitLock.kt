package com.xmankevin.lightspot.ui.adaptive

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.atomic.AtomicInteger

/**
 * 直板机不跟随系统旋转；仅图片全屏查看允许 SENSOR。
 * 平板 / 折叠大屏（短边 ≥ [AdaptiveLayoutTokens.LargeScreenShortestWidthDp] 或铰链分隔）不锁方向。
 */
fun shortestWindowDpOf(configuration: Configuration): Int =
    minOf(configuration.screenWidthDp, configuration.screenHeightDp)

fun isCandybarPhone(
    shortestWindowDp: Int,
    isHingeSeparating: Boolean = false,
): Boolean = !isHingeSeparating &&
    shortestWindowDp < AdaptiveLayoutTokens.LargeScreenShortestWidthDp

/** 直板机才显示「直板机横屏分栏」；平板 / 折叠大屏默认已是父子级，不显示。 */
fun shouldShowCandybarLandscapeSwitch(
    shortestWindowDp: Int,
    isHingeSeparating: Boolean = false,
): Boolean = isCandybarPhone(shortestWindowDp, isHingeSeparating)

fun resolveCandybarRequestedOrientation(
    isCandybarPhone: Boolean,
    imageFullscreenActive: Boolean,
    forceLandscapeUi: Boolean = false,
): Int = when {
    !isCandybarPhone -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    imageFullscreenActive -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
    forceLandscapeUi -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
    else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}

/**
 * 直板机方向策略（纯函数，不持任何状态）。
 * 输入窗口/配置快照，输出应写入的 `requestedOrientation`；与当前值相同时返回 null（无需改）。
 */
object CandybarOrientationPolicy {
    fun resolve(
        currentRequestedOrientation: Int,
        shortestWindowDp: Int,
        isHingeSeparating: Boolean = false,
        imageFullscreenActive: Boolean = false,
        forceLandscapeUi: Boolean = false,
    ): Int? {
        val target = resolveCandybarRequestedOrientation(
            isCandybarPhone = isCandybarPhone(shortestWindowDp, isHingeSeparating),
            imageFullscreenActive = imageFullscreenActive,
            forceLandscapeUi = forceLandscapeUi,
        )
        return target.takeIf { it != currentRequestedOrientation }
    }
}

/**
 * Activity 级方向状态：图片全屏计数 + Debug「直板机横屏父子级」开关。
 * 由宿主 Activity 持有一份，经 [LocalCandybarOrientation]（`LightSpotShellRoot` 唯一 Provide）下发；
 * 禁止再退回进程级 object。
 */
const val EXTRA_QA_FORCE_CANDYBAR_LANDSCAPE = "qa_force_candybar_landscape"

class CandybarOrientationState {
    private val imageFullscreenCount = AtomicInteger(0)
    private var qaForceLandscape = false

    @Volatile
    var forceLandscapeUi: Boolean = false
        private set

    /** Debug：允许直板机旋转；仅横屏时走父子级，不强制横屏。写入后须 [sync]。 */
    fun setForceLandscapeUi(enabled: Boolean) {
        forceLandscapeUi = enabled || qaForceLandscape
    }

    /** 本次冷启动由脚本要求横屏。锁住后，设置开关写成关也不会把这次启动拧回竖屏。 */
    fun latchQaForceLandscape(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_QA_FORCE_CANDYBAR_LANDSCAPE, false) != true) return
        qaForceLandscape = true
        forceLandscapeUi = true
    }

    fun sync(
        activity: Activity,
        shortestWindowDp: Int = shortestWindowDpOf(activity.resources.configuration),
        isHingeSeparating: Boolean = false,
    ) {
        CandybarOrientationPolicy.resolve(
            currentRequestedOrientation = activity.requestedOrientation,
            shortestWindowDp = shortestWindowDp,
            isHingeSeparating = isHingeSeparating,
            imageFullscreenActive = imageFullscreenCount.get() > 0,
            forceLandscapeUi = forceLandscapeUi,
        )?.let { activity.requestedOrientation = it }
    }

    fun acquireImageFullscreen(
        activity: Activity,
        shortestWindowDp: Int,
        isHingeSeparating: Boolean,
    ) {
        imageFullscreenCount.incrementAndGet()
        sync(activity, shortestWindowDp, isHingeSeparating)
    }

    fun releaseImageFullscreen(
        activity: Activity,
        shortestWindowDp: Int,
        isHingeSeparating: Boolean,
    ) {
        imageFullscreenCount.updateAndGet { (it - 1).coerceAtLeast(0) }
        sync(activity, shortestWindowDp, isHingeSeparating)
    }
}

/** 唯一 Provide 点：`LightSpotShellRoot`（实例由宿主 Activity 持有）。 */
val LocalCandybarOrientation = staticCompositionLocalOf<CandybarOrientationState> {
    error("LocalCandybarOrientation 必须由 Activity（LightSpotShellRoot）提供")
}

/** 图片全屏 overlay 在场期间调用：直板机放开 SENSOR，退出后恢复锁竖屏。 */
@Composable
fun CandybarImageFullscreenOrientationEffect() {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    val orientation = LocalCandybarOrientation.current
    val adaptive = LocalAdaptiveInfo.current
    val configuration = LocalConfiguration.current
    val shortestWindowDp = adaptive?.shortestWindowDp
        ?: shortestWindowDpOf(configuration)
    val isHingeSeparating = adaptive?.isHingeSeparating == true
    DisposableEffect(activity, orientation, shortestWindowDp, isHingeSeparating) {
        orientation.acquireImageFullscreen(
            activity,
            shortestWindowDp,
            isHingeSeparating,
        )
        onDispose {
            orientation.releaseImageFullscreen(
                activity,
                shortestWindowDp,
                isHingeSeparating,
            )
        }
    }
}
