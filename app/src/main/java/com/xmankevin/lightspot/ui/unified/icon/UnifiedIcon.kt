package com.xmankevin.lightspot.ui.unified.icon

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

enum class UnifiedIconSize(val points: Int) {
    Dp8(8),
    Dp12(12),
    Dp16(16),
    Dp18(18),
    Dp20(20),
    Dp22(22),
    Dp24(24),
    Dp48(48),
}

enum class UnifiedIconTint {
    OnSurface,
    OnSurfaceVariant,
    Error,
    Primary,
}

@Composable
fun UnifiedIcon(
    image: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: UnifiedIconSize? = null,
    tint: Color = Color.Unspecified,
    tier: UnifiedIconTint? = null,
) {
    val color = when (tier) {
        UnifiedIconTint.OnSurface -> MaterialTheme.colorScheme.onSurface
        UnifiedIconTint.OnSurfaceVariant -> MaterialTheme.colorScheme.onSurfaceVariant
        UnifiedIconTint.Error -> MaterialTheme.colorScheme.error
        UnifiedIconTint.Primary -> MaterialTheme.colorScheme.primary
        null -> if (tint == Color.Unspecified) LocalContentColor.current else tint
    }
    Icon(
        imageVector = image,
        contentDescription = contentDescription,
        modifier = if (size != null) modifier.size(size.points.dp) else modifier,
        tint = color,
    )
}
