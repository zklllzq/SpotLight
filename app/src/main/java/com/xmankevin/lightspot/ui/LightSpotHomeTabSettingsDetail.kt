package com.xmankevin.lightspot.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import com.xmankevin.lightspot.ui.adaptive.settingsL2PageKey
import com.xmankevin.lightspot.ui.article.rememberArticleSessionViewModel
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.core.motion.childPaneEntersFromBelow
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.podcast.PlaybackState
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneAnimatedContent
import com.xmankevin.lightspot.ui.adaptive.ChildPaneScrollStates
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.LandscapeChildPaneStackAnimatedOverlay
import com.xmankevin.lightspot.ui.adaptive.PaneNavDirection
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.adaptive.clearWithSideEffects
import com.xmankevin.lightspot.ui.unified.LocalFluxColumnTraveling
import com.xmankevin.lightspot.ui.adaptive.SettingsL2PageStore
import com.xmankevin.lightspot.ui.adaptive.rememberLandscapeSettingsL2Callbacks
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.PodcastViewModel
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.EntryAnchorStore
import com.xmankevin.lightspot.ui.unified.FluxColumnLamp
import com.xmankevin.lightspot.ui.unified.FluxLampKind
import com.xmankevin.lightspot.ui.unified.fluxCovered
import kotlinx.coroutines.CoroutineScope

/**
 * 横屏设置右栏的内容：空页灯、子页换页（按入口上下进出）和上面那一层子栈。
 * 外面的栏目位移、渐隐和播客全页仍归 [LightSpotHomeTabPagerLayers]。
 */
