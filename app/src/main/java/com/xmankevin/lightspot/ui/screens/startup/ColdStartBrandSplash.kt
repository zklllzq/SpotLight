package com.xmankevin.lightspot.ui.screens.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind

/** 品牌启动页交接节奏：首页（或升级页）首帧后再等几帧落定，然后整页淡出。 */
object ColdStartBrandSplashPolicy {
    const val SETTLE_FRAMES = 2
    const val FADE_OUT_MS = 320

    fun shouldAnimate(reduceMotion: Boolean): Boolean = !reduceMotion
}

private data class BrandSplashPalette(
    val backgroundStart: Color,
    val backgroundEnd: Color,
    val light: Color,
    val bar: Color,
    val fragment: Color,
    val title: Color,
    val slogan: Color,
)

private val LightPalette = BrandSplashPalette(
    backgroundStart = Color(0xFF2663EF),
    backgroundEnd = Color(0xFF1E49C2),
    light = Color.White,
    bar = Color.White,
    fragment = Color.White,
    title = Color.White,
    slogan = Color.White.copy(alpha = 0.82f),
)

private val DarkPalette = BrandSplashPalette(
    backgroundStart = Color(0xFF0A0E1A),
    backgroundEnd = Color(0xFF141E38),
    light = Color(0xFFD6E4FF),
    bar = Color(0xFFD6E4FF),
    fragment = Color(0xFF609FFF),
    title = Color(0xFFF9FAFB),
    slogan = Color(0xFFF9FAFB).copy(alpha = 0.72f),
)

private val HighlightBar = Color(0xFFFF9A16)

/** 设计稿坐标系（9:16）；横屏 / 平板按短边等比缩放并居中，吊线始终接到屏幕顶边。 */
private const val RefWidth = 576f
private const val RefHeight = 1024f
private const val TextTop = 758f

private data class FeedBar(val centerY: Float, val width: Float, val alpha: Float, val highlighted: Boolean = false)

private val FeedBars = listOf(
    FeedBar(440f, 87f, 0.72f),
    FeedBar(482f, 155f, 0.78f),
    FeedBar(524f, 145f, 1f, highlighted = true),
    FeedBar(566f, 130f, 0.68f),
    FeedBar(607f, 105f, 0.58f),
    FeedBar(649f, 100f, 0.48f),
)

/** 光锥外零散的信息碎片：x, y, 宽度。 */
private val Fragments = listOf(
    Triple(40f, 300f, 74f), Triple(26f, 312f, 82f), Triple(56f, 331f, 98f),
    Triple(58f, 347f, 40f), Triple(58f, 367f, 46f), Triple(64f, 378f, 94f),
    Triple(40f, 452f, 52f), Triple(18f, 497f, 64f), Triple(52f, 515f, 80f),
    Triple(24f, 604f, 76f), Triple(40f, 622f, 70f), Triple(78f, 648f, 76f),
    Triple(424f, 316f, 60f), Triple(470f, 333f, 50f), Triple(444f, 452f, 88f),
    Triple(452f, 471f, 90f), Triple(436f, 562f, 70f), Triple(462f, 572f, 74f),
    Triple(460f, 640f, 90f), Triple(452f, 656f, 40f), Triple(476f, 688f, 64f),
    Triple(540f, 724f, 26f),
)

/**
 * 冷启动品牌页：本页首次组合即放行系统启动层（透明图标、同色底，由系统在首帧后自行移除），
 * 本页盖住首屏数据准备，
 * [released]（首页或升级页首帧）后淡出。画面元素取自启动器图标：蓝底、吊灯、光锥、被照亮的那条资讯。
 */
