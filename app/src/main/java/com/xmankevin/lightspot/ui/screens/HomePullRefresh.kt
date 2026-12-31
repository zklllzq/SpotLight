package com.xmankevin.lightspot.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import android.os.SystemClock
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.PullRefreshCapsuleFadeSpec
import com.xmankevin.lightspot.ui.unified.PullRefreshReboundSpec
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.rememberPullRefreshSpinDegrees
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeHostAlpha
import com.xmankevin.lightspot.ui.unified.chrome.topBarButtonFrostedScrimAlpha
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarButtonFrostedScrim
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 稿子里的阻尼：拉得越远越沉，上限趋近 [rubberPx]。 */
internal fun dampHomePull(rawPx: Float, rubberPx: Float): Float {
    val raw = rawPx.coerceAtLeast(0f)
    if (raw == 0f || rubberPx <= 0f) return 0f
    return raw * rubberPx / (raw + rubberPx)
}

internal fun homePullShouldRefresh(dampedPx: Float, thresholdPx: Float): Boolean =
    dampedPx >= thresholdPx && thresholdPx > 0f

internal enum class HomePullAutoHold {
    /** 已经在顶部，列表下移，胶囊停在空出来的位置。 */
    ParkNow,
    /** 人在列表中间：胶囊盖在顶栏下，列表不平移。 */
    ShowWithoutShift,
    /** 正在手拉或已经按住，不要抢。 */
    None,
}

/** 自动刷新要不要出胶囊。不在顶部时只出胶囊，不把列表顶下去。 */
internal fun homePullAutoHold(
    manualRefresh: Boolean,
    holding: Boolean,
    previewing: Boolean,
    pulling: Boolean,
    rawPx: Float,
    atTop: Boolean,
): HomePullAutoHold {
    if (manualRefresh || holding || previewing || pulling || rawPx > 0f) return HomePullAutoHold.None
    return if (atTop) HomePullAutoHold.ParkNow else HomePullAutoHold.ShowWithoutShift
}

/**
 * 没有下拉刷新带出来的分流（手动全量、自动增量）也要出同一套胶囊。
 * 已经在下拉、按住或预览时不抢。
 */
internal fun homePullStandaloneTriageHold(
    enabled: Boolean,
    followPending: Boolean,
    follow: Boolean,
    running: Boolean,
    tip: String?,
    failed: Boolean,
    holding: Boolean,
    pulling: Boolean,
    previewing: Boolean,
    closing: Boolean,
    rawPx: Float,
    atTop: Boolean,
): HomePullAutoHold {
    val wants = enabled && !followPending && !follow && !previewing &&
        (running || !tip.isNullOrEmpty() || failed)
    if (!wants || holding || pulling || closing || rawPx > 0f) return HomePullAutoHold.None
    return homePullAutoHold(
        manualRefresh = false,
        holding = false,
        previewing = false,
        pulling = false,
        rawPx = 0f,
        atTop = atTop,
    )
}

/**
 * 胶囊顶边。钉住时按「列表已停开」的那一档画在顶栏下面，不读下拉位移。
 * 没钉住且位移为 0 时，整段还在顶栏后面。
 */
internal fun homePullCapsuleTopPx(
    listTopPx: Int,
    contentOffsetPx: Float,
    capsulePinned: Boolean,
    restGapPx: Int,
    gapPx: Int,
    heightPx: Int,
): Int {
    val cardTop = if (capsulePinned && contentOffsetPx <= 1f) {
        listTopPx + restGapPx
    } else {
        listTopPx + contentOffsetPx.roundToInt()
    }
    return cardTop - gapPx - heightPx
}

/** 人从列表中间回到顶部时，刷新还在，列表要落到已下拉的位置，而不是顶栏贴着第一张卡。 */
internal fun homePullShouldAdoptPulledPosition(
    capsulePinned: Boolean,
    holding: Boolean,
    pulling: Boolean,
    rawPx: Float,
    atTop: Boolean,
    closing: Boolean,
): Boolean = capsulePinned && holding && !pulling && rawPx <= 0f && atTop && !closing

/**
 * 按住期间列表没停在已下拉的位置：停开被打断（新一轮刷新掐掉收起回弹等）。
 * 不补停开，胶囊就一半压在顶栏后面，列表也没让出位置。钉住的胶囊不位移。
 */
