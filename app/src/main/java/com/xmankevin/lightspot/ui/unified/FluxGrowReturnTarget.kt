package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
/** 点下时的新鲜记录已经过期时，仍从这张卡此刻的位置长出来，而不是整页突然铺满。 */
internal fun openedAnchorSource(key: String? = FluxGrowOriginStore.openedAnchorKey): FluxGrowSource? {
    if (key == null) return null
    val rect = EntryAnchorStore.liveRect(key) ?: EntryAnchorStore.rect(key) ?: return null
    val radii = EntryAnchorStore.radii(key)
    return FluxGrowSource(
        rect = rect,
        topLeft = radii?.getOrNull(0) ?: -1f,
        topRight = radii?.getOrNull(1) ?: -1f,
        bottomRight = radii?.getOrNull(2) ?: -1f,
        bottomLeft = radii?.getOrNull(3) ?: -1f,
    )
}

private fun rootWindow(page: Rect): Rect {
    // 只用层的布局宽高。page.bottom 含位移，一次向下收回会把窗口拉高，后面的卡全被判成在屏幕下方。
    return Rect(0f, 0f, page.width.coerceAtLeast(1f), page.height.coerceAtLeast(1f))
}

internal data class OpenedReturnPlacement(
    val rect: Rect,
    val onScreen: Boolean,
    val viewport: Rect,
    val screen: Rect,
    /** 已经按列表顺序定好的离开方向；为 null 时按记录和几何判断。 */
    val exitSide: com.xmankevin.lightspot.core.motion.OffscreenSide? = null,
)

/**
 * 还和这一栏相交就缩回卡片。滑出后按离开的一侧飞，不跟着被复用到屏幕下方的节点。
 * 列表卸掉时节点会空，但点下时记下的矩形还在屏幕里，这时也缩回去，不能默认向下飞。
 */
internal fun openedReturnPlacement(
    pageInWindow: Rect,
    toPortrait: Boolean,
    key: String? = FluxGrowOriginStore.openedAnchorKey,
): OpenedReturnPlacement? {
    if (key == null) return null
    val live = EntryAnchorStore.liveRect(key)
    val stored = EntryAnchorStore.rect(key)
    val probe = stored ?: live ?: return null
    if (pageInWindow.width < 1f || pageInWindow.height < 1f || probe.width < 1f) return null
    // 从窗口原点盖到这一页的右下角。左栏卡片的横坐标在子页左边，也算在屏幕里。
    val screen = Rect(
        0f,
        0f,
        pageInWindow.right.coerceAtLeast(pageInWindow.width),
        pageInWindow.bottom.coerceAtLeast(pageInWindow.height),
    )
    val ownList = EntryAnchorStore.viewportFor(key)
    val leftColumn = Rect(0f, pageInWindow.top, pageInWindow.left.coerceAtLeast(1f), pageInWindow.bottom)
    val entryInThisPane = pageInWindow.left > 1f && probe.center.x >= pageInWindow.left - 1f
    // 落点用这张卡自己的列表。子栏里的推理行留在子栏，父栏卡片才落到父栏。
    val viewport = ownList ?: if (toPortrait) {
        screen
    } else if (entryInThisPane) {
        pageInWindow
    } else {
        leftColumn
    }
    val storedFresh = stored != null && EntryAnchorStore.isCurrent(key)
    if (live == null && !storedFresh) {
        // 转屏后这张卡在新方向里一直没组合：旧矩形是另一个方向的坐标，不能拿来缩回。
        // 按列表顺序判断它在可视区上方还是下方，横向位置和宽度照这一列此刻的卡。
        val side = EntryAnchorStore.orderSide(key)
        val row = EntryAnchorStore.listIdOf(key)?.let { EntryAnchorStore.rowTemplate(it) }
        if (side != null && row != null) {
            val height = probe.height.coerceAtLeast(1f)
            val top = if (side == com.xmankevin.lightspot.core.motion.OffscreenSide.Above) {
                viewport.top - height
            } else {
                viewport.bottom
            }
            return OpenedReturnPlacement(
                rect = Rect(row.left, top, row.right, top + height),
                onScreen = false,
                viewport = viewport,
                screen = screen,
                exitSide = side,
            )
        }
    }
    // 节点还在屏幕里，就是这张卡现在的位置。不要用滑出前留下的旧矩形把它判成向下飞。
    val liveOnScreen = live != null && (live.overlaps(screen) || ownList?.overlaps(live) == true)
    val storedOnScreen = storedFresh && stored.overlaps(screen)
    val inOwnList = storedFresh && ownList?.overlaps(stored) == true
    val onScreen = liveOnScreen || storedOnScreen || inOwnList
    val rect = restoreParentColumnX(
        key,
        when {
            liveOnScreen -> live
            storedFresh -> stored
            else -> stored ?: live
        } ?: return null,
    )
    return OpenedReturnPlacement(rect, onScreen, viewport, screen)
}

