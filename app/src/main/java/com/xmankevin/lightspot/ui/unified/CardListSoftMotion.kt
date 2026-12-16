package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Stable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 卡片列表柔和档：资讯卡、稍后阅读、关注主题、推理任务卡、播客 TAB、RSS 订阅列表共用。
 * 不是 unified 默认 320ms tween，也不是「首页专用」。
 *
 * - 新卡入场：450ms 淡入 + 16dp 上滑 + 0.96 放大
 * - 离场卡：300ms 淡出缩到 0.94
 * - 屏幕内留下的卡：Low + MediumBouncy 弹簧挪位
 * - 屏幕外留下的卡：就地淡+滑，禁止从旧下标弹簧飞入
 * - 新卡错开：45ms × 最多 8 张
 */
internal const val CardListSoftStaggerStepMs = 45
internal const val CardListSoftStaggerMaxNewKeys = 8
internal const val CardListSoftStaggerMaxMs =
    (CardListSoftStaggerMaxNewKeys - 1) * CardListSoftStaggerStepMs
internal const val CardListSoftStaggerPlacementMs = 280
internal const val CardListSoftEnterFadeMs = 450
internal const val CardListSoftLeaveFadeMs = 300
internal const val CardListSoftLeaveScale = 0.94f
internal const val CardListSoftEnterOffsetYDp = 16f
internal const val CardListSoftEnterScaleFrom = 0.96f
internal val CardListSoftFadeEasing: Easing = LinearOutSlowInEasing
internal const val CardListSoftHoldMs = CardListSoftStaggerMaxMs + CardListSoftEnterFadeMs

/** 证据链每张卡的列表项 key 前缀；列表动效与列表外时间轴都按它认卡。 */
internal const val EvidenceChainCardMotionKeyPrefix = "anomaly_card."
internal const val EvidenceChainPreviewCount = 3

/** 同一篇可以出现在两组证据链里，key 必须带上组，否则 LazyColumn 启动即崩。 */
internal fun evidenceChainCardMotionKey(heapId: String, nodeKey: String): String =
    EvidenceChainCardMotionKeyPrefix + heapId + "." + nodeKey

internal enum class CardListSoftMotionScene {
    /** 静止：不播位移。 */
    Idle,
    /** 列表换成另一批身份：新内容卡错落入场，留下的内容卡补一层淡+滑。 */
    StaggerTransform,
    /** 同批筛选 / 增高 / 换序：留下的卡弹簧挪位。 */
    SpringReflow,
}

@Immutable
internal data class CardListSoftMotionPolicy(
    val motionForKey: (String) -> ListItemMotionSpecs,
)

internal val CardListSoftSpringPlacement: FiniteAnimationSpec<IntOffset> = spring(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow,
)

internal fun cardListSoftStaggerDelayMs(newKeyIndex: Int): Int {
    val cappedIndex = newKeyIndex.coerceAtLeast(0).coerceAtMost(CardListSoftStaggerMaxNewKeys - 1)
    return cappedIndex * CardListSoftStaggerStepMs
}

internal fun cardListSoftNewEnterRankByKey(
    lazyKeys: List<String>,
    newEnterKeys: Set<String>,
): Map<String, Int> {
    if (newEnterKeys.isEmpty()) return emptyMap()
    val ranks = LinkedHashMap<String, Int>(newEnterKeys.size)
    var rank = 0
    for (key in lazyKeys) {
        if (key in newEnterKeys) {
            ranks[key] = rank
            rank++
        }
    }
    return ranks
}

internal fun cardListSoftKeysAreAppendOnly(
    previous: List<String>?,
    current: List<String>,
): Boolean {
    if (previous.isNullOrEmpty() || current.size <= previous.size) return false
    for (i in previous.indices) {
        if (previous[i] != current[i]) return false
    }
    return true
}

internal fun cardListSoftKeysIndicateOrderReflow(
    previous: List<String>?,
    current: List<String>,
): Boolean {
    if (previous.isNullOrEmpty() || previous.size != current.size || previous == current) {
        return false
    }
    return previous.toSet() == current.toSet()
}

