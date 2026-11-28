package com.xmankevin.lightspot.ui.screens.home

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.extendListViewportUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.listUnderNavigationRailStartPadding
import com.xmankevin.lightspot.ui.unified.fade.clipVerticalAllowHorizontalOverflow

/**
 * 首页主列表：从 [HomeScreen] 抽出以稳定列表子树的组合边界（与顶栏/搜索状态解耦）。
 *
 * 资讯↔搜索走同一 LazyColumn：[homeFeedCardLazyKey] + [animateItem] placement；
 * 竖向裁切由 [clipVerticalAllowHorizontalOverflow] 负责。禁止再跟
 * `searchState.isSearchMode` 换 [listIdentity] 整表重建。
 *
 * 搜索框获焦时 [followImeBottomInset]：IME 底 inset 跟手，chrome 底留白不得被
 * navigationBars 掉 0 抽走。
 */
@Composable
fun HomeFeedLazySection(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    userScrollEnabled: Boolean,
    clip: Boolean = false,
    listIdentity: Any = Unit,
    followImeBottomInset: Boolean = false,
    onScrollInProgress: ((Boolean) -> Unit)? = null,
    evidenceLineChains: List<com.xmankevin.lightspot.ui.unified.EvidenceChainLineRegistration> = emptyList(),
    content: LazyListScope.() -> Unit,
) {
    val scrollCb = rememberUpdatedState(onScrollInProgress)
    LaunchedEffect(listState) {
        if (scrollCb.value == null) return@LaunchedEffect
        var pointerDown = false
        launch {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        pointerDown = true
                        scrollCb.value?.invoke(true)
                    }
                    is DragInteraction.Stop, is DragInteraction.Cancel -> {
                        pointerDown = false
                        scrollCb.value?.invoke(listState.isScrollInProgress)
                    }
                }
            }
        }
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { inProgress ->
                scrollCb.value?.invoke(inProgress || pointerDown)
            }
    }
    val underRail = LocalListExtendsUnderNavigationRail.current
    val layoutDirection = LocalLayoutDirection.current
    val railStartPad = listUnderNavigationRailStartPadding(underRail)
    val currentChromeBottom = contentPadding.calculateBottomPadding()
    var frozenChromeBottom by remember { mutableStateOf<Dp?>(null) }
    val chromeBottom = HomeSearchImeInsetPolicy.chromeBottomWhileIme(
        following = followImeBottomInset,
        current = currentChromeBottom,
        frozen = frozenChromeBottom,
    )
    SideEffect {
        frozenChromeBottom = if (followImeBottomInset) chromeBottom else null
    }
    val paddedContent = PaddingValues(
        start = contentPadding.calculateStartPadding(layoutDirection) + railStartPad,
        top = contentPadding.calculateTopPadding(),
        end = contentPadding.calculateEndPadding(layoutDirection),
        bottom = chromeBottom,
    )
    val entryListId = com.xmankevin.lightspot.ui.unified.LocalEntryListId.current
    com.xmankevin.lightspot.ui.unified.ReportEntryListOrder(entryListId, listState, ::homeEntryAnchorKeyForLazyKey)
    com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(listState) { key ->
        com.xmankevin.lightspot.ui.unified.EntryAnchorStore.listIndex(key)
    }
    // 横竖屏换布局时列表项跟着换一套：项的位移动画只在同一布局里跑，
    // 转屏不得把上一方向的横向位置当位移起点带进来（卡会停在导轨让位多出的那一截）。
    key(listIdentity, underRail) {
        com.xmankevin.lightspot.ui.unified.EvidenceChainLineHost(
            modifier = modifier,
            listState = listState,
            chains = evidenceLineChains,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .extendListViewportUnderNavigationRail(underRail)
                    .then(
                        if (followImeBottomInset) {
                            Modifier.windowInsetsPadding(WindowInsets.ime.only(WindowInsetsSides.Bottom))
                        } else {
                            Modifier
                        },
                    )
                    .then(if (clip) Modifier.graphicsLayer { this.clip = true } else Modifier)
                    .clipVerticalAllowHorizontalOverflow(),
                contentPadding = paddedContent,
                userScrollEnabled = userScrollEnabled,
                content = content,
            )
        }
    }
}
