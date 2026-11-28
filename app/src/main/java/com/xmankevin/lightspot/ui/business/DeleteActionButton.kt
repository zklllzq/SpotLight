package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionDisabledColor

/** 标准删除胶囊按钮：警告色 icon + 文案。 */
@Composable
fun UnifiedDeleteCapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    text: String = "删除",
    icon: ImageVector = Icons.Default.Delete,
    cliId: String? = null,
) {
    val tint = if (enabled) unifiedDestructiveActionColor() else unifiedDestructiveActionDisabledColor()
    UnifiedCapsuleButton(
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        text = text,
        enabled = enabled,
        iconTint = tint,
        textColor = tint,
        cliId = cliId,
    )
}