internal fun homePullShouldResumePark(
    holding: Boolean,
    capsulePinned: Boolean,
    pulling: Boolean,
    rawPx: Float,
    closing: Boolean,
    parking: Boolean,
    contentOffsetPx: Float,
    restPx: Float,
): Boolean = holding && !capsulePinned && !pulling && rawPx <= 0f && !closing && !parking &&
    abs(contentOffsetPx - restPx) > 0.5f

private val HomePullThreshold = 56.dp
private val HomePullRubber = 150.dp
/** 胶囊底到摘要卡顶的距离。 */
internal val HomePullCapsuleCardGap = 12.dp
/** 胶囊还没量出高度时按筛选胶囊高度估算。 */
internal val HomePullCapsuleHeight = 40.dp
/** 不小于胶囊高度加 [HomePullCapsuleCardGap]。列表停在这里时，胶囊整段都在摘要卡上方。 */
internal val HomePullRestGap = 56.dp
private val HomePullHoldMs = 1200L
private val HomePullSuccessHoldMs = 640L
internal enum class HomePullCloseKind {
    Success,
    Cancelled,
    Cooldown,
    Failed,
    PartialSuccess,
    TriageDone,
    TriageFailed,
    TriageCancelled,
    Release,
}

/** 调试预览在刷新成功之后接着演的分流段。不跑真分流。 */
internal enum class DebugPullTriagePreview {
    None,
    Success,
    WaitThenSuccess,
    Failure,
    RefreshFailure,
}

/** 松手后的收口。冷却必须走和成功一样的停留与淡出，不能当成普通松手弹回。 */
internal fun homePullCloseKind(
    cancelled: Boolean,
    blocked: Boolean,
    failed: Boolean = false,
    partial: Boolean = false,
): HomePullCloseKind = when {
    cancelled -> HomePullCloseKind.Cancelled
    blocked -> HomePullCloseKind.Cooldown
    failed -> HomePullCloseKind.Failed
    partial -> HomePullCloseKind.PartialSuccess
    else -> HomePullCloseKind.Success
}

/**
 * 列表已经上滑到超过「下拉量收回后」的位置时，不再播回弹。
 * 下拉把整表下移，滚动把内容上移；滚动不小于下拉量，或已经离开第一项，就说明过了。
 */
/** 跟随旗标已经清掉、分流窗口也关了：停在分流阶段的胶囊按分流成功收，否则按刷新成功收。 */
internal fun homePullCloseAfterTriageFollow(awaitingTriage: Boolean): HomePullCloseKind =
    if (awaitingTriage) HomePullCloseKind.TriageDone else HomePullCloseKind.Success

internal fun homePullReboundShouldSkip(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    pullOffsetPx: Float,
): Boolean {
    if (pullOffsetPx <= 1f) return false
    if (firstVisibleItemIndex > 0) return true
    return firstVisibleItemScrollOffset >= pullOffsetPx
}

/** 停开与收起的协程句柄、停开序号：新一轮刷新掐掉收起、新停开顶掉旧停开时用。不驱动绘制，不是快照状态。 */
private class HomePullMotionStore {
    var park: Job? = null
    var parkToken = 0
    var close: Job? = null
}

@Stable
internal class HomePullRefreshStore {
    var contentOffsetPx by mutableFloatStateOf(0f)
    var pulling by mutableStateOf(false)
    var pastThreshold by mutableStateOf(false)
    var manualRefresh by mutableStateOf(false)
    var previewing by mutableStateOf(false)
    var holding by mutableStateOf(false)
    /** 人在列表中间时胶囊盖在顶栏下，列表位移保持 0。 */
    var capsulePinned by mutableStateOf(false)
    var succeeded by mutableStateOf(false)
    var showCancelled by mutableStateOf(false)
    var showCooldown by mutableStateOf(false)
    var showRefreshFailed by mutableStateOf(false)
    var showPartialSuccess by mutableStateOf(false)
    var awaitingTriage by mutableStateOf(false)
    var triageLabel by mutableStateOf<String?>(null)
    var showTriageSettled by mutableStateOf(false)
    var showTriageFailed by mutableStateOf(false)
    var showTriageCancelled by mutableStateOf(false)
    var scripted by mutableStateOf(false)
    var capsuleAlpha by mutableFloatStateOf(1f)
    var cancelPreview by mutableStateOf(false)
    /** 松手过线、真正发起刷新的累计次数（调试预演不算）。只计数不驱动绘制，不是快照状态。 */
    var pullsReleased = 0
}

