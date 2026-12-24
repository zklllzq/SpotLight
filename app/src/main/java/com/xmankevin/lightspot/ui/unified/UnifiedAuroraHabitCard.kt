package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.LocalSettingsChildOverlayActive
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.util.display.DisplayTextKind

data class UnifiedAuroraLegendItem(
    val label: String,
    val color: Color,
)

data class UnifiedAuroraMetric(
    val value: String,
    val label: String,
)

enum class UnifiedAuroraHabitLayout {
    Shelf,
    Hero,
}

internal val UnifiedAuroraDriftMs = 12_000
internal val UnifiedAuroraBase = Color(0xFF0B1020)
internal val UnifiedAuroraTransitionFill = Color(0xFF2A2458)
internal val UnifiedAuroraBlobAmber = Color(0xFFFBBF24)
internal val UnifiedAuroraBlobViolet = Color(0xFFA78BFA)
internal val UnifiedAuroraBlobTeal = Color(0xFF2DD4BF)
internal val UnifiedAuroraBlobBlue = Color(0xFF337EFF)
internal val UnifiedAuroraLegendPalette = listOf(
    UnifiedAuroraBlobAmber,
    UnifiedAuroraBlobViolet,
    UnifiedAuroraBlobTeal,
    UnifiedAuroraBlobBlue,
)

