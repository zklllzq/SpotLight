package com.xmankevin.lightspot.ui

/**
 * 首页 TAB 层是否进组合。
 *
 * 未选中且用户从未进入过的 TAB 不得进树：alpha=0 仍会走方案 C 玻璃采样，
 * 冷启第二帧把播客/设置整树挂上是「第二下」掉帧的主因。
 * 资讯/播客/设置：访问过一次后 [keepAlive] sticky 保留实例（跨横竖屏 movableContent 连续）。
 * 离屏 settle 后仍保留组合，但 [shouldDrawKeptTabLayer] 为 false 时跳过绘制，
 * 避免播客全宽滚动时 homeSnapshotLayer 仍录隐藏 Feed，也避免切回资讯时整棵 Feed 重挂卡顿。
 * 文章 overlay 挡住时：未访问过的 TAB 仍不进树；已 keepAlive 的 TAB 不得卸树
 *（关文章后立刻切设置否则会 settings_layer first_compose 重挂卡顿）。
 * 离屏仍靠 [shouldDrawKeptTabLayer] 不画，避免录进 homeSnapshot、避免方案 C 空层采样。
 */
internal fun shouldComposeHomeTabLayer(
    isSelected: Boolean,
    keepAlive: Boolean,
    occluded: Boolean,
): Boolean {
    if (isSelected) return true
    if (keepAlive) return true
    if (occluded) return false
    return false
}

/** 选中或滑动尚未完全离屏时，标记该 TAB 已被用户访问，后续可 keepAlive。 */
internal fun shouldMarkHomeTabLayerKeepAlive(
    isSelected: Boolean,
    offset: Float,
): Boolean = isSelected || kotlin.math.abs(offset) < 0.99f

/**
 * keepAlive 层是否绘制。过渡中要画（跟手换页）；完全离屏不画，
 * 这样隐藏 Feed / 播客 / 设置不会进 homeSnapshotLayer，也不跑方案 C 采样。
 */
internal fun shouldDrawKeptTabLayer(
    isSelected: Boolean,
    offset: Float,
): Boolean = shouldMarkHomeTabLayerKeepAlive(isSelected, offset)

/**
 * 这一栏的命中框还要不要留。
 * 和绘制同一条线：选中、还在滑、或淡出没完，都算还在窗口里。
 * 已经完全离屏的保活栏不再占坐标，避免盖住当前页的按钮。
 * 这只收左栏。横屏右栏残留子页另记为仍可点，没选中不等于看不见。
 */
internal fun tabLayerHitLive(
    isSelected: Boolean,
    offset: Float,
    leavingVisible: Boolean,
): Boolean = shouldDrawKeptTabLayer(isSelected, offset) || leavingVisible

/**
 * [tabLayerHitLive] 的组合期读法。位移与淡出每帧都在变，只能在派生里读；
 * 直接在组合里读会让整个 TAB 层随换栏动画逐帧重组。
 */
@androidx.compose.runtime.Composable
internal fun rememberTabLayerHitLive(
    isSelected: Boolean,
    offset: () -> Float,
    leavingVisible: () -> Boolean,
): Boolean {
    val selected = androidx.compose.runtime.rememberUpdatedState(isSelected)
    val readOffset = androidx.compose.runtime.rememberUpdatedState(offset)
    val readLeaving = androidx.compose.runtime.rememberUpdatedState(leavingVisible)
    val live = androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            tabLayerHitLive(selected.value, readOffset.value(), readLeaving.value())
        }
    }
    return live.value
}

/**
 * 竖屏播客全页长满且不透明时，被它整屏盖住的栏目只停画、不卸树；还在长出、一开始收回当帧恢复，
 * 长出过程中背后的页面照样缩小压暗。文章、面板、弹窗正在录首页快照时照常画，否则快照是空的。
 * 只在绘制阶段调用返回的函数。
 */
@androidx.compose.runtime.Composable
internal fun rememberTabLayersHiddenUnderFullPage(articleOccludingTabs: Boolean): () -> Boolean {
    val ring = com.xmankevin.lightspot.ui.unified.LocalFluxCoverCoordinator.current
    val overlaySession = com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost.current?.overlaySessionActive
    val articleOccluding = androidx.compose.runtime.rememberUpdatedState(articleOccludingTabs)
    return androidx.compose.runtime.remember(ring, overlaySession) {
        {
            ring?.hiddenBySettledPage() == true &&
                !articleOccluding.value &&
                overlaySession?.value != true
        }
    }
}
