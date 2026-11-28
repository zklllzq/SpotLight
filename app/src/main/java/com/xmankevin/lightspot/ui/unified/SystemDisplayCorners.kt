package com.xmankevin.lightspot.ui.unified

import android.os.Build
import android.view.View
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 系统圆角读不到（API≤30 / 读数失败）时的统一兜底值（v14810 用户已决：面板与弹窗一致 24dp）。 */
val SystemDisplayCornerFallbackDp: Dp = 24.dp

/**
 * 弹窗 / 面板跟随系统屏幕圆角时的上限（用户已决：除 follow 设备外，圆角值封顶 36dp）。
 * 直角屏（0）与兜底 24dp 不受影响。
 */
val SystemDisplayCornerMaxDp: Dp = 36.dp

/** 转屏后这一帧系统圆角常读成 0。同一块屏刚才读到过正半径时，先沿用，不要把整页收成直角。 */
private var lastPositiveScreenCorners: SystemDisplayCornerRadii? = null

/** 屏幕四角圆角半径（dp）。 */
data class SystemDisplayCornerRadii(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
)

/** 单角换算：API 31+ 取系统 px；px=0 跟随系统直角；null/失败与 API≤30 回落 [fallback]；正半径封顶 [max]。 */
fun resolveDisplayCornerRadiusDp(
    apiLevel: Int,
    cornerRadiusPx: Int?,
    density: Float,
    fallback: Dp,
    max: Dp = SystemDisplayCornerMaxDp,
): Dp {
    if (apiLevel < Build.VERSION_CODES.S) return fallback.coerceAtMost(max)
    val px = cornerRadiusPx ?: return fallback.coerceAtMost(max)
    if (px <= 0) return 0.dp
    return (px / density).dp.coerceAtMost(max)
}

/** 四角半径 → 形状。 */
fun systemDisplayCornerShape(radii: SystemDisplayCornerRadii): RoundedCornerShape = RoundedCornerShape(
    topStart = radii.topStart,
    topEnd = radii.topEnd,
    bottomStart = radii.bottomStart,
    bottomEnd = radii.bottomEnd,
)

/**
 * 读取当前屏幕四角实际圆角（v14810 bug7/优化8 公共组件）。
 *
 * - 面板/弹窗在独立 Dialog VRI，系统 display 圆角须从 Activity 窗口 decorView 读（sheet 自身 View 常为 0）。
 * - 不挂 OnApplyWindowInsetsListener（多组件互踩 decorView listener 的坑）；
 *   以 [LocalConfiguration] 为 remember 键，折叠屏跨屏/分屏等配置变化时重组重读。
 * - 正半径封顶 [SystemDisplayCornerMaxDp]（36dp）。
 */
@Composable
fun rememberSystemDisplayCornerRadii(
    fallback: Dp = SystemDisplayCornerFallbackDp,
    /** 整页层贴合屏幕时传 [Dp.Infinity]，不封顶。 */
    max: Dp = SystemDisplayCornerMaxDp,
): SystemDisplayCornerRadii {
    val context = LocalContext.current
    val composeView = LocalView.current
    val density = LocalDensity.current.density
    val configuration = LocalConfiguration.current
    val apiLevel = Build.VERSION.SDK_INT

    val activityDecorView: View? = remember(context, composeView) {
        var ctx: android.content.Context? = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) return@remember ctx.window.decorView
            ctx = ctx.baseContext
        }
        null
    }

    return remember(configuration, apiLevel, density, fallback, max, activityDecorView) {
        val read = if (apiLevel < Build.VERSION_CODES.S) {
            val capped = fallback.coerceAtMost(max)
            SystemDisplayCornerRadii(capped, capped, capped, capped)
        } else {
            val insets = activityDecorView?.rootWindowInsets
            fun radius(position: Int): Int? =
                insets?.getRoundedCorner(position)?.radius
            SystemDisplayCornerRadii(
                topStart = resolveDisplayCornerRadiusDp(
                    apiLevel, radius(android.view.RoundedCorner.POSITION_TOP_LEFT), density, fallback, max,
                ),
                topEnd = resolveDisplayCornerRadiusDp(
                    apiLevel, radius(android.view.RoundedCorner.POSITION_TOP_RIGHT), density, fallback, max,
                ),
                bottomStart = resolveDisplayCornerRadiusDp(
                    apiLevel, radius(android.view.RoundedCorner.POSITION_BOTTOM_LEFT), density, fallback, max,
                ),
                bottomEnd = resolveDisplayCornerRadiusDp(
                    apiLevel, radius(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT), density, fallback, max,
                ),
            )
        }
        val positive = read.topStart.value > 0f || read.topEnd.value > 0f ||
            read.bottomStart.value > 0f || read.bottomEnd.value > 0f
        if (positive) {
            lastPositiveScreenCorners = read
            read
        } else {
            lastPositiveScreenCorners ?: read
        }
    }
}
