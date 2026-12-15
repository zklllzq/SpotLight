package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.glass.GlassReadableForeground
/**
 * 图标/图标主题占位，便于后续接入自定义图标库或统一图标规范。
 *
 * 当前：仅提供与 [MaterialTheme] 一致的默认着色与尺寸建议，供 [UnifiedCircleButton]、
 * 工具栏、摘要卡等复用。后续可在此处接入第三方 Icon SDK 或应用级图标集。
 */
object IconScaffolding {

    /**
     * 工具栏、导航栏图标默认着色（与 [MaterialTheme.colorScheme.onSurface] 一致）。
     * 后续可改为从主题扩展或图标库读取。
     */
    @Composable
    fun toolbarIconTint(): Color = MaterialTheme.colorScheme.onSurface

    /**
     * 次级图标（如筛选、标签）默认着色。
     */
    @Composable
    fun secondaryIconTint(): Color = MaterialTheme.colorScheme.onSurfaceVariant

    /**
     * 浮层/卡片内图标（如摘要卡上的白色图标）由调用方传色，此处仅作占位说明。
     * 后续若有统一“浮层图标色”规范可在此提供。
     */
    @Composable
    fun overlayIconTint(): Color = MaterialTheme.colorScheme.onSurface

    /** 工具栏图标建议尺寸（与 [UnifiedCircleButton] 内 24.dp 一致） */
    const val TOOLBAR_ICON_SIZE_DP: Int = 24

    /** 小按钮/内联图标建议尺寸 */
    const val SMALL_ICON_SIZE_DP: Int = 18
}

/** 底部栏 / 横屏 Rail TAB 图标与文字着色（选中 tertiary 渐变亮色，未选中亮黑/暗白 100%）。 */
data class AdaptiveTabItemColors(
    val iconTint: Color,
    val textColor: Color,
)

/** 选中 TAB 标签字重（同字号下尽量拉开与 Normal 的视觉差）。 */
val AdaptiveTabSelectedLabelWeight = FontWeight.Black

/** 预选中（手指悬停、未提交）TAB 标签字重：介于未选与选中之间。 */
val AdaptiveTabPreviewedLabelWeight = FontWeight.SemiBold

/** 未选中 TAB 标签字重。 */
val AdaptiveTabUnselectedLabelWeight = FontWeight.Normal

/** 底栏 / Rail TAB 文案行高：锁死布局，避免 Black/Normal 字重把 icon+文字整列顶偏。 */
val AdaptiveTabLabelLineHeight = 16.sp

/** 底栏 / Rail TAB 文案占位高度（与 [AdaptiveTabLabelLineHeight] 一致）。 */
val AdaptiveTabLabelBoxHeight = 16.dp

/**
 * 底栏 / Rail TAB 标签样式：统一 [labelSmall] 11sp，字重区分选中 / 预选中 / 未选中。
 */
@Composable
fun adaptiveTabLabelStyle(
    isSelected: Boolean,
    isPreviewed: Boolean = false,
    lockWeightForAlignment: Boolean = false,
): TextStyle =
    MaterialTheme.typography.labelSmall.copy(
        fontWeight = when {
            lockWeightForAlignment -> AdaptiveTabUnselectedLabelWeight
            isSelected -> AdaptiveTabSelectedLabelWeight
            isPreviewed -> AdaptiveTabPreviewedLabelWeight
            else -> AdaptiveTabUnselectedLabelWeight
        },
        fontSize = 11.sp,
        lineHeight = AdaptiveTabLabelLineHeight,
    )

/** 底栏 / Rail TAB 标签（统一样式与 [DisplayTextKind.Tag] 文案）。 */
@Composable
fun AdaptiveTabLabel(
    text: String,
    isSelected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    isPreviewed: Boolean = false,
    lockWeightForAlignment: Boolean = false,
) {
    Text(
        text = displayCopyForUi(text, DisplayTextKind.Tag),
        style = adaptiveTabLabelStyle(isSelected, isPreviewed, lockWeightForAlignment),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .height(AdaptiveTabLabelBoxHeight)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** 选中 TAB 主题色：tertiary 向 onSurface 混合，玻璃背板上更可读。 */
@Composable
fun adaptiveTabSelectedColor(): Color = GlassReadableForeground.boost(
    MaterialTheme.colorScheme.tertiary,
    MaterialTheme.colorScheme.onSurface,
)

/** 预选中色相对选中色的 alpha（未提交选中的隐喻）。 */
private const val AdaptiveTabPreviewedAlpha = 0.58f

/** 滑块离开槽位时选中色同步退去。1 = 滑块正在这一格，0 = 已经离开一整格。 */
fun bottomTabSelectionAmount(dragIndex: Float, index: Int): Float =
    (1f - kotlin.math.abs(dragIndex - index.toFloat())).coerceIn(0f, 1f)

/**
 * 统一底部栏与横屏左栏 TAB 前景色：
 * 未选中亮 100% 黑 / 暗 100% 白；选中为 tertiary；预选中为 tertiary × [AdaptiveTabPreviewedAlpha]。
 */
@Composable
fun rememberAdaptiveTabItemColors(
    isSelected: Boolean,
    isPreviewed: Boolean = false,
    /** 非空时颜色直接跟滑块位置，不再另做 160ms 补间，点击和拖动同一套。 */
    selectionAmount: Float? = null,
): AdaptiveTabItemColors {
    val unselected = if (isSystemInDarkTheme()) Color.White else Color.Black
    val selected = adaptiveTabSelectedColor()
    val previewed = selected.copy(alpha = AdaptiveTabPreviewedAlpha)
    if (selectionAmount != null) {
        val amount = selectionAmount.coerceIn(0f, 1f)
        val tracked = if (isPreviewed && amount <= 0.001f) previewed else lerp(unselected, selected, amount)
        return AdaptiveTabItemColors(tracked, tracked)
    }
    val target = when {
        isSelected -> selected
        isPreviewed -> previewed
        else -> unselected
    }
    val iconTint = animateColorAsState(
        targetValue = target,
        animationSpec = tween(160),
        label = "tabIconTint",
    )
    val textColor = animateColorAsState(
        targetValue = target,
        animationSpec = tween(160),
        label = "tabTextColor",
    )
    return AdaptiveTabItemColors(iconTint.value, textColor.value)
}
