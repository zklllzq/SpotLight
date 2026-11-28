package com.xmankevin.lightspot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

// 主题色体系：科技蓝（亮色 #165DFF / 暗色 #337EFF），主色背景亮 #F0F7FF / 暗 #141E38；hover 浅变体、press 深变体由组件态层叠
// surfaceContainer* 必须显式指定：未指定时 Material3 默认 token 易带紫/粉倾向，与品牌中性灰白不一致。
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF165DFF),           // 品牌色，按钮/导航/重点标签
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0F7FF),  // 主色背景色，强调区块
    onPrimaryContainer = Color(0xFF165DFF),
    secondary = Color(0xFF717182),
    onSecondary = Color.White,
    tertiary = Color(0xFF4080FF),          // 主色浅变体（hover）
    onTertiary = Color.White,
    surface = Color(0xFFF0F1F2),
    onSurface = Color(0xFF030213),
    surfaceVariant = Color(0xFFF0F1F2),
    onSurfaceVariant = Color(0xFF6B7280),
    outline = Color(0x1A000000),
    outlineVariant = Color(0xFFECECF0),
    error = Color(0xFFD4183D),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E9),
    onErrorContainer = Color(0xFF410002),
    surfaceTint = Color(0xFF165DFF),
    background = Color(0xFFF0F1F2),
    onBackground = Color(0xFF030213),
    surfaceDim = Color(0xFFDDDEE0),
    surfaceBright = Color(0xFFF0F1F2),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F1F2),
    surfaceContainer = Color(0xFFF0F1F2),
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE8E9EC),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF337EFF),           // 品牌色，深色下稍亮以保持辨识
    onPrimary = Color.White,
    primaryContainer = Color(0xFF141E38),   // 主色背景色
    onPrimaryContainer = Color(0xFF609FFF),
    secondary = Color(0xFF9CA3AF),
    onSecondary = Color(0xFF111827),
    tertiary = Color(0xFF609FFF),          // 主色浅变体（hover）
    onTertiary = Color(0xFF030712),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xFFF9FAFB),
    surfaceVariant = Color(0xFF2E2E2E),
    onSurfaceVariant = Color(0xFFD1D5DB),
    outline = Color(0xFF374151),
    outlineVariant = Color(0xFF374151),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA),
    surfaceTint = Color(0xFF337EFF),
    background = Color(0xFF1A1A1A),
    onBackground = Color(0xFFF9FAFB),
    surfaceDim = Color(0xFF1A1A1A),
    surfaceBright = Color(0xFF424242),
    surfaceContainerLowest = Color(0xFF1A1A1A),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = Color(0xFF2E2E2E),
    surfaceContainerHigh = Color(0xFF383838),
    surfaceContainerHighest = Color(0xFF424242),
)

/**
 * 半透明的入口色先铺在页面底上，得到实际看出来的不透明色。
 * 页面底和卡片底只有亮/暗两套，结果在 [LightSurfaceTone] / [DarkSurfaceTone] 里算好。
 * 跟动画走的颜色（选中过渡、长出进度）仍在用到的那一处调用。
 */
internal fun opaqueEntryFill(entry: Color, behind: Color): Color {
    val a = entry.alpha
    if (a >= 0.999f) return entry
    return Color(
        red = entry.red * a + behind.red * (1f - a),
        green = entry.green * a + behind.green * (1f - a),
        blue = entry.blue * a + behind.blue * (1f - a),
        alpha = 1f,
    )
}

/**
 * 一种明暗模式下的表面色。三份都是常量，主题只负责按当前模式提供，列表不再逐张重算。
 */
internal data class SurfaceTone(
    val contentArea: Color,
    val cardPanel: Color,
    val cardEntryFill: Color,
)

/** 亮色：内容区 #F0F1F2，卡片白。卡片底不透明，入口色就是卡片底。 */
internal val LightSurfaceTone = SurfaceTone(
    contentArea = Color(0xFFF0F1F2),
    cardPanel = Color.White,
    cardEntryFill = opaqueEntryFill(Color.White, Color(0xFFF0F1F2)),
)

