package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlin.math.roundToInt

/** 分段切换高度。内边距见 [UnifiedSegmentedControlPaddingDp]。不新建采样点，也不改开关和底栏。 */
const val UnifiedSegmentedControlHeightDp: Int = 40

const val UnifiedSegmentedControlPaddingDp: Int = 4

@Composable
fun UnifiedSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    Box(
        modifier = modifier
            .height(UnifiedSegmentedControlHeightDp.dp)
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(UnifiedSegmentedControlPaddingDp.dp),
    ) {
        if (items.isEmpty()) return@Box
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val segmentWidth = maxWidth / items.size
            val segmentPx = with(LocalDensity.current) { segmentWidth.toPx() }
            val highlightX by animateFloatAsState(
                targetValue = segmentPx * safeIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "segmentHighlight",
            )
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(highlightX.roundToInt(), 0) }
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.primary),
            )
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { index, label ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        DisplayText(
                            text = label,
                            kind = DisplayTextKind.Button,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (index == safeIndex) scheme.onPrimary else scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
