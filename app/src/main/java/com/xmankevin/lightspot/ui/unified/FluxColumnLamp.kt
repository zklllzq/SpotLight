package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlin.math.PI
import kotlin.math.cos

/** 只在可见的加载页启动动画。帧进度在绘制阶段读取，不重组阅读面或文案。 */
@Composable
internal fun FluxDocumentLamp(illustration: UnifiedEmptyIllustration, animate: Boolean) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val phase = if (animate && illustration == UnifiedEmptyIllustration.Loading) {
        rememberInfiniteTransition(label = "documentLamp").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4 * UnifiedContentFadeDurationMs, easing = LinearEasing)),
            label = "readingLine",
        )
    } else null
    Canvas(Modifier.size(160.dp)) {
        // 以同一画布坐标画灯和纸张，小屏和不同像素密度下横线都留在纸内。
        val scale = size.minDimension / 360f
        if (scale <= 0f) return@Canvas
        withTransform({
            translate((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
            scale(scale, scale, Offset.Zero)
        }) {
            drawColumnLamp(FluxLampKind.Home, dark, 360f, 360f, phase?.value, illustration)
        }
    }
}

enum class FluxLampKind {
    Home,
    Podcast,
    Shelf,
}

/**
 * 右栏空着时的灯。不铺底色，没有常驻动画。吊线、灯罩、光锥和冷启动品牌页是同一套画法。
 */
@Composable
fun FluxColumnLamp(
    kind: FluxLampKind,
    modifier: Modifier = Modifier,
) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    // 亮色页是浅底，不能再用暗色那套白灯，否则灯和横条都会消失。
    val title: String
    val subtitle: String
    when (kind) {
        FluxLampKind.Home -> {
            title = "聚光"
            subtitle = "只照亮在意的"
        }
        FluxLampKind.Podcast -> {
            title = "听见"
            subtitle = "只留住想听的"
        }
        FluxLampKind.Shelf -> {
            title = "书房"
            subtitle = "只安放要紧的"
        }
    }
    Box(
        modifier
            .fillMaxSize()
            // 空页本身要接住点击。三个栏目叠在同一块区域，空页不接的话会落到下面那个栏目的子栏上。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(width = 280.dp, height = 300.dp)) {
                drawColumnLamp(kind, dark, size.width, size.height)
            }
            DisplayText(
                text = title,
                kind = DisplayTextKind.Title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DisplayText(
                text = subtitle,
                kind = DisplayTextKind.Subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private val LampWarm = Color(0xFFFF9A16)

/** 光锥里的图形。线重对齐品牌页，不画图标。 */
private fun DrawScope.drawColumnLamp(
    kind: FluxLampKind,
    dark: Boolean,
    canvasWidth: Float,
    canvasHeight: Float,
    phase: Float? = null,
    illustration: UnifiedEmptyIllustration? = null,
) {
    val beam = if (dark) Color(0xFFD6E4FF) else Color(0xFF2663EF)
    val ink = if (dark) Color(0xFFD6E4FF) else Color(0xFF1E4BB5)
    val cx = canvasWidth / 2f
    drawLine(beam.copy(alpha = 0.7f), Offset(cx, 0f), Offset(cx, canvasHeight * 0.28f), 2f)
    val shadeTop = canvasHeight * 0.22f
    val coneTop = canvasHeight * 0.36f
    drawPath(Path().apply {
        moveTo(cx - 18f, shadeTop)
        lineTo(cx + 18f, shadeTop)
        lineTo(cx + 28f, coneTop)
        lineTo(cx - 28f, coneTop)
        close()
    }, beam.copy(alpha = 0.92f))
    val cone = Path().apply {
        moveTo(cx - 24f, coneTop)
        lineTo(cx + 24f, coneTop)
        lineTo(cx + canvasWidth * 0.42f, canvasHeight * 0.92f)
        lineTo(cx - canvasWidth * 0.42f, canvasHeight * 0.92f)
        close()
    }
    drawPath(
        cone,
        Brush.verticalGradient(
            0f to beam.copy(alpha = if (dark) 0.40f else 0.22f),
            0.6f to beam.copy(alpha = if (dark) 0.10f else 0.08f),
            1f to Color.Transparent,
            startY = coneTop,
            endY = canvasHeight,
        ),
        alpha = phase?.let { 0.82f - 0.18f * cos(2 * PI * it).toFloat() } ?: 1f,
    )
    when (kind) {
        FluxLampKind.Home -> drawReading(cx, canvasWidth, canvasHeight, ink, phase, illustration)
        FluxLampKind.Podcast -> drawVoice(cx, canvasWidth, canvasHeight, ink)
        FluxLampKind.Shelf -> drawPages(cx, canvasWidth, canvasHeight, ink)
    }
}

/** 一页纸。外形是页面，里面才是被照亮的那一行。 */
private fun DrawScope.drawReading(
    cx: Float, width: Float, height: Float, ink: Color, phase: Float?, illustration: UnifiedEmptyIllustration?,
) {
    val pageW = width * 0.42f
    val pageH = height * 0.34f
    val left = cx - pageW / 2f
    val top = height * 0.48f
    drawRoundRect(ink.copy(alpha = 0.10f), Offset(left, top), Size(pageW, pageH), CornerRadius(14f))
    drawRoundRect(
        ink.copy(alpha = 0.9f),
        Offset(left, top),
        Size(pageW, pageH),
        CornerRadius(14f),
        style = Stroke(width = 2.4f),
    )
    if (illustration == UnifiedEmptyIllustration.Failed) {
        drawLine(LampWarm, Offset(cx, top + pageH * 0.26f), Offset(cx, top + pageH * 0.56f), 7f, StrokeCap.Round)
        drawCircle(LampWarm, 4f, Offset(cx, top + pageH * 0.72f))
        return
    }
    if (illustration == UnifiedEmptyIllustration.Empty) return
    val inset = 16f
    val inner = pageW - inset * 2f
    val lines = floatArrayOf(0.62f, 1f, 0.92f, 0.78f)
    lines.forEachIndexed { index, fraction ->
        val lit = if (phase == null) {
            if (index == 0) 1f else 0f
        } else {
            val distance = kotlin.math.abs(phase * lines.size - index)
            1f - minOf(distance, lines.size - distance).coerceIn(0f, 1f)
        }
        drawRoundRect(
            color = androidx.compose.ui.graphics.lerp(ink.copy(alpha = 0.55f), LampWarm, lit),
            topLeft = Offset(left + inset, top + 22f + index * 16f),
            size = Size(inner * fraction, 4f + lit * 2f),
            cornerRadius = CornerRadius(3f),
        )
    }
}

/** 一副耳机：头梁从左耳罩顶连到右耳罩顶，耳罩是竖的圆角块。 */
private fun DrawScope.drawVoice(cx: Float, width: Float, height: Float, ink: Color) {
    val cupW = width * 0.11f
    val cupH = height * 0.16f
    val gap = width * 0.10f
    val top = height * 0.58f
    val leftX = cx - gap - cupW
    val rightX = cx + gap
    val arch = Path().apply {
        moveTo(leftX + cupW / 2f, top + 4f)
        quadraticTo(cx, height * 0.40f, rightX + cupW / 2f, top + 4f)
    }
    drawPath(arch, ink.copy(alpha = 0.92f), style = Stroke(width = 7f, cap = StrokeCap.Round))
    fun cup(x: Float, warm: Boolean) {
        drawRoundRect(ink.copy(alpha = 0.10f), Offset(x, top), Size(cupW, cupH), CornerRadius(cupW / 2f))
        drawRoundRect(
            if (warm) LampWarm else ink.copy(alpha = 0.92f),
            Offset(x, top),
            Size(cupW, cupH),
            CornerRadius(cupW / 2f),
            style = Stroke(width = if (warm) 4.5f else 3.5f),
        )
        drawRoundRect(
            if (warm) LampWarm.copy(alpha = 0.85f) else ink.copy(alpha = 0.35f),
            Offset(x + cupW * 0.22f, top + cupH * 0.22f),
            Size(cupW * 0.56f, cupH * 0.56f),
            CornerRadius(cupW * 0.28f),
        )
    }
    cup(leftX, warm = false)
    cup(rightX, warm = true)
}

/** 书房：书立在架上，高低不同，其中一本被照亮。 */
private fun DrawScope.drawPages(cx: Float, width: Float, height: Float, ink: Color) {
    val shelfY = height * 0.78f
    val shelfW = width * 0.62f
    val shelfLeft = cx - shelfW / 2f
    drawRoundRect(
        ink.copy(alpha = 0.9f),
        Offset(shelfLeft, shelfY),
        Size(shelfW, 5f),
        CornerRadius(2.5f),
    )
    val books = listOf(
        0.62f to false,
        0.84f to false,
        1f to true,
        0.74f to false,
        0.56f to false,
    )
    val bookW = shelfW / (books.size * 1.55f)
    val gap = bookW * 0.45f
    val maxH = height * 0.26f
    var x = shelfLeft + gap
    books.forEach { (scale, warm) ->
        val h = maxH * scale
        val top = shelfY - h
        drawRoundRect(
            color = if (warm) LampWarm.copy(alpha = 0.22f) else ink.copy(alpha = 0.10f),
            topLeft = Offset(x, top),
            size = Size(bookW, h),
            cornerRadius = CornerRadius(3f, 3f),
        )
        drawRoundRect(
            color = if (warm) LampWarm else ink.copy(alpha = 0.9f),
            topLeft = Offset(x, top),
            size = Size(bookW, h),
            cornerRadius = CornerRadius(3f, 3f),
            style = Stroke(width = if (warm) 3f else 2.2f),
        )
        x += bookW + gap
    }
}