@Composable
fun UnifiedAuroraHabitCard(
    kicker: String,
    title: String,
    subtitle: String,
    metrics: List<UnifiedAuroraMetric>,
    modifier: Modifier = Modifier,
    legend: List<UnifiedAuroraLegendItem> = emptyList(),
    onClick: (() -> Unit)? = null,
    anchorKey: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    layout: UnifiedAuroraHabitLayout = UnifiedAuroraHabitLayout.Shelf,
    /** 调用方知道自己被整页盖住时传 false；切走栏目和被子栈盖住由本组件自己判断。 */
    animateAurora: Boolean = true,
) {
    val click = onClick ?: {}
    val hero = layout == UnifiedAuroraHabitLayout.Hero
    UnifiedCard(
        onClick = click,
        modifier = modifier.fillMaxWidth(),
        groupPosition = UnifiedCardGroupPosition.Single,
        containerColor = UnifiedAuroraTransitionFill,
        anchorKey = anchorKey,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            UnifiedAuroraBackdrop(
                modifier = Modifier.matchParentSize(),
                blobAlpha = if (hero) 0.50f else 0.72f,
                animate = animateAurora,
            )
            if (hero) {
                UnifiedAuroraHeroBody(
                    kicker = kicker,
                    title = title,
                    metrics = metrics,
                    trailing = trailing,
                )
            } else {
                UnifiedAuroraShelfBody(
                    kicker = kicker,
                    title = title,
                    subtitle = subtitle,
                    metrics = metrics,
                    legend = legend,
                    trailing = trailing,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedAuroraShelfBody(
    kicker: String,
    title: String,
    subtitle: String,
    metrics: List<UnifiedAuroraMetric>,
    legend: List<UnifiedAuroraLegendItem>,
    trailing: (@Composable () -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (legend.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                legend.forEach { item ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(item.color),
                        )
                        DisplayText(
                            text = item.label,
                            kind = DisplayTextKind.Tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = kicker,
                    kind = DisplayTextKind.Description,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(modifier = Modifier.height(4.dp))
                DisplayText(
                    text = title,
                    kind = DisplayTextKind.Title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    DisplayText(
                        text = subtitle,
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
            }
            trailing?.invoke()
        }
        if (metrics.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                metrics.forEach { metric ->
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        DisplayText(
                            text = metric.value,
                            kind = DisplayTextKind.Title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                        DisplayText(
                            text = metric.label,
                            kind = DisplayTextKind.Description,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedAuroraHeroBody(
    kicker: String,
    title: String,
    metrics: List<UnifiedAuroraMetric>,
    trailing: (@Composable () -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnifiedIcon(
                image = AppIconStore.AiUserProfile,
                contentDescription = null,
                tint = Color.White,
                size = UnifiedIconSize.Dp24,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                DisplayText(
                    text = "AI 画像",
                    kind = DisplayTextKind.Subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
                DisplayText(
                    text = kicker.removePrefix("AI 画像 ·").trim().ifBlank { kicker },
                    kind = DisplayTextKind.Description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            trailing?.invoke()
        }
        Spacer(modifier = Modifier.height(20.dp))
        DisplayText(
            text = title,
            kind = DisplayTextKind.Body,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (metrics.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                metrics.forEach { metric ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        DisplayText(
                            text = metric.value,
                            kind = DisplayTextKind.Title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                            ),
                            color = Color.White,
                        )
                        DisplayText(
                            text = metric.label,
                            kind = DisplayTextKind.Description,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UnifiedAuroraBackdrop(
    modifier: Modifier = Modifier,
    blobAlpha: Float = 0.72f,
    animate: Boolean = true,
) {
    val running = animate && LocalPaneActive.current && !LocalSettingsChildOverlayActive.current
    // 停住时留在当前相位，恢复时从同一相位接着走，不跳回起点。
    val heldPhase = remember { mutableFloatStateOf(0f) }
    val phase: State<Float> = if (running) rememberAuroraPhase(heldPhase.floatValue) else heldPhase
    if (running) {
        DisposableEffect(phase) {
            onDispose { heldPhase.floatValue = phase.value }
        }
    }
    // 相位只在绘制阶段读，不逐帧重组。
    Canvas(modifier = modifier.background(UnifiedAuroraBase)) {
        drawAuroraBlobs(phase.value, blobAlpha)
    }
}

@Composable
private fun rememberAuroraPhase(startPhase: Float): State<Float> {
    val offset = remember {
        StartOffset((startPhase * UnifiedAuroraDriftMs).toInt(), StartOffsetType.FastForward)
    }
    return rememberInfiniteTransition(label = "habitAurora").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(UnifiedAuroraDriftMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = offset,
        ),
        label = "habitAuroraPhase",
    )
}

private fun DrawScope.drawAuroraBlobs(phase: Float, alpha: Float) {
    val w = size.width
    val h = size.height
    drawAuroraBlob(UnifiedAuroraBlobAmber, w * (0.20f + 0.06f * phase), h * (0.30f - 0.04f * phase), w * 0.42f, alpha)
    drawAuroraBlob(UnifiedAuroraBlobViolet, w * (0.70f - 0.05f * phase), h * (0.20f + 0.05f * phase), w * 0.40f, alpha)
    drawAuroraBlob(UnifiedAuroraBlobTeal, w * (0.80f - 0.04f * phase), h * (0.80f - 0.03f * phase), w * 0.46f, alpha)
    drawAuroraBlob(UnifiedAuroraBlobBlue, w * (0.25f + 0.05f * phase), h * (0.85f - 0.04f * phase), w * 0.40f, alpha)
}

/** 习惯页长出、缩回时整层铺的极光底。 */
internal fun DrawScope.drawUnifiedAuroraTransitionFill() {
    drawRect(UnifiedAuroraBase)
    val w = size.width
    val h = size.height
    drawAuroraBlob(UnifiedAuroraBlobAmber, w * 0.22f, h * 0.28f, w * 0.42f, 0.62f)
    drawAuroraBlob(UnifiedAuroraBlobViolet, w * 0.68f, h * 0.22f, w * 0.40f, 0.62f)
    drawAuroraBlob(UnifiedAuroraBlobTeal, w * 0.78f, h * 0.78f, w * 0.46f, 0.62f)
    drawAuroraBlob(UnifiedAuroraBlobBlue, w * 0.28f, h * 0.82f, w * 0.40f, 0.62f)
}

private fun DrawScope.drawAuroraBlob(color: Color, x: Float, y: Float, radius: Float, alpha: Float) {
    val center = Offset(x, y)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

@Composable
fun UnifiedAuroraHeroAction(
    text: String,
    loading: Boolean,
    loadingText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cliId: String? = null,
) {
    UnifiedCapsuleButton(
        onClick = onClick,
        icon = AppIconStore.Default.Refresh,
        text = text,
        loading = loading,
        enabled = !loading,
        loadingText = loadingText,
        containerColor = Color.White.copy(alpha = 0.16f),
        borderColor = Color.White.copy(alpha = 0.4f),
        iconTint = Color.White,
        textColor = Color.White,
        modifier = modifier,
        cliId = cliId,
    )
}
