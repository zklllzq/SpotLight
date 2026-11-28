package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
/**
 * 标签密集页 / 统一面板 / 分页横滑：首帧组合成本过高时，页面进入、面板开合、Pager 过渡动画会被挤掉。
 *
 * 本 Local 为 **true** 时：跳过标签色 tween、trailing AnimatedContent、FlowRow 首次
 * [Modifier.animateContentSize]——**不**关 Haze / Backdrop，**不**拆按压 OuterTransform。
 * 由 [ProvideDenseTagAppearMotionHold] 在首帧置 true，随后一帧恢复。
 *
 * 禁止再走「转场期 displayOnly / 轻量实色，settle 后再恢复玻璃」：标签一旦组合必须是完整可交互 chrome。
 * 关注主题进场：点击后在源矩形处组合完整页面（含玻璃标签），组合完立刻长出。
 * 禁止空壳换树、禁止动画中途挂重树、禁止设置页空闲预热（用户不是天天进该页）。
 * 面板开合：正文随面板第一帧组合（拉起前已知最终高度，一次升到位）；禁止占位后在拉起途中再挂正文。不得降外观。
 */
val LocalDenseTagAppearMotionHold = compositionLocalOf { false }

/** 标签密集 [UnifiedHorizontalPager]：只组合当前页，禁止邻页预组 N 个可交互 Tag。 */
const val DenseTagPagerBeyondViewportPageCount: Int = 0

/**
 * 标签分页跟高时上下裁切的余量：容下 Large 标签 2dp 投影（首末行不被切）。
 * 须小于下方指示器 12dp 上间距，横滑时较高页的下一行不会压到圆点。
 */
val DenseTagPagerShadowClipOverflow: Dp = 8.dp

internal fun shouldComposeTagChipMenu(isLongPressed: Boolean): Boolean = isLongPressed

internal fun denseTagFlowRowShouldAnimateContentSize(
    appearMotionHold: Boolean,
    paged: Boolean,
): Boolean = !appearMotionHold && !paged

internal fun skipDenseTagColorAndSizeMotion(
    homeFeedSkipInitial: Boolean,
    denseTagAppearHold: Boolean,
): Boolean = homeFeedSkipInitial || denseTagAppearHold

@Composable
fun ProvideDenseTagAppearMotionHold(content: @Composable () -> Unit) {
    var hold by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { hold = false }
    CompositionLocalProvider(LocalDenseTagAppearMotionHold provides hold) {
        content()
    }
}

/**
 * 标签密集设置子页进场：点击后先在源矩形处（alpha=0）组合完整 chrome，首帧组合结束后立刻按方案稿 `.a-lay`
 * 从被点的那一行长出来；关页缩回那一行。禁止空壳页、禁止长出中途再挂重树、禁止设置页空闲预热。
 *
 * [skipEnter]：旋转重挂等已在屏上时跳过进场，避免闪空。[onBack] 非空时登记为跟手返回的栈顶。
 */
@Composable
fun DenseTagSubPageSlide(
    visible: Boolean,
    skipEnter: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    anchorIdentity: Any? = null,
    fallbackAnchorKey: String? = null,
    content: @Composable () -> Unit,
) {
    FluxGrowPage(
        visible = visible,
        modifier = modifier,
        skipEnter = skipEnter,
        onBack = onBack,
        // 与其它设置子页同一套：盖在设置栏目上，外壳缩小压暗时按本页实际占的那块画四周底色。
        revealsCoveredParent = true,
        anchorIdentity = anchorIdentity,
        fallbackAnchorKey = fallbackAnchorKey,
        content = content,
    )
}

/** 密集标签项：始终 ElevateHost（与按钮同源抬层）。禁止转场期拆掉。 */
@Composable
fun DenseTagItemHost(content: @Composable () -> Unit) {
    UnifiedInteractiveChromeElevateHost { content() }
}

/** 单页 FlowRow：首帧瞬时定高；settle 后才对增删做内容高度形变。分页页禁止 animateContentSize（与横滑抢帧）。 */
@Composable
fun Modifier.denseTagFlowContentSize(paged: Boolean): Modifier {
    val hold = LocalDenseTagAppearMotionHold.current
    if (!denseTagFlowRowShouldAnimateContentSize(appearMotionHold = hold, paged = paged)) {
        return this
    }
    return this.animateContentSize(
        animationSpec = tween(TagFlowContentSizeAnimMs, easing = FastOutSlowInEasing),
    )
}
