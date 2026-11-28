package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy

/**
 * 可收起内容区（资讯摘要卡 [SummaryCard]、推理详情硬件元数据区等）共用的展开动效与按钮布局 token。
 * 避免多处复制 duration/inset 导致漂移。
 */
internal object ExpandableContentMotion {
    const val expandDurationMillis = 500
    const val expandButtonFadeDurationMillis = 200
    val heightSpec: FiniteAnimationSpec<Int> = spring(
        dampingRatio = FluxFrameMotionPolicy.EXPAND_SPRING_DAMPING,
        stiffness = FluxFrameMotionPolicy.EXPAND_SPRING_STIFFNESS,
    )
    val expandEasing = androidx.compose.animation.core.FastOutSlowInEasing
    val expandButtonInset = 4.dp
    /** 摘要卡展开后的描边：比收起时更粗、更亮。 */
    val expandedBorderWidth = 1.5.dp
    const val expandedBorderAlpha = 0.85f
    /** 可视圆钮 40.dp + [expandButtonInset]（摘要正文区文字避让，与 [UnifiedCircleButton] 绘制尺寸一致）。 */
    val summaryTextExpandButtonAvoidEndPadding = 40.dp + expandButtonInset
    /** [UnifiedCircleButton] 热区 48.dp + 与内容右缘 [expandButtonInset] + 与标题/副标题间距 8.dp */
    val expandButtonAvoidEndPadding = 48.dp + expandButtonInset + 8.dp

    /** 暗色卡片本身就是 surfaceVariant，半透明同色铺上去分不开，暗色改用更高一档的表面色。 */
    @Composable
    fun expandButtonContainerColor(): Color = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    @Composable
    fun expandButtonBorderColor(): Color = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }
}

@Composable
fun Modifier.fluxExpandStagger(index: Int, active: Boolean): Modifier {
    val shift = remember { Animatable(0f) }
    LaunchedEffect(active, index) {
        if (!active) {
            shift.snapTo(0f)
            return@LaunchedEffect
        }
        shift.snapTo(1f)
        kotlinx.coroutines.delay((index.coerceAtMost(8) * FluxFrameMotionPolicy.EXPAND_STAGGER_MS).toLong())
        shift.animateTo(
            0f,
            spring(
                dampingRatio = FluxFrameMotionPolicy.EXPAND_SPRING_DAMPING,
                stiffness = FluxFrameMotionPolicy.EXPAND_SPRING_STIFFNESS,
            ),
        )
    }
    return graphicsLayer {
        translationY = shift.value * 10f * density
        alpha = 1f - shift.value * 0.45f
    }
}
