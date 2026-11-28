package com.xmankevin.lightspot.ui.unified
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedChromeProfile

/** 关注主题页 / 选择标签面板等大尺寸可选中标签统一色（选中 primary；未选 secondaryContainer + tint-only）。 */
@Composable
fun unifiedSelectableLargeTagColors(
    selected: Boolean,
    denseTagProfile: Boolean = false,
): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return if (selected) {
        scheme.primary to scheme.onPrimary
    } else if (denseTagProfile) {
        // 未选中：相对页背板/面板背板更跳；亮色固定冷灰蓝，暗色抬满 secondaryContainer。
        // DenseTag 仍为 tint-only（不采样）。
        if (!isSystemInDarkTheme()) {
            Color(0xFFD0DBEC) to scheme.onSurface
        } else {
            scheme.secondaryContainer to scheme.onSecondaryContainer
        }
    } else {
        scheme.secondaryContainer.copy(alpha = 0.9f) to scheme.onSecondaryContainer
    }
}

/** 大尺寸可选中标签外观。 */
enum class UnifiedSelectableTagAppearance {
    /** 普通页面：primary / secondaryContainer 实色。 */
    Surface,
    /** 渐变摘要/分流卡：frosted 走方案 C 材质，不采独立卡源。 */
    GradientCardFrosted,
}

/**
 * 大尺寸可选中标签：与关注主题页 [TopicTagChipWithMenuGrid] / 添加标签面板共用同一套色与 frosted 按压。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun UnifiedSelectableLargeTag(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingCount: Int? = null,
    leadingIcon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    appearance: UnifiedSelectableTagAppearance = UnifiedSelectableTagAppearance.Surface,
    cliId: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val (containerColor, contentColor) = when (appearance) {
        UnifiedSelectableTagAppearance.Surface ->
            unifiedSelectableLargeTagColors(selected, denseTagProfile = true)
        UnifiedSelectableTagAppearance.GradientCardFrosted -> {
            if (selected) scheme.primary to scheme.onPrimary
            else Color.Transparent to Color.White
        }
    }
    UnifiedTag(
        text = text,
        modifier = modifier,
        size = UnifiedTagSize.Large,
        trailingCount = trailingCount,
        leadingIcon = leadingIcon,
        containerColor = containerColor,
        contentColor = contentColor,
        onClick = onClick,
        onLongClick = onLongClick,
        useGradientCardFrostedBackground = appearance == UnifiedSelectableTagAppearance.GradientCardFrosted,
        chromeProfile = UnifiedChromeProfile.DenseTag,
        cliId = cliId,
    )
}
