package com.xmankevin.lightspot.ui.unified

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 删除/危险操作前景色（icon + 文案）。 */
@Composable
fun unifiedDestructiveActionColor(): Color = MaterialTheme.colorScheme.error

/** 删除/危险操作禁用态前景色。 */
@Composable
fun unifiedDestructiveActionDisabledColor(): Color =
    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