@Composable
internal fun LandscapeSettingsDetailContent(
    activeSubPage: String?,
    openSubPage: String?,
    settingsTabSelected: Boolean,
    setOpenSubPage: (String?) -> Unit,
    viewModel: HomeViewModel,
    podcastViewModel: PodcastViewModel,
    playbackState: PlaybackState,
    podcastEntries: List<PodcastEntry>,
    settingsChildStack: ChildPaneStackState,
    settingsChildPaneScrollStates: ChildPaneScrollStates,
    settingsL2Pages: SettingsL2PageStore,
    /** 设置栏目打开的播客全页正盖着右栏。 */
    podcastCoversSettings: Boolean,
    context: Context,
    scope: CoroutineScope,
    isDark: Boolean,
    onExpandPodcastFullScreen: (PodcastEntry, List<PodcastEntry>) -> Unit,
    playPodcastWithProgress: (
        PodcastEntry,
        java.io.File,
        String?,
        android.net.Uri?,
        String?,
        Long,
        List<PodcastEntry>?,
    ) -> Unit,
) {
    // ai_search_result 与 inference_tasks 共用同一外层内容键（避免外层重复淡切）。
    // STOP_2 S4：设置 L2 子页改为 Push/Pop 横向 slide，与竖屏 L2 进入动画对齐。
    val settingsSubPageTarget = settingsL2PageKey(activeSubPage)
    val settingsSwitch = remember { SettingsPaneSwitchStore() }
    val settingsSubPageDirection = remember(settingsSubPageTarget) {
        settingsSwitch.direction(settingsSubPageTarget)
    }
    val settingsNavVm: AppShellNavigationViewModel = viewModel()
    val settingsReturnToSubPage: (String?) -> Unit = remember(settingsNavVm) {
        { settingsNavVm.returnToSubPage(it) }
    }
    val landscapeL2Callbacks = rememberLandscapeSettingsL2Callbacks(
        setOpenSubPage = setOpenSubPage,
        returnToSubPage = settingsReturnToSubPage,
        viewModel = viewModel,
        settingsChildStack = settingsChildStack,
        isDark = isDark,
        podcastEntries = podcastEntries,
        onExpandPodcastFullScreen = onExpandPodcastFullScreen,
    )
    val settingsPodcastCover =
        podcastCoversSettings && settingsSubPageTarget != null
    val overlayRoute = settingsChildStack.overlayRouteOrNull()
    // 子栏（L3 及更深）归属压上去时所在的子页，画在那一页里。父栏换入口时整页连同子栏按入口上下离场，
    // 离场播完后清栈，再回原子页显示子页本身。关闭子栏时归属保留到收回动画播完。
    val stackOwnerLatch = remember { mutableStateOf<String?>(null) }
    val stackOwner = resolveSettingsChildStackOwner(
        latched = stackOwnerLatch.value,
        target = settingsSubPageTarget,
        overlayOpen = overlayRoute != null,
    )
    SideEffect { stackOwnerLatch.value = stackOwner }
    // 空页面也是父级：常驻在子页下面，上面压着子页 / 子栏时同样缩小压暗，跟手返回时按进度退回。
    val settingsLampDepth = (if (settingsSubPageTarget != null) 1 else 0) +
        (if (overlayRoute != null) 1 else 0) +
        (if (podcastCoversSettings) 1 else 0)
    FluxColumnLamp(
        FluxLampKind.Shelf,
        modifier = Modifier
            .fluxCovered(covered = settingsLampDepth > 0, pad = true, depth = settingsLampDepth.coerceAtLeast(1))
            .background(MaterialTheme.colorScheme.background),
    )
    val currentTarget by rememberUpdatedState(settingsSubPageTarget)
    val stackArticleSession = rememberArticleSessionViewModel()
    // 换走后归属页还没离场完就又点回来：回来显示子页本身，子栏就地收回。
    val stackReleasePending = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(settingsSubPageTarget) {
        val owner = stackOwnerLatch.value
        val pending = stackReleasePending.value
        when {
            owner != null && settingsSubPageTarget != owner && settingsChildStack.overlayRouteOrNull() != null ->
                stackReleasePending.value = owner
            pending != null && pending == settingsSubPageTarget -> {
                stackReleasePending.value = null
                if (settingsChildStack.overlayRouteOrNull() != null) {
                    settingsChildStack.clearWithSideEffects(viewModel, stackArticleSession)
                }
            }
            else -> stackReleasePending.value = null
        }
    }
    val childStackOverlay: @Composable (Boolean) -> Unit = { backHandling ->
        LandscapeChildPaneStackAnimatedOverlay(
            visible = overlayRoute != null,
            stack = settingsChildStack,
            viewModel = viewModel,
            podcastViewModel = podcastViewModel,
            playbackState = playbackState,
            podcastEntries = podcastEntries,
            context = context,
            scope = scope,
            isDark = isDark,
            articlePresentationTab = ArticlePresentationTab.SETTINGS,
            childPaneScrollStates = settingsChildPaneScrollStates,
            backHandlingEnabled = backHandling,
            onOpenAiSearchFromHome = {
                setOpenSubPage("ai_search_result")
            },
            playPodcastWithProgress = playPodcastWithProgress,
            onExpandPodcastFullScreen = onExpandPodcastFullScreen,
            label = "settingsLandscapeChildOverlay",
        )
    }
    Box(Modifier.fluxCovered(covered = settingsPodcastCover, pad = true)) {
        AdaptivePaneAnimatedContent(
            targetState = settingsSubPageTarget,
            direction = settingsSubPageDirection,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (settingsSwitch.contentToContent) {
                        Modifier.background(
                            contentAreaBackground(),
                        )
                    } else {
                        Modifier
                    },
                ),
            label = "settingsSubPageTransition",
            backEnabled = settingsTabSelected &&
                overlayRoute == null &&
                openSubPage != "ai_search_result",
            onBackCommit = { setOpenSubPage(null) },
            replaceTravels = true,
            entersFromBelow = { settingsSwitch.entersFromBelow },
            anchorKeyOf = { it as? String },
        ) { subPage ->
            if (subPage is String) {
                val ownsStack = subPage == stackOwner
                val leaving = subPage != settingsSubPageTarget
                // 离场页在换页位移里，HDR 表面同样不挂（与换栏横移同一口径）。
                CompositionLocalProvider(
                    LocalFluxColumnTraveling provides (LocalFluxColumnTraveling.current || leaving),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .fluxCovered(covered = ownsStack && overlayRoute != null, pad = true),
                        ) {
                            settingsL2Pages.page(subPage)(landscapeL2Callbacks, activeSubPage, isDark)
                        }
                        if (ownsStack) {
                            childStackOverlay(settingsTabSelected && !leaving)
                            DisposableEffect(Unit) {
                                onDispose {
                                    if (currentTarget != subPage && settingsChildStack.overlayRouteOrNull() != null) {
                                        settingsChildStack.clearWithSideEffects(viewModel, stackArticleSession)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize())
            }
        }
        // 没有子页可归属（如恢复时只剩子栈）：照旧叠在整栏上面。
        if (stackOwner == null && overlayRoute != null) {
            childStackOverlay(settingsTabSelected)
        }
    }
}

/**
 * 横屏设置子栏归属的子页：子栏开着时锁定在压上去那一页；关着时只在仍停在那一页时保留（收回动画播完），
 * 换到别的子页即清空，下次在哪页压上去就归哪页。
 */
internal fun resolveSettingsChildStackOwner(
    latched: String?,
    target: String?,
    overlayOpen: Boolean,
): String? = when {
    overlayOpen -> latched ?: target
    latched != null && latched == target -> latched
    else -> null
}

/**
 * 横屏设置右栏换子页：记住上一页，按两页入口的上下位置决定新页从上还是从下进。
 * 只在目标子页变化时更新，那一帧本来就会重组，所以用普通字段，不在组合里写状态。
 */
@Stable
internal class SettingsPaneSwitchStore {
    private var previous: String? = null

    /** 一样高或拿不到位置时从下方进入。 */
    var entersFromBelow = true
        private set

    /** 子页换子页（不是从空页进入或退回空页）。 */
    var contentToContent = false
        private set

    fun direction(target: String?): PaneNavDirection {
        val prev = previous
        previous = target
        contentToContent = prev != null && target != null
        if (prev != null && target != null) {
            val prevY = EntryAnchorStore.centerY(prev)
            val nextY = EntryAnchorStore.centerY(target)
            if (prevY != null && nextY != null) entersFromBelow = childPaneEntersFromBelow(prevY, nextY)
        }
        return when {
            target == null -> PaneNavDirection.Pop
            prev == null -> PaneNavDirection.Push
            else -> PaneNavDirection.Replace
        }
    }
}
