package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.core.motion.childPaneEntersFromBelow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 大屏右栏换 L2：旧 L2 和它上面压着的各层（L3 及更深）按切栏同一条行程一起离场，新 L2 同时进来。
 * 方向用两个入口在 [EntryAnchorStore] 里的上下位置。播完后离场的层停在透明里，由 [leave] 的收尾撤掉；
 * 同一层之后重新打开才显示，所以撤掉时的收回动画看不见。
 */
@Stable
class FluxPaneGroupLeaveCoordinator {
    internal var generation by mutableIntStateOf(0)
        private set
    internal var active by mutableStateOf(false)
        private set
    internal var layers: Set<Any> = emptySet()
        private set
    internal var incoming: Any? = null
        private set
    internal var fromBelow: Boolean = true
        private set
    internal val exitShift = mutableFloatStateOf(0f)
    internal val enterShift = mutableFloatStateOf(0f)
    private val leftAt = mutableStateMapOf<Any, Int>()
    private var directionPending = false
    private var ready: () -> Boolean = { true }
    private var onLeft: (() -> Unit)? = null

    /**
     * [layers] 随旧 L2 离场；[incoming] 是这次新打开、要按行程进来的层（新内容在已开着的层里换页时为 null）。
     * [readyWhen] 为真时新内容已经在位，两段同时起步；[onLeft] 在离场播完时撤掉 [layers]。
     */
    fun leave(
        layers: Set<Any>,
        incoming: Any?,
        fromKey: String?,
        toKey: String?,
        readyWhen: () -> Boolean,
        onLeft: () -> Unit,
    ) {
        finishNow()
        val fromY = fromKey?.let { EntryAnchorStore.centerY(it) }
        val toY = toKey?.let { EntryAnchorStore.centerY(it) }
        fromBelow = if (fromY != null && toY != null) childPaneEntersFromBelow(fromY, toY) else true
        this.layers = layers
        this.incoming = incoming
        this.ready = readyWhen
        this.onLeft = onLeft
        directionPending = true
        exitShift.floatValue = 0f
        enterShift.floatValue = if (fromBelow) 1f else -1f
        generation++
        active = true
    }

    fun isLeaving(layer: Any): Boolean = active && layer in layers

    fun isIncoming(layer: Any): Boolean = active && incoming == layer

    /** 新内容落在已开着的层里换页时，那一次换页按这次离场的方向走。只给一次。 */
    fun consumeDirection(): Boolean? {
        if (!active || !directionPending) return null
        directionPending = false
        return fromBelow
    }

    internal fun leftGeneration(layer: Any): Int = leftAt[layer] ?: 0

    internal fun isReady(): Boolean = ready()

    internal fun finish(ticket: Int) {
        if (ticket != generation || !active) return
        layers.forEach { leftAt[it] = ticket }
        active = false
        directionPending = false
        val done = onLeft
        onLeft = null
        done?.invoke()
    }

    /** 上一段还没播完又换了：上一段立刻收尾，离场的层直接停在透明里。 */
    internal fun finishNow() = finish(generation)
}

private class FluxPaneGroupMemberStore {
    var openedAt = -1
    var wasOpen = false
}

/** 播放离场 / 进场。放在右栏里；右栏卸掉时立刻收尾，不让离场的层停在半路。 */
@Composable
fun FluxPaneGroupLeaveHost(group: FluxPaneGroupLeaveCoordinator) {
    val ticket = group.generation
    LaunchedEffect(ticket) {
        if (!group.active) return@LaunchedEffect
        withTimeoutOrNull(FluxPaneGroupReadyTimeoutMs) {
            snapshotFlow { group.isReady() }.first { it }
        }
        val spec = columnSwitchSpec()
        val exitTo = if (group.fromBelow) -1f else 1f
        coroutineScope {
            launch {
                animate(group.exitShift.floatValue, exitTo, animationSpec = spec) { value, _ ->
                    if (ticket == group.generation) group.exitShift.floatValue = value
                }
            }
            launch {
                animate(group.enterShift.floatValue, 0f, animationSpec = spec) { value, _ ->
                    if (ticket == group.generation) group.enterShift.floatValue = value
                }
            }
        }
        group.finish(ticket)
    }
    DisposableEffect(group) { onDispose { group.finishNow() } }
}

/**
 * 右栏里的一层。[layer] 是层身份，[open] 是这层此刻是否打开。
 * 离场中跟着行程走；离场播完后停在透明里，直到这层重新打开；新打开的那层按进场行程走。
 */
@Composable
fun Modifier.fluxPaneGroupMember(group: FluxPaneGroupLeaveCoordinator, layer: Any, open: Boolean): Modifier {
    val member = remember { FluxPaneGroupMemberStore() }
    val generation = group.generation
    if (open && !member.wasOpen) member.openedAt = generation
    member.wasOpen = open
    return this.then(
        Modifier.fluxColumnTravelBy {
            val leaving = group.active && layer in group.layers && member.openedAt < group.generation
            when {
                leaving -> group.exitShift.floatValue
                group.leftGeneration(layer) > member.openedAt -> 1f
                group.active && group.incoming == layer && member.openedAt == group.generation ->
                    group.enterShift.floatValue
                else -> 0f
            }
        },
    )
}

private const val FluxPaneGroupReadyTimeoutMs = 600L