/** 父栏卡片的横坐标如果被写进了子栏，收回会只剩上下缩放。拉回这张卡还在父栏里时的左缘。 */
private fun restoreParentColumnX(key: String, rect: Rect): Rect {
    val id = EntryAnchorStore.listIdOf(key) ?: return rect
    if (
        id != EntryAnchorStore.LIST_HOME &&
        id != EntryAnchorStore.LIST_PODCAST &&
        id != EntryAnchorStore.LIST_SETTINGS
    ) {
        return rect
    }
    val column = EntryAnchorStore.viewportFor(key) ?: return rect
    if (rect.center.x in column.left - 1f..column.right + 1f) return rect
    val width = rect.width.coerceAtLeast(1f)
    val x = (EntryAnchorStore.restLeft(key) ?: column.left)
        .coerceIn(column.left, (column.right - width).coerceAtLeast(column.left))
    return Rect(x, rect.top, x + width, rect.bottom)
}

/** 矩形已经整块离开可视区时，以它相对这一栏的位置为准，不用之前记下的另一侧。 */
private fun returnExitSide(key: String, rect: Rect, viewport: Rect): com.xmankevin.lightspot.core.motion.OffscreenSide? {
    val geometric = when {
        rect.bottom <= viewport.top + 1f -> com.xmankevin.lightspot.core.motion.OffscreenSide.Above
        rect.top >= viewport.bottom - 1f -> com.xmankevin.lightspot.core.motion.OffscreenSide.Below
        else -> null
    }
    return geometric ?: EntryAnchorStore.exitSide(key)
}

internal fun flightRectForOpenedAnchor(
    pageInWindow: Rect,
    toPortrait: Boolean,
    key: String? = FluxGrowOriginStore.openedAnchorKey,
): Rect? {
    if (key == null) return null
    val place = openedReturnPlacement(pageInWindow, toPortrait, key) ?: return null
    val flown = com.xmankevin.lightspot.core.motion.returnFlightRect(
        entry = place.rect,
        attached = place.onScreen,
        viewport = place.viewport,
        toPortrait = toPortrait,
        screen = place.screen,
        exitSide = place.exitSide ?: if (EntryAnchorStore.isCurrent(key)) {
            returnExitSide(key, place.rect, place.viewport)
        } else {
            EntryAnchorStore.exitSide(key)
        },
    )
    return flown
}

internal fun retargetReturnSource(grow: FluxGrowCoordinator, toPortrait: Boolean) {
    val current = grow.source
    // 有层身份的层只认自己打开时的入口；全局最近入口是后来点开的那张卡，借过来会飞去别的页。
    val key = grow.boundKey
        ?: (if (grow.anchorIdentity == null) FluxGrowOriginStore.openedAnchorKey else null)
    if (key == null) {
        logReturnTarget("no-key", null, null, null)
        return
    }
    val place = openedReturnPlacement(grow.bounds.rect, toPortrait, key)
    val live = EntryAnchorStore.liveAnchor(key)
    val liveBounds = EntryAnchorStore.liveRect(key)
    val liveHere = place?.onScreen == true && live != null && liveBounds != null && liveBounds.overlaps(place.viewport)
    // 还在眼前的节点才跟着走。滑到屏幕外或被复用到下方的节点不跟，否则会一直向下飞。
    if (liveHere && current != null && current.holds(live)) {
        logReturnTarget("follow-live-kept", key, place, liveBounds)
        return
    }
    if (liveHere) {
        grow.source = restingGrowSource(place.rect, current, key, live)
        logReturnTarget("follow-live", key, place, liveBounds)
        return
    }
    val target = if (place != null && place.onScreen) {
        place.rect
    } else {
        flightRectForOpenedAnchor(grow.bounds.rect, toPortrait, key)
    }
    if (target == null) {
        logReturnTarget("no-target", key, place, liveBounds)
        return
    }
    grow.source = restingGrowSource(target, current, key, anchor = null)
    logReturnTarget(if (place?.onScreen == true) "shrink-stored" else "fly-offscreen", key, place, liveBounds, target)
}