internal fun cardListSoftKeysIndicateHeaderKindSwap(
    enterKeys: Set<String>,
    leavingKeys: Set<String>,
): Boolean {
    if (enterKeys.any { it.startsWith("search_") } || leavingKeys.any { it.startsWith("search_") }) {
        return false
    }
    val enterHeap = enterKeys.any { it.startsWith("header_heap_") }
    val leaveHeap = leavingKeys.any { it.startsWith("header_heap_") }
    val enterOrdinaryHeader = enterKeys.any {
        it.startsWith("header_") && !it.startsWith("header_heap_")
    }
    val leaveOrdinaryHeader = leavingKeys.any {
        it.startsWith("header_") && !it.startsWith("header_heap_")
    }
    return (enterHeap && leaveOrdinaryHeader) || (leaveHeap && enterOrdinaryHeader)
}

internal fun resolveCardListSoftMotionScene(
    staggerTransform: Boolean,
    followContentHeight: Boolean,
    enterKeys: Set<String>,
    leavingKeys: Set<String>,
    appendOnly: Boolean = false,
    orderOnlyReflow: Boolean = false,
): CardListSoftMotionScene = when {
    staggerTransform ||
        cardListSoftKeysIndicateHeaderKindSwap(enterKeys, leavingKeys) ->
        CardListSoftMotionScene.StaggerTransform
    appendOnly && !followContentHeight -> CardListSoftMotionScene.Idle
    followContentHeight || enterKeys.isNotEmpty() || leavingKeys.isNotEmpty() ||
        orderOnlyReflow ->
        CardListSoftMotionScene.SpringReflow
    else -> CardListSoftMotionScene.Idle
}

/**
 * 内容卡走进出；组标题、spacer、摘要槽、空态不走进出。
 */
internal fun cardListSoftContentKey(lazyKey: String): Boolean = when {
    lazyKey.startsWith("header_") -> false
    lazyKey.startsWith("spacer_") -> false
    lazyKey.startsWith("inf_hdr_") -> false
    lazyKey.startsWith("inf_spc_") -> false
    lazyKey.startsWith("search_") -> false
    lazyKey.startsWith("heap_more_") -> false
    lazyKey == "rss_source_count" -> false
    lazyKey == "summary_section" ||
        lazyKey == "heap_empty" ||
        lazyKey == "filter_empty" ||
        lazyKey == "empty" -> false
    else -> true
}

internal fun cardListSoftStaggerVisualEnterKeys(
    scene: CardListSoftMotionScene,
    newEnterKeys: Set<String>,
    stayKeys: Set<String>,
): Set<String> =
    if (scene == CardListSoftMotionScene.StaggerTransform) {
        newEnterKeys + stayKeys.filter(::cardListSoftContentKey)
    } else {
        newEnterKeys
    }

internal fun cardListSoftStaggerStayContentKey(
    scene: CardListSoftMotionScene,
    lazyKey: String,
    stayKeys: Set<String>,
): Boolean = scene == CardListSoftMotionScene.StaggerTransform &&
    cardListSoftContentKey(lazyKey) &&
    lazyKey in stayKeys

internal fun cardListSoftHoldActive(
    holdScene: CardListSoftMotionScene,
    heldEnterKeys: Set<String>,
    heldLeaveKeys: Set<String>,
): Boolean = holdScene != CardListSoftMotionScene.Idle ||
    heldEnterKeys.isNotEmpty() ||
    heldLeaveKeys.isNotEmpty()

internal fun cardListSoftEffectiveFreezeToIdle(
    freezeRequested: Boolean,
    firstContentPaintDone: Boolean,
    staggerTransform: Boolean,
): Boolean = freezeRequested && !firstContentPaintDone && !staggerTransform

internal fun cardListSoftHasContentKey(keys: Set<String>): Boolean =
    keys.any(::cardListSoftContentKey)