@Composable
internal fun rememberHomePullRefresh(
    enabled: Boolean,
    listState: LazyListState,
    refreshing: Boolean,
    cancelled: Boolean,
    blocked: Boolean,
    failed: Boolean,
    partial: Boolean,
    dryRun: Boolean,
    pullPreview: DebugPullTriagePreview,
    autoPreview: DebugPullTriagePreview,
    fakeAutoToken: Int,
    onRefresh: () -> Unit,
    onCancelConsumed: () -> Unit,
    onBlockedConsumed: () -> Unit,
    onFailedConsumed: () -> Unit,
    onPartialConsumed: () -> Unit,
    triageFollowPending: Boolean,
    triageFollow: Boolean,
    triageRunning: Boolean,
    triageTip: String?,
    triageFailed: Boolean,
    onTriageFailureConsumed: () -> Unit,
    triageCancelled: Boolean,
    onTriageCancelConsumed: () -> Unit,
): Pair<Modifier, HomePullRefreshStore> {
    val density = LocalDensity.current
    val thresholdPx = with(density) { HomePullThreshold.toPx() }
    val rubberPx = with(density) { HomePullRubber.toPx() }
    val restPx = with(density) { HomePullRestGap.toPx() }
    val state = remember { HomePullRefreshStore() }
    val release = remember { Animatable(0f) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestRefreshing by rememberUpdatedState(refreshing)
    val latestCancelled by rememberUpdatedState(cancelled)
    val latestBlocked by rememberUpdatedState(blocked)
    val latestFailed by rememberUpdatedState(failed)
    val latestPartial by rememberUpdatedState(partial)
    val latestDryRun by rememberUpdatedState(dryRun)
    val latestPullPreview by rememberUpdatedState(pullPreview)
    val latestAutoPreview by rememberUpdatedState(autoPreview)
    val latestRefresh by rememberUpdatedState(onRefresh)
    val latestCancelConsumed by rememberUpdatedState(onCancelConsumed)
    val latestBlockedConsumed by rememberUpdatedState(onBlockedConsumed)
    val latestFailedConsumed by rememberUpdatedState(onFailedConsumed)
    val latestPartialConsumed by rememberUpdatedState(onPartialConsumed)
    val latestTriageFollowPending by rememberUpdatedState(triageFollowPending)
    val latestTriageFollow by rememberUpdatedState(triageFollow)
    val latestTriageRunning by rememberUpdatedState(triageRunning)
    val latestTriageTip by rememberUpdatedState(triageTip)
    val latestTriageFailed by rememberUpdatedState(triageFailed)
    val latestTriageFailureConsumed by rememberUpdatedState(onTriageFailureConsumed)
    val latestTriageCancelled by rememberUpdatedState(triageCancelled)
    val latestTriageCancelConsumed by rememberUpdatedState(onTriageCancelConsumed)
    var sawTriageRunning by remember { mutableStateOf(false) }
    var successHoldToken by remember { mutableIntStateOf(0) }
    var successHoldDone by remember { mutableStateOf(false) }
    LaunchedEffect(successHoldToken) {
        if (successHoldToken == 0) return@LaunchedEffect
        if (latestPartial || state.showPartialSuccess) {
            state.showPartialSuccess = true
            state.succeeded = false
        } else {
            state.succeeded = true
            state.showPartialSuccess = false
        }
        state.awaitingTriage = false
        delay(HomePullSuccessHoldMs)
        state.succeeded = false
        state.showPartialSuccess = false
        successHoldDone = true
    }
    var rawPx by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    var parking by remember { mutableStateOf(false) }
    // 停开、收起播完或被打断都 +1，判定重跑一遍，按住却没停到位、该收却没收的都能接着收敛。
    var motionSettled by remember { mutableIntStateOf(0) }
    // 停开与收起挂在页面作用域上：分流、冷却等旗标变化重启判定时，不连带掐掉正在播的位移和淡出。
    val motionScope = rememberCoroutineScope()
    val motionJobs = remember { HomePullMotionStore() }
    val atListTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 0
        }
    }
    fun atTop(): Boolean = atListTop
    suspend fun closeHeld(kind: HomePullCloseKind, skipHold: Boolean = false) {
        if (closing) return
        closing = true
        state.scripted = true
        var completed = false
        try {
            state.pulling = false
            state.pastThreshold = false
            when (kind) {
                HomePullCloseKind.Success -> state.succeeded = true
                HomePullCloseKind.PartialSuccess -> state.showPartialSuccess = true
                HomePullCloseKind.Cancelled -> state.showCancelled = true
                HomePullCloseKind.Cooldown -> state.showCooldown = true
                HomePullCloseKind.Failed -> state.showRefreshFailed = true
                HomePullCloseKind.TriageDone -> state.showTriageSettled = true
                HomePullCloseKind.TriageFailed -> state.showTriageFailed = true
                HomePullCloseKind.TriageCancelled -> state.showTriageCancelled = true
                HomePullCloseKind.Release -> Unit
            }
            if (kind != HomePullCloseKind.Release && !skipHold) {
                delay(HomePullSuccessHoldMs)
                val fade = Animatable(state.capsuleAlpha)
                fade.animateTo(0f, PullRefreshCapsuleFadeSpec) { state.capsuleAlpha = value }
            }
            val pull = state.contentOffsetPx
            val skipRebound = homePullReboundShouldSkip(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                pull,
            )
            if (skipRebound) {
                // 负向 delta 把列表往回滚同等距离，再清掉下拉位移，当前画面不动。
                listState.dispatchRawDelta(-pull)
                state.contentOffsetPx = 0f
                release.snapTo(0f)
            } else {
                release.snapTo(pull)
                release.animateTo(0f, PullRefreshReboundSpec) { state.contentOffsetPx = value }
                state.contentOffsetPx = 0f
            }
            completed = true
        } finally {
            // 被新一轮刷新取消时保留 holding 与位移，交给下一轮收起；只清终态文案与淡出，避免新刷新显示旧结果。
            state.succeeded = false
            state.showPartialSuccess = false
            state.showCancelled = false
            state.showCooldown = false
            state.showRefreshFailed = false
            state.showTriageSettled = false
            state.showTriageFailed = false
            state.showTriageCancelled = false
            state.capsuleAlpha = 1f
            if (completed) {
                rawPx = 0f
                state.contentOffsetPx = 0f
                state.pulling = false
                state.pastThreshold = false
                state.awaitingTriage = false
                state.triageLabel = null
                state.previewing = false
                state.holding = false
                state.capsulePinned = false
                state.manualRefresh = false
                state.cancelPreview = false
            }
            state.scripted = false
            closing = false
            motionSettled++
        }
    }
    suspend fun delayPreview(ms: Long): Boolean {
        val until = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < until) {
            if (state.cancelPreview) return true
            delay(32)
        }
        return state.cancelPreview
    }
    suspend fun finishDryRun(cancelled: Boolean, preview: DebugPullTriagePreview) {
        if (cancelled) {
            closeHeld(HomePullCloseKind.Cancelled)
            return
        }
        if (preview == DebugPullTriagePreview.RefreshFailure) {
            closeHeld(HomePullCloseKind.Failed)
            return
        }
        if (preview == DebugPullTriagePreview.None) {
            closeHeld(HomePullCloseKind.Success)
            return
        }
        state.succeeded = true
        state.awaitingTriage = false
        if (delayPreview(HomePullSuccessHoldMs)) {
            state.succeeded = false
            closeHeld(HomePullCloseKind.Cancelled)
            return
        }
        state.succeeded = false
        state.awaitingTriage = true
        if (preview == DebugPullTriagePreview.WaitThenSuccess) {
            state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.WAITING_BEHIND_OTHER_TASK
            if (delayPreview(HomePullHoldMs)) {
                closeHeld(HomePullCloseKind.TriageCancelled)
                return
            }
        }
        state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.RUNNING
        if (delayPreview(HomePullHoldMs)) {
            closeHeld(HomePullCloseKind.TriageCancelled)
            return
        }
        if (preview == DebugPullTriagePreview.Failure) {
            state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.FAILED
            closeHeld(HomePullCloseKind.TriageFailed)
        } else {
            state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.SUCCEEDED
            closeHeld(HomePullCloseKind.TriageDone)
        }
    }
    suspend fun parkAtRest(from: Float, token: Int) {
        state.scripted = true
        parking = true
        try {
            release.snapTo(from)
            release.animateTo(restPx, PullRefreshReboundSpec) { state.contentOffsetPx = value }
            state.contentOffsetPx = restPx
        } finally {
            // 被新一次停开顶掉的旧协程收尾晚于新协程开播，不能替它清旗标。
            if (token == motionJobs.parkToken) {
                parking = false
                // 收起在停开途中接手时，脚本位移归收起。
                if (!closing) state.scripted = false
            }
            state.pulling = false
            motionSettled++
        }
    }
    fun launchPark(from: Float): Job {
        motionJobs.park?.cancel()
        val token = ++motionJobs.parkToken
        return motionScope.launch(start = CoroutineStart.UNDISPATCHED) { parkAtRest(from, token) }
            .also { motionJobs.park = it }
    }
    // 停开还在播时不掐：成功停留期间它播完，收起再从停好的位置回弹。
    fun launchClose(kind: HomePullCloseKind, skipHold: Boolean = false) {
        if (closing) return
        motionJobs.close = motionScope.launch(start = CoroutineStart.UNDISPATCHED) {
            closeHeld(kind, skipHold)
        }
    }
    fun shouldResumePark(): Boolean = homePullShouldResumePark(
        holding = state.holding,
        capsulePinned = state.capsulePinned,
        pulling = state.pulling,
        rawPx = rawPx,
        closing = closing,
        parking = parking,
        contentOffsetPx = state.contentOffsetPx,
        restPx = restPx,
    )
    LaunchedEffect(fakeAutoToken) {
        if (fakeAutoToken == 0 || !latestEnabled) return@LaunchedEffect
        // 真刷新占着胶囊时不抢。演练被下一次 pulse 取消后 previewing 会留真，必须接过来重演，不能直接 return。
        if (state.holding && !state.previewing) return@LaunchedEffect
        val decision = homePullAutoHold(
            manualRefresh = false,
            holding = false,
            previewing = false,
            pulling = state.pulling,
            rawPx = rawPx,
            atTop = atTop(),
        )
        if (decision == HomePullAutoHold.None) return@LaunchedEffect
        state.cancelPreview = false
        state.previewing = true
        state.manualRefresh = false
        var finished = false
        try {
            when (decision) {
                HomePullAutoHold.ParkNow -> {
                    state.capsulePinned = false
                    state.holding = true
                    launchPark(state.contentOffsetPx).join()
                }
                HomePullAutoHold.ShowWithoutShift -> {
                    state.capsulePinned = true
                    state.holding = true
                }
                HomePullAutoHold.None -> return@LaunchedEffect
            }
            val until = SystemClock.uptimeMillis() + HomePullHoldMs
            while (SystemClock.uptimeMillis() < until && !state.cancelPreview) delay(32)
            finishDryRun(state.cancelPreview, latestAutoPreview)
            finished = true
        } finally {
            if (!finished) {
                state.previewing = false
                state.holding = false
                state.capsulePinned = false
                state.manualRefresh = false
                state.cancelPreview = false
                state.awaitingTriage = false
                state.triageLabel = null
            }
        }
    }
    LaunchedEffect(atListTop, state.capsulePinned, state.holding, closing) {
        if (
            !homePullShouldAdoptPulledPosition(
                capsulePinned = state.capsulePinned,
                holding = state.holding,
                pulling = state.pulling,
                rawPx = rawPx,
                atTop = atListTop,
                closing = closing,
            )
        ) {
            return@LaunchedEffect
        }
        state.capsulePinned = false
        release.snapTo(restPx)
        state.contentOffsetPx = restPx
    }
    LaunchedEffect(triageCancelled) {
        if (!triageCancelled || state.previewing) return@LaunchedEffect
        if (state.holding && !state.pulling && !closing) {
            launchClose(HomePullCloseKind.TriageCancelled)
        }
        latestTriageCancelConsumed()
    }
    LaunchedEffect(refreshing, blocked, failed, partial, triageFollowPending, triageFollow, triageRunning, triageTip, triageFailed, triageCancelled, successHoldDone, motionSettled) {
        if (refreshing) {
            if (closing) {
                // 新一轮刷新接手：收起让位，保留按住；收起结束后判定重跑，按住却没停到位的补停开。
                motionJobs.close?.cancel()
                return@LaunchedEffect
            }
            sawTriageRunning = false
            successHoldToken = 0
            successHoldDone = false
            state.awaitingTriage = false
            state.triageLabel = null
            state.showTriageSettled = false
            state.showTriageFailed = false
            when (
                homePullAutoHold(
                    manualRefresh = state.manualRefresh,
                    holding = state.holding,
                    previewing = state.previewing,
                    pulling = state.pulling,
                    rawPx = rawPx,
                    atTop = atTop(),
                )
            ) {
                HomePullAutoHold.ParkNow -> {
                    state.capsulePinned = false
                    state.holding = true
                    launchPark(state.contentOffsetPx)
                }
                HomePullAutoHold.ShowWithoutShift -> {
                    state.capsulePinned = true
                    state.manualRefresh = false
                    state.holding = true
                }
                HomePullAutoHold.None -> if (shouldResumePark()) launchPark(state.contentOffsetPx)
            }
            return@LaunchedEffect
        }
        if (!refreshing && state.holding && !state.previewing && (rawPx > 0f || state.pulling)) {
            rawPx = 0f
            state.pulling = false
        }
        if (!refreshing && !state.holding && !state.pulling && !state.previewing && !state.scripted &&
            rawPx <= 0f && state.contentOffsetPx > 1f
        ) {
            state.contentOffsetPx = 0f
            state.pastThreshold = false
        }
        if (shouldResumePark()) launchPark(state.contentOffsetPx)
        val standaloneHold = homePullStandaloneTriageHold(
            enabled = latestEnabled,
            followPending = latestTriageFollowPending,
            follow = latestTriageFollow,
            running = latestTriageRunning,
            tip = latestTriageTip,
            failed = latestTriageFailed,
            holding = state.holding,
            pulling = state.pulling,
            previewing = state.previewing,
            closing = closing,
            rawPx = rawPx,
            atTop = atTop(),
        )
        if (standaloneHold != HomePullAutoHold.None) {
            state.manualRefresh = false
            state.holding = true
            state.succeeded = false
            state.awaitingTriage = true
            state.triageLabel = latestTriageTip
                ?: com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.RUNNING
            successHoldToken = 0
            successHoldDone = true
            when (standaloneHold) {
                HomePullAutoHold.ParkNow -> {
                    state.capsulePinned = false
                    launchPark(state.contentOffsetPx)
                }
                HomePullAutoHold.ShowWithoutShift -> state.capsulePinned = true
                HomePullAutoHold.None -> Unit
            }
        }
        val blockedNow = latestBlocked
        val cancelledNow = latestCancelled
        val failedNow = latestFailed
        val partialNow = latestPartial
        if (latestTriageCancelled) return@LaunchedEffect
        val canClose = state.holding && !state.previewing && !state.pulling && rawPx <= 0f && !closing
        if (!canClose) {
            if (cancelledNow) latestCancelConsumed()
            if (blockedNow) latestBlockedConsumed()
            // 上一轮还没收住时留着这一轮的结果；根本没有胶囊可收时丢掉，免得下一次胶囊报旧结果。
            if (!state.holding && !closing) {
                if (failedNow) latestFailedConsumed()
                if (partialNow) latestPartialConsumed()
            }
            return@LaunchedEffect
        }
        val kind = homePullCloseKind(cancelledNow, blockedNow, failedNow, partialNow)
        if (kind != HomePullCloseKind.Success && kind != HomePullCloseKind.PartialSuccess) {
            launchClose(kind)
            if (cancelledNow) latestCancelConsumed()
            if (blockedNow) latestBlockedConsumed()
            if (failedNow) latestFailedConsumed()
            if (partialNow) latestPartialConsumed()
            return@LaunchedEffect
        }
        if (kind == HomePullCloseKind.PartialSuccess && !successHoldDone) {
            state.showPartialSuccess = true
        }
        if (latestTriageRunning) sawTriageRunning = true
        val tip = latestTriageTip
        if (tip != null) state.triageLabel = tip
        val triageWindow = latestTriageFollowPending || latestTriageFollow || sawTriageRunning || tip != null || latestTriageFailed
        if (!triageWindow) {
            // 分流已在后台结束、跟随旗标已清掉时，界面没看见 running 的上升沿。
            // 胶囊已经停在分流阶段就按分流成功收，否则仍是这次刷新成功。
            val idleClose = homePullCloseAfterTriageFollow(state.awaitingTriage)
            if (idleClose == HomePullCloseKind.TriageDone) {
                state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.SUCCEEDED
            }
            val settledClose = if (
                idleClose == HomePullCloseKind.Success && (partialNow || state.showPartialSuccess)
            ) {
                HomePullCloseKind.PartialSuccess
            } else {
                idleClose
            }
            launchClose(settledClose)
            if (partialNow) latestPartialConsumed()
            return@LaunchedEffect
        }
        if (!successHoldDone) {
            if (successHoldToken == 0) successHoldToken = 1
            return@LaunchedEffect
        }
        if (latestTriageFollowPending && tip == null && !latestTriageFailed && !sawTriageRunning) {
            return@LaunchedEffect
        }
        if (!latestTriageFollow && !sawTriageRunning && tip == null && !latestTriageFailed) {
            launchClose(
                if (partialNow || state.showPartialSuccess) {
                    HomePullCloseKind.PartialSuccess
                } else {
                    HomePullCloseKind.Success
                },
                skipHold = true,
            )
            if (partialNow) latestPartialConsumed()
            return@LaunchedEffect
        }
        state.succeeded = false
        state.showPartialSuccess = false
        state.awaitingTriage = true
        if (latestTriageFailed) {
            state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.FAILED
            launchClose(HomePullCloseKind.TriageFailed)
            sawTriageRunning = false
            latestTriageFailureConsumed()
            if (partialNow) latestPartialConsumed()
            return@LaunchedEffect
        }
        if (tip != null || (latestTriageFollow && !sawTriageRunning)) {
            return@LaunchedEffect
        }
        if (sawTriageRunning && !latestTriageRunning) {
            state.triageLabel = com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.SUCCEEDED
            launchClose(HomePullCloseKind.TriageDone)
            sawTriageRunning = false
            if (partialNow) latestPartialConsumed()
            return@LaunchedEffect
        }
    }
    val connection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!latestEnabled || state.scripted || state.holding || source != NestedScrollSource.UserInput) return Offset.Zero
                if (rawPx > 0f && available.y < 0f) {
                    val eat = available.y.coerceAtLeast(-rawPx)
                    rawPx += eat
                    val shown = dampHomePull(rawPx, rubberPx)
                    state.contentOffsetPx = shown
                    state.pulling = shown > 0f
                    state.pastThreshold = homePullShouldRefresh(shown, thresholdPx)
                    return Offset(0f, eat)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!latestEnabled || latestRefreshing || state.scripted || state.holding || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                val atTop = listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset <= 0
                if (atTop && available.y > 0f) {
                    rawPx += available.y
                    val shown = dampHomePull(rawPx, rubberPx)
                    state.contentOffsetPx = shown
                    state.pulling = true
                    state.pastThreshold = homePullShouldRefresh(shown, thresholdPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPx <= 0f || state.holding) return Velocity.Zero
                val shown = dampHomePull(rawPx, rubberPx)
                val past = homePullShouldRefresh(shown, thresholdPx)
                rawPx = 0f
                state.pulling = false
                state.pastThreshold = false
                if (!(past && latestEnabled && !latestRefreshing && !state.previewing)) {
                    release.snapTo(shown)
                    release.animateTo(0f, PullRefreshReboundSpec) { state.contentOffsetPx = value }
                    state.contentOffsetPx = 0f
                    return available
                }
                state.holding = true
                state.manualRefresh = true
                if (latestDryRun) {
                    state.previewing = true
                } else {
                    state.pullsReleased++
                    latestRefresh()
                }
                val park = launchPark(shown)
                if (latestDryRun) {
                    park.join()
                    val until = SystemClock.uptimeMillis() + HomePullHoldMs
                    while (SystemClock.uptimeMillis() < until && !state.cancelPreview) delay(32)
                    finishDryRun(state.cancelPreview, latestPullPreview)
                }
                return available
            }
        }
    }
    return Modifier.nestedScroll(connection) to state
}

