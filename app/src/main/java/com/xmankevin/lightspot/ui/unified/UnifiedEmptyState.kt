package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
/**
 * 统一空状态：插图 + 提示文案组合，用于列表/任务为空等场景。
 * 插图和文字可按需配置；默认使用 [Icons.Default.PendingActions] 与 [MaterialTheme] 文案样式。
 *
 * 显示位置：应在内容区域（用于展示指定内容的空白区域）内垂直、水平居中。调用方需将本组件放入
 * 填满该内容区域的容器中并设置 contentAlignment = [Alignment.Center]（如 Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center)；
 * LazyColumn 的 item 内可使用 Modifier.fillParentMaxHeight() 使 item 占满可视高度后再居中）。
 *
 * @param text 提示文案
 * @param modifier 外层修饰
 * @param icon 插图图标，默认 [Icons.Default.PendingActions]
 * @param iconTint 插图着色，默认 [MaterialTheme.colorScheme.onSurfaceVariant] 50% 透明度
 * @param iconSize 插图尺寸，默认 96.dp
 * @param iconTextSpacing 插图与文案间距，默认 16.dp
 * @param textStyle 文案样式，默认 [MaterialTheme.typography.bodyLarge]
 * @param textColor 文案颜色，默认 [MaterialTheme.colorScheme.onSurfaceVariant]
 * @param animateTextChangeAsTypewriter 为 true 时：图标固定不刷新，仅文案随 [text] 变化；首次出现时直接展示全文无动画，之后仅对变化的新增/删除部分做打字机效果（不整块重播）
 */
@Composable
fun UnifiedEmptyState(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.PendingActions,
    iconTint: Color? = null,
    iconSize: Dp = 96.dp,
    iconTextSpacing: Dp = 16.dp,
    textStyle: TextStyle? = null,
    textColor: Color? = null,
    animateTextChangeAsTypewriter: Boolean = false
) {
    val tint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    val style = textStyle ?: MaterialTheme.typography.bodyLarge
    val color = textColor ?: MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
        Spacer(Modifier.height(iconTextSpacing))
        if (animateTextChangeAsTypewriter) {
            val visibleChars = remember { Animatable(0f) }
            var previousText by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(text) {
                if (previousText == null) {
                    visibleChars.snapTo(text.length.toFloat())
                    previousText = text
                    return@LaunchedEffect
                }
                val fromLen = previousText!!.length
                val toLen = text.length
                // 若上次动画被取消（如连续输入），从当前可见长度继续，避免回跳并保证打字机连贯
                val startLen = visibleChars.value.toInt().coerceIn(
                    kotlin.math.min(fromLen, toLen),
                    kotlin.math.max(fromLen, toLen)
                )
                visibleChars.snapTo(startLen.toFloat())
                val delta = kotlin.math.abs(toLen - startLen)
                if (delta == 0) {
                    previousText = text
                    return@LaunchedEffect
                }
                val duration = (delta * 18).coerceIn(80, 320)
                visibleChars.animateTo(
                    toLen.toFloat(),
                    animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
                )
                previousText = text
            }
            val n = visibleChars.value.toInt()
            val displayText = when {
                previousText == null -> text
                n > text.length -> previousText!!.take(n)
                else -> text.take(n)
            }
            Text(
                text = displayCopyForUi(displayText, DisplayTextKind.Description),
                style = style,
                color = color
            )
        } else {
            Text(
                text = displayCopyForUi(text, DisplayTextKind.Description),
                style = style,
                color = color
            )
        }
    }
}
