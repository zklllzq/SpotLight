package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlin.math.max
import kotlin.math.min

data class UnifiedMetricGridItem(
    val value: String,
    val label: String,
)

/** 按个数和卡宽算列数：窄卡少列，宽卡多列，不超过数据个数。 */
fun unifiedMetricGridColumnCount(
    itemCount: Int,
    widthDp: Float,
    minCellWidthDp: Float = 72f,
): Int {
    if (itemCount <= 0) return 1
    val maxByWidth = max(1, (widthDp / minCellWidthDp).toInt())
    return min(itemCount, maxByWidth)
}

@Composable
fun UnifiedMetricGrid(
    items: List<UnifiedMetricGridItem>,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    valueStyle: TextStyle = MaterialTheme.typography.headlineSmall,
    labelStyle: TextStyle = MaterialTheme.typography.labelSmall,
) {
    if (items.isEmpty()) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = unifiedMetricGridColumnCount(items.size, maxWidth.value)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowItems.forEach { item ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            DisplayText(
                                text = item.value,
                                kind = DisplayTextKind.Title,
                                style = valueStyle,
                                color = valueColor,
                            )
                            DisplayText(
                                text = item.label,
                                kind = DisplayTextKind.Description,
                                style = labelStyle,
                                color = labelColor,
                            )
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Column(modifier = Modifier.weight(1f)) {}
                    }
                }
            }
        }
    }
}

internal val UnifiedMetricGridAuroraValueStyle: TextStyle
    @Composable
    get() = MaterialTheme.typography.titleMedium.copy(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
    )
