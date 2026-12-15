package com.xmankevin.lightspot.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.unified.columnSwitchSpec
import com.xmankevin.lightspot.ui.unified.fluxPadParentTravel
import com.xmankevin.lightspot.ui.unified.fluxPadRightFade
import com.xmankevin.lightspot.ui.unified.rememberFluxPaneFade
import com.xmankevin.lightspot.ui.unified.rememberFluxTabFade
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 三个栏目的换栏状态（方案稿 `.a-pg`）：位移跳几栏、谁在离场、各栏位移进度；
 * 资讯与设置两栏另带父栏淡入淡出、右栏淡入淡出与「右栏只剩灯」标记。
 */
@Stable
internal class HomeTabColumnsStore(
    val span: MutableFloatState,
    val leaving: MutableIntState,
    val home: State<Float>,
    val podcast: State<Float>,
    val settings: State<Float>,
    val homeRightEmpty: MutableState<Boolean>,
    val settingsRightEmpty: MutableState<Boolean>,
    val homeTabFade: Animatable<Float, AnimationVector1D>,
    val settingsTabFade: Animatable<Float, AnimationVector1D>,
    val homeRightFade: Animatable<Float, AnimationVector1D>,
    val settingsRightFade: Animatable<Float, AnimationVector1D>,
    private val selected: State<Int>,
) {
    fun shown(tab: Int): Boolean = selected.value == tab || leaving.intValue == tab

    /** 刚换走的栏目在父栏或右栏还没淡完时继续绘制。 */
    fun leavingVisible(tab: Int): Boolean =
        leaving.intValue == tab && selected.value != tab && (tabFade(tab).value > 0f || rightFade(tab).value > 0f)

    fun isSelected(tab: Int): Boolean = selected.value == tab
    fun offset(tab: Int): Float = if (tab == 0) home.value else settings.value
    fun tabFade(tab: Int) = if (tab == 0) homeTabFade else settingsTabFade
    fun rightFade(tab: Int) = if (tab == 0) homeRightFade else settingsRightFade
    fun rightEmpty(tab: Int) = if (tab == 0) homeRightEmpty else settingsRightEmpty
}

/** 双栏父栏：换栏上下位移。伸进左栏带的列表、筛选行、顶板随栏一起走。 */
@Composable
internal fun Modifier.homeTabPadParent(columns: HomeTabColumnsStore, tab: Int): Modifier =
    fluxPadParentTravel(
            columns.offset(tab),
            span = columns.span.floatValue,
            shown = columns.shown(tab),
            fade = columns.tabFade(tab),
            underNavigationRail = LocalListExtendsUnderNavigationRail.current,
        )

/**
 * 换栏还没停稳：位移没精确回到 0，或淡入淡出没走完。换栏曲线带回弹，按阈值判会在冲过 0 点时短暂判成停稳；
 * 淡变期间栏目画进离屏缓冲，独立表面的位置跟着错。HDR 表面只在停稳后挂（[LocalFluxColumnTraveling]）。
 * 三个栏目的父栏、右栏都走这一个判断（父栏配父栏淡变，右栏配右栏淡变）。
 */
internal fun isFluxColumnTraveling(offset: Float, fade: Float): Boolean = offset != 0f || fade < 1f

/** [isFluxColumnTraveling] 的组合期版本：只在真假翻转时通知，不逐帧重组。 */
@Composable
internal fun rememberFluxColumnTraveling(offset: () -> Float, fade: () -> Float): Boolean {
    val offsetLatest = rememberUpdatedState(offset)
    val fadeLatest = rememberUpdatedState(fade)
    val traveling by remember {
        derivedStateOf { isFluxColumnTraveling(offsetLatest.value(), fadeLatest.value()) }
    }
    return traveling
}

/** 双栏右栏内容的淡入淡出。上下位移由外层 [fluxPadChildTravel] 负责。 */
internal fun Modifier.homeTabPadChild(columns: HomeTabColumnsStore, tab: Int): Modifier =
    fluxPadRightFade(columns.rightFade(tab))

@Composable
internal fun rememberHomeTabColumns(selectedTab: Int): HomeTabColumnsStore {
    val span = remember { mutableFloatStateOf(1f) }
    val leaving = remember { mutableIntStateOf(selectedTab) }
    val seen = remember { mutableIntStateOf(selectedTab) }
    if (selectedTab != seen.intValue) {
        span.floatValue = kotlin.math.abs(selectedTab - seen.intValue).toFloat().coerceAtLeast(1f)
        leaving.intValue = seen.intValue
        seen.intValue = selectedTab
    }
    val home = animateFloatAsState(
        targetValue = (0 - selectedTab).toFloat(),
        animationSpec = columnSwitchSpec(selectedTab == 0 || leaving.intValue == 0),
        label = "tabHomeOffset",
    )
    val podcast = animateFloatAsState(
        targetValue = (1 - selectedTab).toFloat(),
        animationSpec = columnSwitchSpec(selectedTab == 1 || leaving.intValue == 1),
        label = "tabPodcastOffset",
    )
    val settings = animateFloatAsState(
        targetValue = (2 - selectedTab).toFloat(),
        animationSpec = columnSwitchSpec(selectedTab == 2 || leaving.intValue == 2),
        label = "tabSettingsOffset",
    )
    val homeRightEmpty = remember { mutableStateOf(true) }
    val settingsRightEmpty = remember { mutableStateOf(true) }
    val homeRightFade = rememberFluxPaneFade(selectedTab == 0, homeRightEmpty)
    val settingsRightFade = rememberFluxPaneFade(selectedTab == 2, settingsRightEmpty)
    val homeTabFade = rememberFluxTabFade(selectedTab == 0)
    val settingsTabFade = rememberFluxTabFade(selectedTab == 2)
    val selected = rememberUpdatedState(selectedTab)
    return remember {
        HomeTabColumnsStore(
            span, leaving, home, podcast, settings, homeRightEmpty, settingsRightEmpty,
            homeTabFade, settingsTabFade, homeRightFade, settingsRightFade, selected,
        )
    }
}