internal fun cardListSoftIncomingStayKeys(
    orderOnlyReflow: Boolean,
    currentKeys: Set<String>,
    structuralStay: Set<String>,
): Set<String> = if (orderOnlyReflow) currentKeys else structuralStay

internal fun cardListSoftShouldCaptureHold(
    enterKeys: Set<String>,
    leavingKeys: Set<String>,
    orderOnlyReflow: Boolean = false,
): Boolean = orderOnlyReflow || enterKeys.isNotEmpty() || leavingKeys.isNotEmpty()

internal fun cardListSoftShouldReplaceHold(
    heldEnter: Set<String>,
    heldLeave: Set<String>,
    incomingEnter: Set<String>,
    incomingLeave: Set<String>,
): Boolean = cardListSoftShouldCaptureHold(incomingEnter, incomingLeave) &&
    (incomingEnter != heldEnter || incomingLeave != heldLeave)

internal fun cardListSoftHeldKeys(
    holdActive: Boolean,
    held: Set<String>,
    incoming: Set<String>,
    replaceHold: Boolean = false,
): Set<String> = when {
    replaceHold -> incoming
    holdActive -> held
    else -> incoming
}

internal fun resolveCardListSoftHeldScene(
    staggerTransform: Boolean,
    holdScene: CardListSoftMotionScene,
    incomingScene: CardListSoftMotionScene,
): CardListSoftMotionScene = when {
    staggerTransform -> CardListSoftMotionScene.StaggerTransform
    holdScene != CardListSoftMotionScene.Idle -> holdScene
    else -> incomingScene
}

internal fun cardListSoftEnterKeys(
    previous: Set<String>?,
    current: Set<String>,
): Set<String> = if (previous == null) emptySet() else current - previous

internal fun cardListSoftLeaveKeys(
    previous: Set<String>?,
    current: Set<String>,
): Set<String> = if (previous == null) emptySet() else previous - current

internal fun cardListSoftStayKeys(
    previous: Set<String>?,
    current: Set<String>,
    enterKeys: Set<String>,
    leavingKeys: Set<String>,
): Set<String> {
    // 进出都为空时 stay 必须为空。填上整表会把屏幕外的资讯卡当成入场、回顶时摘要卡走弹簧。
    if (previous == null || (enterKeys.isEmpty() && leavingKeys.isEmpty())) return emptySet()
    return current intersect previous
}

internal fun cardListSoftOffscreenStayEnterKeys(
    stayKeys: Set<String>,
    onScreenKeys: Set<String>,
): Set<String> {
    if (onScreenKeys.isEmpty() || stayKeys.isEmpty()) return emptySet()
    return stayKeys.filter { cardListSoftContentKey(it) && it !in onScreenKeys }.toSet()
}

internal fun cardListSoftVisibleStayKeys(
    stayKeys: Set<String>,
    onScreenKeys: Set<String>,
): Set<String> {
    if (onScreenKeys.isEmpty()) return stayKeys
    return stayKeys.filter { it in onScreenKeys }.toSet()
}

internal fun cardListSoftEnterSpecs(delayMs: Int): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = tween(
        CardListSoftStaggerPlacementMs,
        delayMillis = delayMs,
        easing = FastOutSlowInEasing,
    ),
    fadeInSpec = tween(CardListSoftEnterFadeMs, delayMillis = delayMs, easing = CardListSoftFadeEasing),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
    enterOffsetYDp = CardListSoftEnterOffsetYDp,
    enterScaleFrom = CardListSoftEnterScaleFrom,
)

internal fun cardListSoftLeaveSpecs(): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = null,
    fadeInSpec = snap(),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
    exitScale = CardListSoftLeaveScale,
)

internal fun cardListSoftStaySpecs(): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = CardListSoftSpringPlacement,
    fadeInSpec = snap(),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
)

