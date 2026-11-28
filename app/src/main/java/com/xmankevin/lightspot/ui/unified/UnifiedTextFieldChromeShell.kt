package com.xmankevin.lightspot.ui.unified
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonBorderWidth
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedFormFieldChromeHost
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeBorderColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableFrostedBarColor
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableFrostedChromeBackground
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive

/**
 * 统一输入框外壳 chrome：形状、玻璃/实色背板、顶栏同源描边与阴影门控。
 * 输入内核见 [UnifiedTextFieldInput]；本文件不含任何文本编辑逻辑。
 */
internal val UnifiedTextFieldShape = RoundedCornerShape(24.dp)

/** 聚焦描边。原型是内描 2px 主题色，0.5dp 的玻璃边在真机上看不见。 */
internal val UnifiedTextFieldFocusBorderWidth = 2.dp

/** Task 4.5 后：默认无 elevation；顶栏 compact 搜索框用按钮弱阴影对齐胶囊钮。 */
private val UnifiedTextFieldElevationDp = 0.dp
val LocalSuppressFormFieldElevation = compositionLocalOf { false }

@Composable
internal fun unifiedTextFieldUsesGlassChrome(customContainerColor: Color? = null): Boolean =
    customContainerColor == null && unifiedLiquidGlassPipelineActive()

/**
 * 弹窗 / 面板内表单：忽略调用方实色 [containerColor] / 关描边，与 RSS / 话题播客弹窗同源玻璃 chrome。
 */
internal data class OverlayFormFieldChrome(
    val containerColor: Color?,
    val borderColor: Color?,
    val topBarBorder: Boolean,
    val topBarAligned: Boolean,
)

internal fun resolveOverlayFormFieldChrome(
    overlayChromeHost: Boolean,
    containerColor: Color?,
    borderColor: Color?,
    topBarBorder: Boolean,
    topBarAligned: Boolean,
): OverlayFormFieldChrome {
    if (!overlayChromeHost) {
        return OverlayFormFieldChrome(
            containerColor = containerColor,
            borderColor = borderColor,
            topBarBorder = topBarBorder,
            topBarAligned = topBarAligned,
        )
    }
    return OverlayFormFieldChrome(
        containerColor = null,
        borderColor = null,
        topBarBorder = true,
        topBarAligned = true,
    )
}

@Composable
private fun BoxScope.UnifiedTextFieldGlassBackground(
    useGlassChrome: Boolean,
    solidContainerColor: Color,
    topBarBorder: Boolean,
    drawBorder: Boolean,
    borderColor: Color,
) {
    val topBarSelectableChrome = topBarBorder && drawBorder
    val focusBorder = borderColor == MaterialTheme.colorScheme.primary
    val strokeWidth = if (focusBorder) UnifiedTextFieldFocusBorderWidth else UnifiedButtonBorderWidth
    val resolvedBorder = if (topBarSelectableChrome && !focusBorder) {
        unifiedInteractiveChromeBorderColor()
    } else {
        borderColor
    }
    if (useGlassChrome && topBarSelectableChrome) {
        UnifiedTopBarSelectableFrostedChromeBackground(
            modifier = Modifier.fillMaxSize(),
            shape = UnifiedTextFieldShape,
            barColor = unifiedTopBarSelectableFrostedBarColor(),
            scrimAlpha = unifiedTagFrostedScrimAlpha(selected = false),
        )
        if (focusBorder) {
            Spacer(
                Modifier
                    .matchParentSize()
                    .unifiedAntiAliasedBorder(strokeWidth, borderColor, UnifiedTextFieldShape),
            )
        }
    } else if (topBarSelectableChrome) {
        Box(
            Modifier
                .fillMaxSize()
                .unifiedAntiAliasedClipAndBorder(
                    UnifiedTextFieldShape,
                    strokeWidth,
                    resolvedBorder,
                )
                .background(solidContainerColor, UnifiedTextFieldShape),
        )
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(solidContainerColor, UnifiedTextFieldShape)
                .then(
                    if (drawBorder) {
                        Modifier.unifiedAntiAliasedBorder(
                            strokeWidth,
                            resolvedBorder,
                            UnifiedTextFieldShape,
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

@Composable
internal fun UnifiedTextFieldChromeShell(
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    useGlassChrome: Boolean,
    solidContainerColor: Color,
    elevated: Boolean = false,
    topBarAligned: Boolean = false,
    topBarBorder: Boolean = true,
    onGradientChrome: Boolean = false,
    borderColor: Color = unifiedInteractiveChromeBorderColor(),
    content: @Composable () -> Unit,
) {
    // 阴影在 FormFieldChromeHost 形变层内侧，与字、胶囊同一 OuterTransform。
    val suppressElevation = LocalSuppressFormFieldElevation.current
    val shadowElevation = when {
        topBarAligned -> null
        elevated && !suppressElevation && UnifiedTextFieldElevationDp > 0.dp -> UnifiedTextFieldElevationDp
        else -> null
    }
    UnifiedFormFieldChromeHost(
        interactionSource = interactionSource,
        shape = UnifiedTextFieldShape,
        modifier = modifier,
        onGradientChrome = onGradientChrome,
        shadowElevation = shadowElevation,
        useTopBarSelectableChromeShadow = topBarAligned,
        background = {
            UnifiedTextFieldGlassBackground(
                useGlassChrome = useGlassChrome,
                solidContainerColor = solidContainerColor,
                topBarBorder = topBarBorder,
                drawBorder = topBarBorder,
                borderColor = borderColor,
            )
        },
        content = { content() },
    )
}