/** 暗色：内容区 #1A1A1A，卡片 #2E2E2E。两层都比上一档更灰，差距从 8 拉到 20。卡片底不透明。 */
internal val DarkSurfaceTone = SurfaceTone(
    contentArea = Color(0xFF1A1A1A),
    cardPanel = Color(0xFF2E2E2E),
    cardEntryFill = opaqueEntryFill(Color(0xFF2E2E2E), Color(0xFF1A1A1A)),
)

/**
 * 页面内容区域背景色：各页面（设置及子页、首页及搜索、内容页等）的内容区背景。
 * 亮色 #F0F1F2、暗色 #1A1A1A，与卡片/面板区分开。
 */
val LocalContentAreaBackground = staticCompositionLocalOf { LightSurfaceTone.contentArea }

/**
 * 统一卡片·面板底色：UnifiedCard / UnifiedCardContainer / UnifiedPanel 的 containerColor。
 * 亮色白、暗色 #2E2E2E，比页面底 #1A1A1A 更亮一档。
 */
val LocalCardPanelBackground = staticCompositionLocalOf { LightSurfaceTone.cardPanel }

/**
 * 默认卡片长出页面时用的入口色。没单独传入底色的卡片读这份，不再现场混合。
 */
val LocalCardEntryFill = staticCompositionLocalOf { LightSurfaceTone.cardEntryFill }

/** 当前主题下的页面内容区域背景色。 */
@Composable
fun contentAreaBackground(): Color = LocalContentAreaBackground.current

/** 当前主题下的统一卡片·面板底色。 */
@Composable
fun cardPanelBackground(): Color = LocalCardPanelBackground.current

/** 当前主题下默认卡片的入口色。 */
@Composable
fun cardEntryFill(): Color = LocalCardEntryFill.current

// Figma：圆角 0.625rem ≈ 10dp，卡片 20dp
private val LightSpotShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val LightSpotTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp,
    ),
    displayMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
    ),
    displaySmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

@Composable
fun LightSpotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    statusBarColorOverride: Color? = null,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val topBarBg = if (darkTheme) Color(0xFF141E38) else Color(0xFFF0F7FF)
    val tone = if (darkTheme) DarkSurfaceTone else LightSurfaceTone
    val view = LocalView.current
    if (!view.isInEditMode && view.parent !is DialogWindowProvider) {
        SideEffect {
            val window = (view.context as Activity).window
            @Suppress("DEPRECATION")
            window.setBackgroundDrawable(ColorDrawable(tone.contentArea.toArgb()))
            val statusBarColor = statusBarColorOverride ?: topBarBg
            @Suppress("DEPRECATION")
            window.statusBarColor = statusBarColor.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = topBarBg.toArgb()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    val configuration = LocalConfiguration.current
    val uiScale = remember(configuration.smallestScreenWidthDp) {
        uiWidthDensityScale(configuration.smallestScreenWidthDp)
    }
    CompositionLocalProvider(LocalUiWidthDensityScale provides uiScale) {
        val platformDensity = LocalDensity.current
        CompositionLocalProvider(LocalPlatformUiDensity provides platformDensity) {
            ProvideUiWidthDensity {
                MaterialTheme(
                    colorScheme = colorScheme,
                    shapes = LightSpotShapes,
                    typography = LightSpotTypography,
                ) {
                    CompositionLocalProvider(
                        LocalContentAreaBackground provides tone.contentArea,
                        LocalCardPanelBackground provides tone.cardPanel,
                        LocalCardEntryFill provides tone.cardEntryFill,
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

/**
 * 播客全屏底是流动色，页内文字和控件固定走本应用暗色方案。
 * 只改组合里的配色和夜间标志，不动窗口状态栏颜色。
 */
@Composable
fun ForceLightSpotDarkContent(content: @Composable () -> Unit) {
    val base = LocalConfiguration.current
    val night = remember(base) {
        Configuration(base).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
    }
    CompositionLocalProvider(LocalConfiguration provides night) {
        MaterialTheme(
            colorScheme = DarkColorScheme,
            shapes = LightSpotShapes,
            typography = LightSpotTypography,
        ) {
            CompositionLocalProvider(
                LocalContentAreaBackground provides DarkSurfaceTone.contentArea,
                LocalCardPanelBackground provides DarkSurfaceTone.cardPanel,
                LocalCardEntryFill provides DarkSurfaceTone.cardEntryFill,
            ) {
                content()
            }
        }
    }
}
