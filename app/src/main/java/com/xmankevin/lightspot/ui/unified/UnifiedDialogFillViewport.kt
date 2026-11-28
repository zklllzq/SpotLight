package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind

/**
 * 交互视口（源站人机验证 WebView 等）：标题 / 说明 / 页脚按内容测高，
 * **剩余高度整块给 content**，禁止再走 [UnifiedDialogMeasuredScrollBody] 的无限高 intrinsic + 纵滑。
 * WebView / AndroidView 不能被纵滑父级裁切或抢走手势。
 */
@Composable
internal fun UnifiedDialogFillViewportBody(
    title: String?,
    text: String?,
    maxBodyHeight: Dp,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit,
    fillContent: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier.fillMaxWidth().height(maxBodyHeight)) { constraints ->
        val density = this.density
        val maxBodyHeightPx = minOf(
            with(density) { maxBodyHeight.roundToPx() },
            constraints.maxHeight.takeUnless { it == Constraints.Infinity } ?: Int.MAX_VALUE,
        ).coerceAtLeast(0)
        val width = constraints.maxWidth.coerceAtLeast(0)
        val widthConstraints = Constraints(maxWidth = width, minHeight = 0, maxHeight = maxBodyHeightPx)

        val titlePlaceable = subcompose("fill_title") {
            if (title != null) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = displayCopyForUi(title, DisplayTextKind.Title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                Spacer(Modifier.height(0.dp))
            }
        }.first().measure(widthConstraints)

        val textPlaceable = subcompose("fill_text") {
            if (text != null) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = displayCopyForUi(text, DisplayTextKind.Body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                Spacer(Modifier.height(0.dp))
            }
        }.first().measure(widthConstraints)

        val footerPlaceable = subcompose("fill_footer") {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(24.dp))
                footer()
            }
        }.first().measure(widthConstraints)

        val fillHeightPx = (
            maxBodyHeightPx - titlePlaceable.height - textPlaceable.height - footerPlaceable.height
            ).coerceAtLeast(0)
        val fillPlaceable = subcompose("fill_content") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { fillHeightPx.toDp() }),
            ) {
                fillContent()
            }
        }.first().measure(Constraints.fixed(width, fillHeightPx))

        layout(width, maxBodyHeightPx) {
            var y = 0
            titlePlaceable.placeRelative(0, y)
            y += titlePlaceable.height
            textPlaceable.placeRelative(0, y)
            y += textPlaceable.height
            fillPlaceable.placeRelative(0, y)
            y += fillPlaceable.height
            footerPlaceable.placeRelative(0, y)
        }
    }
}