/** 身份仍在列表、但上一帧不在屏幕内：禁止从旧下标弹簧飞入，就地淡+滑。 */
internal fun cardListSoftOffscreenStayEnterSpecs(delayMs: Int): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = null,
    fadeInSpec = tween(CardListSoftEnterFadeMs, delayMillis = delayMs, easing = CardListSoftFadeEasing),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
    enterOffsetYDp = CardListSoftEnterOffsetYDp,
    enterScaleFrom = CardListSoftEnterScaleFrom,
    enterAlphaFrom = 0f,
)

/** 整表换身份时留下的内容卡：Lazy 只播位移，层内再淡+滑，避免看起来像闪现。 */
internal fun cardListSoftStaggerStayEnterSpecs(delayMs: Int): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = CardListSoftSpringPlacement,
    fadeInSpec = tween(CardListSoftEnterFadeMs, delayMillis = delayMs, easing = CardListSoftFadeEasing),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
    enterOffsetYDp = CardListSoftEnterOffsetYDp,
    enterScaleFrom = CardListSoftEnterScaleFrom,
    enterAlphaFrom = 0f,
)

internal fun cardListSoftFrozenSpecs(): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = null,
    fadeInSpec = snap(),
    fadeOutSpec = snap(),
)

internal fun cardListSoftSettledSpecs(): ListItemMotionSpecs = ListItemMotionSpecs(
    placementSpec = null,
    fadeInSpec = snap(),
    fadeOutSpec = tween(CardListSoftLeaveFadeMs, easing = CardListSoftFadeEasing),
)

internal fun cardListSoftSpecsForKey(
    scene: CardListSoftMotionScene,
    lazyKey: String,
    newEnterKeys: Set<String>,
    leavingKeys: Set<String>,
    stayKeys: Set<String>,
    followContentHeight: Boolean,
    enterRankByKey: Map<String, Int>,
    frozen: Boolean,
    snapEnterKeys: Set<String> = emptySet(),
): ListItemMotionSpecs {
    if (frozen) return cardListSoftFrozenSpecs()
    if (followContentHeight && lazyKey !in newEnterKeys && lazyKey !in leavingKeys) {
        return cardListSoftSettledSpecs()
    }
    val visualEnterKeys = cardListSoftStaggerVisualEnterKeys(scene, newEnterKeys, stayKeys)
    val delay = if (lazyKey in visualEnterKeys) {
        cardListSoftStaggerDelayMs(enterRankByKey[lazyKey] ?: 0)
    } else {
        0
    }
    return when {
        lazyKey in newEnterKeys ->
            if (lazyKey in snapEnterKeys) cardListSoftOffscreenStayEnterSpecs(delay)
            else cardListSoftEnterSpecs(delay)
        cardListSoftStaggerStayContentKey(scene, lazyKey, stayKeys) ->
            cardListSoftStaggerStayEnterSpecs(delay)
        lazyKey in leavingKeys -> cardListSoftLeaveSpecs()
        scene == CardListSoftMotionScene.StaggerTransform ||
            scene == CardListSoftMotionScene.SpringReflow ->
            if (lazyKey in stayKeys || followContentHeight) {
                cardListSoftStaySpecs()
            } else {
                cardListSoftSettledSpecs()
            }
        else -> cardListSoftSettledSpecs()
    }
}