@Composable
fun ColdStartBrandSplash(
    released: Boolean,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    onFirstComposition: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        onFirstComposition()
    }
    LaunchedEffect(released, reduceMotion) {
        if (!released) return@LaunchedEffect
        if (!ColdStartBrandSplashPolicy.shouldAnimate(reduceMotion)) {
            onFinished()
            return@LaunchedEffect
        }
        repeat(ColdStartBrandSplashPolicy.SETTLE_FRAMES) { withFrameNanos { } }
        alpha.animateTo(
            0f,
            tween(ColdStartBrandSplashPolicy.FADE_OUT_MS, easing = FastOutSlowInEasing),
        )
        onFinished()
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(Brush.linearGradient(listOf(palette.backgroundStart, palette.backgroundEnd)))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = ColdStartAccessibilityPolicy.BRAND_CONTENT_DESCRIPTION
            },
    ) {
        val unitWidth = min(maxWidth, maxHeight * (RefWidth / RefHeight))
        val unitHeight = unitWidth * (RefHeight / RefWidth)
        val sceneTop = (maxHeight - unitHeight) / 2
        Canvas(Modifier.fillMaxSize()) {
            val scale = unitWidth.toPx() / RefWidth
            drawBrandScene(
                palette = palette,
                scale = scale,
                originX = (size.width - unitWidth.toPx()) / 2,
                originY = sceneTop.toPx(),
            )
        }
        val density = LocalDensity.current
        fun ref(value: Float): Dp = unitWidth * (value / RefWidth)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sceneTop + ref(TextTop)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DisplayText(
                text = stringResource(R.string.brand_splash_title),
                kind = DisplayTextKind.Title,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = with(density) { ref(62f).toSp() },
                    lineHeight = with(density) { ref(76f).toSp() },
                    letterSpacing = with(density) { ref(4f).toSp() },
                ),
                color = palette.title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Spacer(Modifier.height(ref(22f)))
            DisplayText(
                text = stringResource(R.string.brand_splash_slogan),
                kind = DisplayTextKind.Subtitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = with(density) { ref(20f).toSp() },
                    lineHeight = with(density) { ref(28f).toSp() },
                    letterSpacing = with(density) { ref(1.5f).toSp() },
                ),
                color = palette.slogan,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private fun DrawScope.drawBrandScene(
    palette: BrandSplashPalette,
    scale: Float,
    originX: Float,
    originY: Float,
) {
    fun x(v: Float) = originX + v * scale
    fun y(v: Float) = originY + v * scale
    fun d(v: Float) = v * scale
    val cx = x(288f)

    Fragments.forEach { (fx, fy, fw) ->
        drawRoundRect(
            color = palette.fragment.copy(alpha = 0.12f),
            topLeft = Offset(x(fx), y(fy)),
            size = Size(d(fw), d(4f)),
            cornerRadius = CornerRadius(d(2f)),
        )
    }

    drawLine(
        color = palette.light.copy(alpha = 0.92f),
        start = Offset(cx, 0f),
        end = Offset(cx, y(258f)),
        strokeWidth = maxOf(1f, d(2f)),
    )

    val coneTop = y(312f)
    val coneBottom = y(700f)
    val cone = Path().apply {
        moveTo(cx - d(34f), coneTop)
        lineTo(cx + d(34f), coneTop)
        lineTo(cx + d(152f), coneBottom)
        lineTo(cx - d(152f), coneBottom)
        close()
    }
    drawPath(
        path = cone,
        brush = Brush.verticalGradient(
            0f to palette.light.copy(alpha = 0.46f),
            0.55f to palette.light.copy(alpha = 0.14f),
            1f to Color.Transparent,
            startY = coneTop,
            endY = coneBottom,
        ),
    )

    val haloCenter = Offset(cx, y(318f))
    drawCircle(
        brush = Brush.radialGradient(
            0f to palette.light.copy(alpha = 0.62f),
            0.45f to palette.light.copy(alpha = 0.22f),
            1f to Color.Transparent,
            center = haloCenter,
            radius = d(124f),
        ),
        radius = d(124f),
        center = haloCenter,
    )

    val shade = Path().apply {
        moveTo(cx - d(13f), y(256f))
        lineTo(cx + d(13f), y(256f))
        cubicTo(cx + d(18f), y(276f), cx + d(34f), y(294f), cx + d(36f), y(312f))
        lineTo(cx - d(36f), y(312f))
        cubicTo(cx - d(34f), y(294f), cx - d(18f), y(276f), cx - d(13f), y(256f))
        close()
    }
    drawPath(path = shade, color = palette.light)
    drawOval(
        color = palette.light,
        topLeft = Offset(cx - d(36f), y(306f)),
        size = Size(d(72f), d(12f)),
    )

    val barLeft = x(206f)
    val barThickness = d(12f)
    FeedBars.forEach { bar ->
        val top = y(bar.centerY) - barThickness / 2
        if (bar.highlighted) {
            val glow = d(9f)
            drawRoundRect(
                color = HighlightBar.copy(alpha = 0.28f),
                topLeft = Offset(barLeft + d(9f) - glow, top - glow),
                size = Size(d(bar.width) + glow * 2, barThickness + glow * 2),
                cornerRadius = CornerRadius(barThickness / 2 + glow),
            )
        }
        drawRoundRect(
            color = if (bar.highlighted) HighlightBar else palette.bar.copy(alpha = bar.alpha),
            topLeft = Offset(if (bar.highlighted) barLeft + d(9f) else barLeft, top),
            size = Size(d(bar.width), barThickness),
            cornerRadius = CornerRadius(barThickness / 2),
        )
    }
}