/** 收回落到哪里：入口没对上时，从这一行看出是没有入口、入口不在屏上，还是按记录飞出。 */
private fun logReturnTarget(
    decision: String,
    key: String?,
    place: OpenedReturnPlacement?,
    liveBounds: Rect?,
    target: Rect? = place?.rect,
) {
    android.util.Log.i(
        RETURN_LOG_TAG,
        "returnTarget decision=$decision key=$key onScreen=${place?.onScreen} " +
            "live=${liveBounds?.toShortString()} target=${target?.toShortString()} " +
            "viewport=${place?.viewport?.toShortString()} exitSide=${place?.exitSide} " +
            "current=${key?.let { EntryAnchorStore.isCurrent(it) }}",
    )
}

private fun Rect.toShortString(): String = "[${left.toInt()},${top.toInt()},${right.toInt()},${bottom.toInt()}]"

private const val RETURN_LOG_TAG = "LightSpot/FluxReturn"

/**
 * 收回起步那一帧，底下的列表可能刚被揭开、入口卡还没组合上。收回照常开始，
 * 之后几帧里入口卡一登记就改落到它身上，不再按旧位置或屏外方向飞。
 */
internal suspend fun followLateReturnAnchor(grow: FluxGrowCoordinator, toPortrait: () -> Boolean) {
    val key = grow.boundKey ?: return
    if (grow.source?.followsLiveAnchor == true) return
    repeat(LATE_RETURN_ANCHOR_FRAMES) { frame ->
        androidx.compose.runtime.withFrameNanos { }
        if (EntryAnchorStore.liveAnchor(key) != null) {
            android.util.Log.i(RETURN_LOG_TAG, "lateAnchor key=$key frame=${frame + 1}")
            retargetReturnSource(grow, toPortrait())
            return
        }
    }
    android.util.Log.i(RETURN_LOG_TAG, "lateAnchor missing key=$key frames=$LATE_RETURN_ANCHOR_FRAMES")
}

private const val LATE_RETURN_ANCHOR_FRAMES = 6

/**
 * 打开之后转过屏、入口卡在新方向下还没量到：它多半被挤出了新可视区。先让所在列表滚到它，
 * 挂上之后再定落点。用户自己滑走的卡（本方向量过）不动列表，照旧从离开的那一侧飞出。
 */
internal suspend fun revealReturnEntryAfterRotation(grow: FluxGrowCoordinator) {
    val key = grow.boundKey ?: return
    if (EntryAnchorStore.isCurrent(key) || EntryAnchorStore.liveAnchor(key) != null) return
    if (!EntryAnchorStore.revealForReturn(key)) return
    repeat(REVEAL_SETTLE_FRAMES) {
        if (EntryAnchorStore.liveAnchor(key) != null && EntryAnchorStore.isCurrent(key)) return
        androidx.compose.runtime.withFrameNanos { }
    }
}

private const val REVEAL_SETTLE_FRAMES = 3

internal fun restingGrowSource(
    rect: Rect,
    current: FluxGrowSource?,
    key: String?,
    anchor: LayoutCoordinates?,
): FluxGrowSource {
    val radii = key?.let { EntryAnchorStore.radii(it) }
    return FluxGrowSource(
        rect = rect,
        topLeft = radii?.getOrNull(0) ?: current?.topLeft ?: -1f,
        topRight = radii?.getOrNull(1) ?: current?.topRight ?: -1f,
        bottomRight = radii?.getOrNull(2) ?: current?.bottomRight ?: -1f,
        bottomLeft = radii?.getOrNull(3) ?: current?.bottomLeft ?: -1f,
        fill = key?.let { EntryAnchorStore.fill(it) } ?: current?.fill ?: Color.Unspecified,
        shadowElevation = current?.shadowElevation ?: CardRestingShadowElevation,
        shadowAmbient = current?.shadowAmbient ?: CardShadowAmbientColor,
        shadowSpot = current?.shadowSpot ?: CardShadowSpotColor,
        anchor = anchor?.let { java.lang.ref.WeakReference(it) },
    )
}