@Composable
internal fun rememberCardListSoftMotionPolicy(
    lazyKeys: List<String>,
    staggerTransform: Boolean = false,
    followContentHeight: Boolean = false,
    freezeToIdle: Boolean = false,
    firstAppearanceIsEnter: Boolean = false,
    listState: LazyListState? = null,
): CardListSoftMotionPolicy {
    val currentKeys = remember(lazyKeys) { lazyKeys.toSet() }
    var previousKeyList by remember {
        mutableStateOf<List<String>?>(if (firstAppearanceIsEnter) emptyList() else null)
    }
    var previousKeys by remember {
        mutableStateOf<Set<String>?>(if (firstAppearanceIsEnter) emptySet() else null)
    }
    val onScreenKeyRef = remember { arrayOf(emptySet<String>()) }
    LaunchedEffect(listState) {
        if (listState == null) {
            onScreenKeyRef[0] = emptySet()
            return@LaunchedEffect
        }
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet()
        }.collect { onScreenKeyRef[0] = it }
    }
    val appendOnly = remember(lazyKeys, previousKeyList) {
        cardListSoftKeysAreAppendOnly(previousKeyList, lazyKeys)
    }
    val orderOnlyReflow = remember(lazyKeys, previousKeyList) {
        cardListSoftKeysIndicateOrderReflow(previousKeyList, lazyKeys)
    }
    var heldEnterKeys by remember { mutableStateOf(emptySet<String>()) }
    var heldLeaveKeys by remember { mutableStateOf(emptySet<String>()) }
    var heldStayKeys by remember { mutableStateOf(emptySet<String>()) }
    var heldSnapEnterKeys by remember { mutableStateOf(emptySet<String>()) }
    var holdScene by remember { mutableStateOf(CardListSoftMotionScene.Idle) }
    var holdSeq by remember { mutableIntStateOf(0) }
    val incomingEnter = remember(currentKeys, previousKeys) {
        cardListSoftEnterKeys(previousKeys, currentKeys)
    }
    val incomingLeave = remember(currentKeys, previousKeys) {
        cardListSoftLeaveKeys(previousKeys, currentKeys)
    }
    val incomingStay = remember(orderOnlyReflow, currentKeys, previousKeys, incomingEnter, incomingLeave) {
        cardListSoftIncomingStayKeys(
            orderOnlyReflow = orderOnlyReflow,
            currentKeys = currentKeys,
            structuralStay = cardListSoftStayKeys(previousKeys, currentKeys, incomingEnter, incomingLeave),
        )
    }
    val incomingOffscreenStayEnter = remember(incomingStay) {
        cardListSoftOffscreenStayEnterKeys(incomingStay, onScreenKeyRef[0])
    }
    val incomingStayVisible = remember(incomingStay) {
        cardListSoftVisibleStayKeys(incomingStay, onScreenKeyRef[0])
    }
    val incomingEnterForMotion = remember(incomingEnter, incomingOffscreenStayEnter) {
        incomingEnter + incomingOffscreenStayEnter
    }
    val incomingScene = resolveCardListSoftMotionScene(
        staggerTransform = staggerTransform,
        followContentHeight = followContentHeight,
        enterKeys = incomingEnterForMotion,
        leavingKeys = incomingLeave,
        appendOnly = appendOnly,
        orderOnlyReflow = orderOnlyReflow,
    )
    val staggerNow = staggerTransform ||
        cardListSoftKeysIndicateHeaderKindSwap(incomingEnter, incomingLeave)
    var firstContentPaintDone by remember { mutableStateOf(false) }
    val freezeToIdleNow = cardListSoftEffectiveFreezeToIdle(
        freezeRequested = freezeToIdle,
        firstContentPaintDone = firstContentPaintDone,
        staggerTransform = staggerNow,
    )
    val holdActive = cardListSoftHoldActive(holdScene, heldEnterKeys, heldLeaveKeys)
    val replaceHold = !freezeToIdleNow &&
        cardListSoftShouldReplaceHold(
            heldEnterKeys,
            heldLeaveKeys,
            incomingEnterForMotion,
            incomingLeave,
        )
    val newEnterKeys = cardListSoftHeldKeys(
        holdActive, heldEnterKeys, incomingEnterForMotion, replaceHold,
    )
    val leavingKeys = cardListSoftHeldKeys(holdActive, heldLeaveKeys, incomingLeave, replaceHold)
    val stayKeys = cardListSoftHeldKeys(holdActive, heldStayKeys, incomingStayVisible, replaceHold)
    val snapEnterKeys = cardListSoftHeldKeys(
        holdActive, heldSnapEnterKeys, incomingOffscreenStayEnter, replaceHold,
    )
    val scene = when {
        freezeToIdleNow -> CardListSoftMotionScene.Idle
        replaceHold -> incomingScene
        else -> resolveCardListSoftHeldScene(staggerTransform, holdScene, incomingScene)
    }
    val visualEnterKeys = cardListSoftStaggerVisualEnterKeys(scene, newEnterKeys, stayKeys)
    val enterRankByKey = remember(visualEnterKeys, lazyKeys) {
        cardListSoftNewEnterRankByKey(lazyKeys, visualEnterKeys)
    }
    SideEffect {
        if (cardListSoftHasContentKey(currentKeys)) firstContentPaintDone = true
        if (!freezeToIdleNow &&
            cardListSoftShouldCaptureHold(incomingEnterForMotion, incomingLeave, orderOnlyReflow)
        ) {
            val generationChanged = incomingEnterForMotion != heldEnterKeys ||
                incomingLeave != heldLeaveKeys ||
                incomingStayVisible != heldStayKeys ||
                incomingOffscreenStayEnter != heldSnapEnterKeys
            if (!holdActive || generationChanged) {
                heldEnterKeys = incomingEnterForMotion
                heldLeaveKeys = incomingLeave
                heldStayKeys = incomingStayVisible
                heldSnapEnterKeys = incomingOffscreenStayEnter
                holdScene = incomingScene
                holdSeq += 1
            }
        }
        previousKeys = currentKeys
        previousKeyList = lazyKeys
    }
    LaunchedEffect(holdSeq) {
        if (holdSeq == 0) return@LaunchedEffect
        delay(CardListSoftHoldMs.toLong())
        heldEnterKeys = emptySet()
        heldLeaveKeys = emptySet()
        heldStayKeys = emptySet()
        heldSnapEnterKeys = emptySet()
        holdScene = CardListSoftMotionScene.Idle
    }
    return remember(
        scene,
        newEnterKeys,
        leavingKeys,
        stayKeys,
        snapEnterKeys,
        followContentHeight,
        enterRankByKey,
        freezeToIdleNow,
    ) {
        CardListSoftMotionPolicy { lazyKey ->
            cardListSoftSpecsForKey(
                scene = scene,
                lazyKey = lazyKey,
                newEnterKeys = newEnterKeys,
                leavingKeys = leavingKeys,
                stayKeys = stayKeys,
                followContentHeight = followContentHeight,
                enterRankByKey = enterRankByKey,
                frozen = freezeToIdleNow,
                snapEnterKeys = snapEnterKeys,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Suppress("ModifierFactoryExtensionFunction")
internal fun LazyItemScope.cardListSoftAnimateItemModifier(
    motion: ListItemMotionSpecs,
    motionSuppress: Boolean,
    base: Modifier = Modifier,
    visualLayer: Boolean = true,
): Modifier {
    val animated = if (motionSuppress) {
        base.animateItem(placementSpec = null, fadeInSpec = null, fadeOutSpec = null)
    } else {
        base.animateItem(
            placementSpec = motion.placementSpec,
            fadeInSpec = motion.fadeInSpec,
            fadeOutSpec = motion.fadeOutSpec,
        )
    }
    if (motionSuppress || !visualLayer) return animated
    return animated.cardListSoftVisualLayer(motion)
}

/**
 * 入场的淡入、16dp、0.96 和离场缩到 0.94。列表项和一项内部的卡片共用。
 */
@Suppress("ModifierFactoryExtensionFunction")
internal fun Modifier.cardListSoftVisualLayer(
    motion: ListItemMotionSpecs,
): Modifier {
    val needsSoftLayer = motion.exitScale != 1f ||
        motion.enterOffsetYDp != 0f ||
        motion.enterScaleFrom != 1f ||
        motion.enterAlphaFrom != 1f
    if (!needsSoftLayer) return this
    return composed {
        val enterFromPx = with(LocalDensity.current) { motion.enterOffsetYDp.dp.toPx() }
        val enterOffset = remember { Animatable(enterFromPx) }
        val scale = remember {
            Animatable(if (enterFromPx != 0f) motion.enterScaleFrom else 1f)
        }
        val alpha = remember { Animatable(motion.enterAlphaFrom) }
        LaunchedEffect(enterFromPx, motion.fadeInSpec, motion.enterScaleFrom, motion.enterAlphaFrom) {
            if (enterFromPx == 0f && motion.enterAlphaFrom == 1f) {
                enterOffset.snapTo(0f)
                if (motion.exitScale == 1f) scale.snapTo(1f)
                alpha.snapTo(1f)
                return@LaunchedEffect
            }
            enterOffset.snapTo(enterFromPx)
            scale.snapTo(if (enterFromPx != 0f) motion.enterScaleFrom else 1f)
            alpha.snapTo(motion.enterAlphaFrom)
            launch { enterOffset.animateTo(0f, motion.fadeInSpec) }
            launch { scale.animateTo(1f, motion.fadeInSpec) }
            launch { alpha.animateTo(1f, motion.fadeInSpec) }
        }
        LaunchedEffect(motion.exitScale, motion.fadeOutSpec) {
            if (motion.exitScale != 1f) {
                scale.animateTo(motion.exitScale, motion.fadeOutSpec)
            }
        }
        graphicsLayer {
            translationY = enterOffset.value
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
        }
    }
}

/** 卡片软入场 / 离场的三条动画；由 [rememberCardListSoftVisual] 挂在卡片自己的组合上。 */
@Stable
internal data class CardListSoftVisual(
    val enterOffset: Animatable<Float, AnimationVector1D>,
    val scale: Animatable<Float, AnimationVector1D>,
    val alpha: Animatable<Float, AnimationVector1D>,
)

/** 和 [cardListSoftVisualLayer] 同一套缩放 / 16dp；不需要软层时返回 null。 */
@Composable
internal fun rememberCardListSoftVisual(motion: ListItemMotionSpecs): CardListSoftVisual? {
    val needsSoftLayer = motion.exitScale != 1f ||
        motion.enterOffsetYDp != 0f ||
        motion.enterScaleFrom != 1f ||
        motion.enterAlphaFrom != 1f
    if (!needsSoftLayer) return null
    val enterFromPx = with(LocalDensity.current) { motion.enterOffsetYDp.dp.toPx() }
    val enterOffset = remember { Animatable(enterFromPx) }
    val scale = remember {
        Animatable(if (enterFromPx != 0f) motion.enterScaleFrom else 1f)
    }
    val alpha = remember { Animatable(motion.enterAlphaFrom) }
    LaunchedEffect(enterFromPx, motion.fadeInSpec, motion.enterScaleFrom, motion.enterAlphaFrom) {
        if (enterFromPx == 0f && motion.enterAlphaFrom == 1f) {
            enterOffset.snapTo(0f)
            if (motion.exitScale == 1f) scale.snapTo(1f)
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        enterOffset.snapTo(enterFromPx)
        scale.snapTo(if (enterFromPx != 0f) motion.enterScaleFrom else 1f)
        alpha.snapTo(motion.enterAlphaFrom)
        launch { enterOffset.animateTo(0f, motion.fadeInSpec) }
        launch { scale.animateTo(1f, motion.fadeInSpec) }
        launch { alpha.animateTo(1f, motion.fadeInSpec) }
    }
    LaunchedEffect(motion.exitScale, motion.fadeOutSpec) {
        if (motion.exitScale != 1f) {
            scale.animateTo(motion.exitScale, motion.fadeOutSpec)
        }
    }
    return remember(enterOffset, scale, alpha) { CardListSoftVisual(enterOffset, scale, alpha) }
}

/** 把 [rememberCardListSoftVisual] 的动画画到绘制层；null 时原样返回。 */
internal fun Modifier.cardListSoftVisual(visual: CardListSoftVisual?): Modifier {
    if (visual == null) return this
    return this.graphicsLayer {
        translationY = visual.enterOffset.value
        scaleX = visual.scale.value
        scaleY = visual.scale.value
        alpha = visual.alpha.value
        clip = false
    }
}
