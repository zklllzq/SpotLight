package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.util.display.DisplayTextKind

internal val UnifiedInsightWarmAccent = UnifiedAuroraBlobAmber
internal val UnifiedInsightCoolAccent = UnifiedAuroraBlobBlue
val UnifiedInsightBlindAccent = Color(0xFFF472B6)

fun insightDriftAccent(label: String): Color =
    if (label == "在升温") UnifiedInsightWarmAccent else UnifiedInsightCoolAccent

data class UnifiedInsightMetricTile(
    val kind: String,
    val value: String,
    val detail: String,
    val accent: Color,
    val anchorKey: String? = null,
    val showTrailingArrow: Boolean = false,
    val cliId: String? = null,
)

internal fun insightMetricGridColumns(widthDp: Float, count: Int): Int {
    if (count <= 0) return 1
    val maxByWidth = when {
        widthDp >= 720f -> 4
        widthDp >= 520f -> 3
        widthDp >= 300f -> 2
        else -> 1
    }
    return minOf(count, maxByWidth).coerceAtLeast(1)
}

@Composable
fun UnifiedInsightMetricGrid(
    tiles: List<UnifiedInsightMetricTile>,
    modifier: Modifier = Modifier,
    onTileClick: ((index: Int, tile: UnifiedInsightMetricTile) -> Unit)? = null,
) {
    if (tiles.isEmpty()) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = insightMetricGridColumns(maxWidth.value, tiles.size)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tiles.chunked(columns).forEachIndexed { rowIndex, rowTiles ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowTiles.forEachIndexed { columnIndex, tile ->
                        val index = rowIndex * columns + columnIndex
                        UnifiedInsightMetricCard(
                            tile = tile,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = if (tile.showTrailingArrow && onTileClick != null) {
                                { onTileClick(index, tile) }
                            } else {
                                {}
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedInsightMetricCard(
    tile: UnifiedInsightMetricTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    UnifiedCard(
        onClick = onClick,
        modifier = modifier,
        groupPosition = UnifiedCardGroupPosition.Single,
        animateContentSize = false,
        fillIncomingHeight = true,
        cliId = tile.cliId,
        anchorKey = tile.anchorKey,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(UnifiedCardTextToTrailingSpacing),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(tile.accent),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Top,
            ) {
                DisplayText(
                    text = tile.kind,
                    kind = DisplayTextKind.Tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DisplayText(
                    text = tile.value,
                    kind = DisplayTextKind.Title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tile.accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (tile.detail.isNotBlank()) {
                    DisplayText(
                        text = tile.detail,
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (tile.showTrailingArrow) {
                UnifiedIcon(
                    image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = UnifiedIconSize.Dp20,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
}