@Composable
internal fun HomePullStatusRow(
    state: HomePullRefreshStore,
    refreshing: Boolean,
    onStop: () -> Unit,
    onCancelTriage: () -> Unit,
    canStop: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { HomePullThreshold.toPx() }
    val settled = ((state.succeeded || state.showPartialSuccess) && !state.awaitingTriage) ||
        state.showCancelled || state.showCooldown ||
        state.showRefreshFailed || state.showTriageSettled || state.showTriageFailed ||
        state.showTriageCancelled
    val waitingForPriorTask = state.awaitingTriage &&
        !settled &&
        state.triageLabel == com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.WAITING_BEHIND_OTHER_TASK
    val busy = (refreshing || state.previewing || state.holding) && !settled
    val spin = rememberPullRefreshSpinDegrees()
    val latestSettled by rememberUpdatedState(settled)
    val latestBusy by rememberUpdatedState(busy)
    // 转角每帧都变，只在图标绘制层读，不让胶囊跟着下拉位移和转圈每帧重组。
    val iconTurns: () -> Float = remember(state, spin, thresholdPx) {
        {
            when {
                latestSettled -> 0f
                latestBusy -> spin.value
                else -> (state.contentOffsetPx / thresholdPx).coerceIn(0f, 1f) * 270f
            }
        }
    }
    val label = when {
        state.showTriageCancelled -> com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy.CANCELLED
        state.showTriageFailed -> state.triageLabel ?: "分流失败"
        state.showRefreshFailed -> "刷新失败"
        state.awaitingTriage -> state.triageLabel ?: "正在刷新分流"
        state.showPartialSuccess -> "部分刷新成功"
        state.succeeded -> "刷新成功"
        state.showTriageSettled -> state.triageLabel ?: "分流刷新成功"
        state.showCancelled -> "刷新已取消"
        state.showCooldown -> "已在 1 分钟内刷新"
        state.holding && state.manualRefresh -> "正在刷新"
        state.holding || (refreshing && !state.manualRefresh) -> "自动刷新中"
        state.previewing && state.manualRefresh -> "正在刷新"
        state.previewing -> "自动刷新中"
        refreshing && state.manualRefresh -> "正在刷新"
        refreshing -> "自动刷新中"
        state.pastThreshold -> "松手刷新"
        else -> "下拉刷新"
    }
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = state.capsuleAlpha },
        contentAlignment = Alignment.Center,
    ) {
        val glowHostAlpha = remember(state) { { state.capsuleAlpha } }
        CompositionLocalProvider(
            LocalTopBarButtonFrostedScrim provides topBarButtonFrostedScrimAlpha(),
            // 光晕画在独立层，不吃外层 graphicsLayer 的透明度。淡出时乘同一份 alpha。
            LocalUnifiedInteractiveChromeHostAlpha provides glowHostAlpha,
        ) {
            UnifiedCapsuleButton(
                onClick = {
                    if (!canStop) return@UnifiedCapsuleButton
                    when {
                        state.previewing -> state.cancelPreview = true
                        state.awaitingTriage -> onCancelTriage()
                        else -> onStop()
                    }
                },
                icon = when {
                    state.showCancelled || state.showTriageCancelled ||
                        state.showRefreshFailed || state.showTriageFailed -> Icons.Default.Close
                    state.showCooldown -> Icons.Default.Schedule
                    state.showPartialSuccess && !state.awaitingTriage -> Icons.Default.SyncProblem
                    state.succeeded || state.showTriageSettled -> Icons.Default.Check
                    waitingForPriorTask -> Icons.Filled.HourglassTop
                    else -> Icons.Default.Refresh
                },
                text = label,
                fullHeightLabelSwap = true,
                iconRotationZ = iconTurns,
                iconTint = if (
                    state.showCancelled || state.showTriageCancelled ||
                    state.showRefreshFailed || state.showTriageFailed
                ) {
                    unifiedDestructiveActionColor()
                } else {
                    scheme.primary
                },
                trailingIcon = if (canStop && !settled) Icons.Default.Close else null,
                trailingIconTint = unifiedDestructiveActionColor(),
                cliId = "home.refresh.cancel".takeIf { canStop },
            )
        }
    }
}
