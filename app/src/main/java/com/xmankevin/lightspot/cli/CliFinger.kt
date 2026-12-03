package com.xmankevin.lightspot.cli

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs
/**
 * 在已登记命中点上注入真机手指：DOWN → 按住 →（开关再 MOVE）→ UP。
 * 按住等待必须在套接字线程，禁止堵主线程（否则动画播不出来）。
 */
object CliFinger {
    const val PressHoldMs = 320L
    const val MiniDoubleTapHoldMs = 48L
    const val MiniDoubleTapGapMs = 40L
    /** 须超过系统长按阈值（约 400ms），菜单才出。 */
    const val LongPressHoldMs = 520L
    const val MoveFrameMs = 16L
    const val SwipeSteps = 8
    /** 让只在滚动时出现的滑块露出来：正文高度的这一比例向上短滑。 */
    private const val RevealSwipeFraction = 0.1f
    /** 松手后等到按压光晕回弹完，下一指才按下。短于这个会叠在上一次形变上。 */
    const val MinSettleMs = UnifiedInteractiveChromeGlowReleaseMs.toLong()
    const val MissingHit = "缺少真实内容"
    const val Unwired = "未接线"
    /** 弹窗挡着时点卡会假成功；开文须先关掉弹窗。 */
    const val DialogBlocking = "有弹窗挡着，先 dialog.dismiss"
    private const val TAG = "LightSpotCli"

    fun missingReason(): String = MissingHit

    fun tap(id: String, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        val live = resolveOrMissing(id) ?: return "$MissingHit:$id"
        if (live.startsWith("podcast.select.")) {
            CliHitTargets.pinPodcastSelect(live)
        }
        if (live.startsWith("podcast.transport.play.")) {
            val onCard = revealPodcastPlay(live) ?: return "$MissingHit:$live"
            val cardView = CliHost.windowView ?: return Unwired
            val (px, py) = CliHumanPointer.tapPoint(onCard, CliHumanPointer.salt(live))
            Log.i(TAG, "tap id=$live asked=$id x=$px y=$py cx=${onCard.centerX()} cy=${onCard.centerY()}")
            injectSamples(cardView, CliHumanPointer.downSample(px, py), emptyList(), holdMs = PressHoldMs)
            Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
            return null
        }
        if (live.startsWith("home.heap.more.")) return tapHeapMore(live, settleMs)
        ensureVisible(live)
        val box = pressForTap(live) ?: revealOwnPress(live) ?: run {
            Log.i(
                TAG,
                "no press id=$live exclusive=${CliHitTargets.exclusivePress(live) != null} " +
                    "tappable=${CliHitTargets.tappable(live, CliWindowFrame.capture()) != null}",
            )
            return "$MissingHit:$live"
        }
        val view = CliHost.windowView ?: return Unwired
        val (x, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(live))
        Log.i(TAG, "tap id=$live asked=$id x=$x y=$y top=${box.top} bottom=${box.bottom}")
        injectSamples(view, CliHumanPointer.downSample(x, y), emptyList(), holdMs = PressHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    /**
     * 设置父栏里的行：按下和抬起是同一个点，中间不移动。
     * 有移动就会被列表当成滑动，点击进不了子页。
     */
    fun tapClick(id: String, x: Float, y: Float, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        CliListFling.waitScrollIdle()
        Thread.sleep(160)
        val view = CliHost.windowView ?: return Unwired
        Log.i(TAG, "tapClick id=$id x=$x y=$y")
        val downTime = SystemClock.uptimeMillis()
        val down = CliHumanPointer.downSample(x, y)
        CliMainThread.run { dispatch(view, android.view.MotionEvent.ACTION_DOWN, down, downTime) }
        Thread.sleep(64)
        CliMainThread.run {
            dispatch(view, android.view.MotionEvent.ACTION_UP, CliHumanPointer.upSample(x, y), downTime)
        }
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun pressPoint(x: Float, y: Float, holdMs: Long, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        val view = CliHost.windowView ?: return Unwired
        injectSamples(view, CliHumanPointer.downSample(x, y), emptyList(), holdMs = holdMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun doublePressPoint(x: Float, y: Float, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        val view = CliHost.windowView ?: return Unwired
        val down = CliHumanPointer.downSample(x, y)
        injectSamples(view, down, emptyList(), holdMs = MiniDoubleTapHoldMs)
        Thread.sleep(MiniDoubleTapGapMs)
        injectSamples(view, down, emptyList(), holdMs = MiniDoubleTapHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun dragPoint(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        fling: Boolean,
        settleMs: Long = CliSettingsArrive.stepMs(),
    ): String? {
        checkOffMain()
        waitUntilInteractive()
        val view = CliHost.windowView ?: return Unwired
        val moves = CliHumanPointer.movePath(startX, startY, endX, endY, SwipeSteps, 1, fling)
        injectSamples(view, CliHumanPointer.downSample(startX, startY), moves, holdMs = 0L)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun typeIntoFocus(text: String, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        val ok = CliMainThread.run {
            val view = CliHost.windowView ?: return@run false
            val focused = view.findFocus() ?: view
            val ic = focused.onCreateInputConnection(android.view.inputmethod.EditorInfo())
            ic?.commitText(text, 1) == true
        }
        if (!ok) return "$MissingHit:ime"
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    /**
     * 两下都短于长按，第二下抬起距第一下抬起在迷你播放器双击窗（300ms）内。
     * 普通 [tap] 按住 320ms，两下命令拼不出这个窗口。
     */
    fun doubleTap(id: String, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        val live = resolveOrMissing(id) ?: return "$MissingHit:$id"
        ensureVisible(live)
        val box = pressForTap(live) ?: return "$MissingHit:$live"
        val view = CliHost.windowView ?: return Unwired
        val (x, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(live))
        Log.i(TAG, "doubleTap id=$live asked=$id x=$x y=$y")
        val down = CliHumanPointer.downSample(x, y)
        injectSamples(view, down, emptyList(), holdMs = MiniDoubleTapHoldMs)
        Thread.sleep(MiniDoubleTapGapMs)
        injectSamples(view, down, emptyList(), holdMs = MiniDoubleTapHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun longPress(id: String, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        val live = resolveOrMissing(id) ?: return "$MissingHit:$id"
        ensureVisible(live)
        val box = pressForTap(live) ?: return "$MissingHit:$live"
        val view = CliHost.windowView ?: return Unwired
        val (x, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(live))
        Log.i(TAG, "longPress id=$live asked=$id x=$x y=$y")
        injectSamples(view, CliHumanPointer.downSample(x, y), emptyList(), holdMs = LongPressHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun swipe(
        id: String,
        fraction: Float,
        vertical: Boolean = false,
        settleMs: Long = CliSettingsArrive.stepMs(),
    ): String? {
        checkOffMain()
        waitUntilInteractive()
        val live = resolveOrMissing(id) ?: return "$MissingHit:$id"
        ensureVisible(live)
        val box = waitForOnScreen(live) ?: return "$MissingHit:$live"
        val view = CliHost.windowView ?: return Unwired
        val (startX, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(live))
        val endX = if (vertical) startX else startX + (box.right - box.left) * fraction
        val endY = if (vertical) y + (box.bottom - box.top) * fraction else y
        val moves = CliHumanPointer.movePath(startX, y, endX, endY, SwipeSteps, CliHumanPointer.salt(live), fling = false)
        Log.i(TAG, "swipe id=$live asked=$id fraction=$fraction vertical=$vertical start=$startX,$y end=$endX,$endY")
        injectSamples(view, CliHumanPointer.downSample(startX, y), moves, holdMs = 0L)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun swipeSlider(id: String, fraction: Float, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        ensureVisible(id)
        val box = waitForOnScreen(id) ?: return "$MissingHit:$id"
        val view = CliHost.windowView ?: return Unwired
        val y = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(id)).second
        val startX = box.left + 8f
        val endX = box.left + (box.right - box.left) * fraction.coerceIn(0f, 1f)
        val moves = CliHumanPointer.movePath(startX, y, endX, y, SwipeSteps, CliHumanPointer.salt(id), fling = false)
        Log.i(TAG, "swipeSlider id=$id fraction=$fraction start=$startX end=$endX y=$y")
        injectSamples(view, CliHumanPointer.downSample(startX, y), moves, holdMs = PressHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    /**
     * 竖向快速定位：滑块只在滚动时出现，没露出来就先在 [revealId] 上短滑一下；
     * 再按住滑块中心拖到轨道 [trackId] 上 [fraction] 处（滑块中心可达范围按轨道高减滑块高换算）。
     */
    fun dragAlongTrack(
        handleId: String,
        trackId: String,
        fraction: Float,
        revealId: String?,
        settleMs: Long = CliSettingsArrive.stepMs(),
    ): String? {
        checkOffMain()
        waitUntilInteractive()
        val view = CliHost.windowView ?: return Unwired
        if (!isOnScreen(handleId) && revealId != null) {
            val reveal = waitForOnScreen(revealId) ?: return "$MissingHit:$revealId"
            val x = reveal.centerX()
            val y = (reveal.top + reveal.bottom) / 2f
            val endY = y - (reveal.bottom - reveal.top) * RevealSwipeFraction
            val moves = CliHumanPointer.movePath(x, y, x, endY, SwipeSteps, CliHumanPointer.salt(revealId), fling = false)
            injectSamples(view, CliHumanPointer.downSample(x, y), moves, holdMs = 0L)
        }
        val handle = waitForOnScreen(handleId) ?: return "$MissingHit:$handleId"
        val track = waitForOnScreen(trackId) ?: return "$MissingHit:$trackId"
        val startX = handle.right - (track.right - track.left) / 2f
        val startY = (handle.top + handle.bottom) / 2f
        val handleHeight = handle.bottom - handle.top
        val endY = track.top + handleHeight / 2f +
            (track.bottom - track.top - handleHeight).coerceAtLeast(0f) * fraction.coerceIn(0f, 1f)
        val moves = CliHumanPointer.movePath(startX, startY, startX, endY, SwipeSteps, CliHumanPointer.salt(handleId), fling = false)
        Log.i(TAG, "dragAlongTrack id=$handleId fraction=$fraction start=$startX,$startY endY=$endY")
        injectSamples(view, CliHumanPointer.downSample(startX, startY), moves, holdMs = PressHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun type(id: String, text: String, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        tap(id, settleMs = MinSettleMs)?.let { return it }
        val ok = CliMainThread.run {
            val view = CliHost.windowView ?: return@run false
            val focused = view.findFocus() ?: view
            val ic = focused.onCreateInputConnection(android.view.inputmethod.EditorInfo())
            ic?.commitText(text, 1) == true
        }
        if (!ok) return "$MissingHit:ime:$id"
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun waitVisible(id: String, timeoutMs: Long = 2_000L): Boolean {
        checkOffMain()
        return waitForOnScreen(id, timeoutMs) != null
    }

    private fun resolveOrMissing(id: String): String? {
        val live = CliHitResolve.liveId(id)
        if (live != null && live != id) {
            Log.i(TAG, "resolve $id -> $live")
        }
        return live ?: id.takeUnless { it.endsWith(".") }
    }

    fun swipeSwitch(id: String, toOn: Boolean, settleMs: Long = CliSettingsArrive.stepMs()): String? {
        checkOffMain()
        waitUntilInteractive()
        ensureVisible(id)
        val box = waitForOnScreen(id) ?: return "$MissingHit:$id"
        val view = CliHost.windowView ?: return Unwired
        val (startX, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(id))
        val span = (box.right - box.left).coerceAtLeast(24f)
        val endX = if (toOn) startX + span else startX - span
        val moves = CliHumanPointer.movePath(startX, y, endX, y, SwipeSteps, CliHumanPointer.salt(id), fling = false)
        Log.i(TAG, "swipeSwitch id=$id toOn=$toOn start=$startX end=$endX y=$y")
        injectSamples(view, CliHumanPointer.downSample(startX, y), moves, holdMs = PressHoldMs)
        Thread.sleep(settleMs.coerceAtLeast(MinSettleMs))
        return null
    }

    fun waitForPrefix(prefix: String, timeoutMs: Long = 4_000L): Boolean {
        checkOffMain()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (CliHitTargets.firstIdPrefix(prefix) != null) return true
            Thread.sleep(32)
        }
        return CliHitTargets.firstIdPrefix(prefix) != null
    }

    /**
     * 播放键必须是选中那张卡上、自己还露出来的那一颗。
     * 键还在屏幕下方或被盖住时，按它离播客列表空档中线的距离送上来，不改去点另一张卡。
     */
    private fun revealPodcastPlay(id: String): CliHitTargets.Box? {
        for (attempt in 0 until 4) {
            val shown = CliHitTargets.podcastPlayPress(id, CliWindowFrame.capture())
            if (shown != null) return shown
            val button = CliHitTargets.get(id) ?: return null
            val viewport = CliHitTargets.viewport("podcast") ?: return null
            val lane = CliListFlingLane.open(viewport, "podcast")
            val before = button.centerY()
            val towardEnd = CliHitGeometry.scrollTowardEnd(before, lane.top, lane.bottom)
            val travel = CliHitGeometry.revealTravelPx(before, lane.top, lane.bottom)
            Log.i(
                TAG,
                "play into lane id=$id attempt=$attempt cy=$before lane=${lane.top}-${lane.bottom} " +
                    "towardEnd=$towardEnd travel=$travel",
            )
            if (CliListFling.page("podcast", towardEnd = towardEnd, travelPx = travel) != null) return null
            val after = CliHitTargets.get(id)?.centerY() ?: return null
            if (kotlin.math.abs(after - before) < 12f) break
        }
        return CliHitTargets.podcastPlayPress(id, CliWindowFrame.capture())
    }

    /**
     * 查看更多先整段送进列表空档，再点它自己的空区。
     * 贴在顶栏下或沉在屏幕底时，按它离空档中线的距离一次送过去，不来回蹭。
     */
    private fun tapHeapMore(id: String, settleMs: Long): String? {
        val box = bringHeapMoreIntoLane(id) ?: run {
            Log.i(
                TAG,
                "no press id=$id exclusive=${CliHitTargets.exclusivePress(id) != null} " +
                    "tappable=${CliHitTargets.tappable(id, CliWindowFrame.capture()) != null}",
            )
            return "$MissingHit:$id"
        }
        val view = CliHost.windowView ?: return Unwired
        val (x, y) = CliHumanPointer.tapPoint(box, CliHumanPointer.salt(id))
        Log.i(TAG, "tapHeapMore id=$id x=$x y=$y top=${box.top} bottom=${box.bottom}")
        tapClick(id, x, y, settleMs)
        if (!waitTopicHeapViewport(2_000L)) return "$MissingHit:list.viewport.topic_heap"
        return null
    }

    private fun bringHeapMoreIntoLane(id: String): CliHitTargets.Box? {
        repeat(4) {
            pressForTap(id)?.let { return it }
            val card = CliHitTargets.get(id) ?: return null
            val viewport = CliHitTargets.viewport("news") ?: return null
            val lane = CliListFlingLane.open(viewport, "news")
            val before = card.centerY()
            val towardEnd = CliHitGeometry.scrollTowardEnd(before, lane.top, lane.bottom)
            val travel = CliHitGeometry.revealTravelPx(before, lane.top, lane.bottom)
            Log.i(
                TAG,
                "heap more into lane id=$id cy=$before lane=${lane.top}-${lane.bottom} " +
                    "towardEnd=$towardEnd travel=$travel",
            )
            val missed = CliListFling.page("news", towardEnd = towardEnd, travelPx = travel)
            if (missed != null) return null
            val after = CliHitTargets.get(id)?.centerY()
            if (after != null && kotlin.math.abs(after - before) < 12f) return pressForTap(id)
        }
        return pressForTap(id)
    }

    /**
     * 目标自己的空区还没落进看得见的那一块时，按空区相对列表空档的位置小幅挪列表。
     */
    private fun revealOwnPress(id: String): CliHitTargets.Box? {
        val surface = scrollSurfaceFor(id) ?: return null
        repeat(6) {
            pressForTap(id)?.let { return it }
            val own = CliHitTargets.exclusivePress(id) ?: return null
            val viewport = CliHitTargets.viewport(surface)
            if (viewport != null) {
                val lane = CliListFlingLane.open(viewport, surface)
                val towardEnd = CliHitGeometry.scrollTowardEnd(own.centerY(), lane.top, lane.bottom)
                val missed = CliListFling.page(surface, towardEnd = towardEnd, travelFraction = 0.3f)
                if (missed != null) return null
            } else {
                Thread.sleep(40)
            }
        }
        return pressForTap(id)
    }

    /**
     * 按下区域是目标编号自己的空区，并且落在去掉遮挡后还看得见的那一块里。
     * 空区被别的按钮占满，或只剩被顶栏底栏盖住的部分，就返回 null。
     */
    private fun pressForTap(id: String): CliHitTargets.Box? {
        val frame = CliWindowFrame.capture()
        CliHitTargets.podcastTitlePress(id, frame)?.let { return it }
        val visible = CliHitTargets.tappable(id, frame) ?: return null
        return CliHitTargets.exclusivePressIn(id, visible)
    }

    private fun waitTopicHeapViewport(timeoutMs: Long): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (CliHitTargets.viewport("topic_heap") != null) return true
            Thread.sleep(32)
        }
        return CliHitTargets.viewport("topic_heap") != null
    }

    /** 播客卡片被底栏压住时才甩列表。播放键不走这里，选中后禁止再甩。 */
    private fun scrollSurfaceFor(id: String): String? = when {
        id.startsWith("podcast.transport.play") -> null
        id.startsWith("podcast.transport.") || id.startsWith("podcast.select.") -> "podcast"
        id.startsWith("home.heap.more.") -> "news"
        id.startsWith("debug.heap.") -> "settings_sub_lazy"
        id.startsWith("nav.settings.") && id != "nav.settings.back" -> "settings_main"
        else -> null
    }

    fun ensureVisible(id: String, surfaceContains: String? = null) {
        checkOffMain()
        val live = CliHitResolve.liveId(id) ?: id
        if (onScreen(live)) return
        if (id.endsWith(".") && CliHitResolve.isSatisfied(id)) return
        // 文章或播客全页盖在上面时，列表不在这一屏。甩列表会把手指划进这一页。
        if (pageCoversTheList(live)) return
        CliListFling.untilVisible(live, surfaceContains ?: scrollSurfaceFor(live))
    }

    /** 这一页自己的返回/收起钮已经在屏幕上，底下的列表就不能再甩。 */
    private fun pageCoversTheList(targetId: String): Boolean {
        if (targetId == "article.close" || targetId == "podcast.player.collapse") return false
        return onScreen("article.close") || onScreen("podcast.player.collapse")
    }

    fun waitUntilInteractive(timeoutMs: Long = 4_000L) {
        checkOffMain()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val frame = CliWindowFrame.capture()
            val ready = CliHost.activityResumed &&
                CliHost.windowHasFocus &&
                frame != null &&
                frame.attached &&
                frame.focused
            if (ready) return
            Thread.sleep(16)
        }
        Log.w(TAG, "window not interactive resumed=${CliHost.activityResumed} focus=${CliHost.windowHasFocus}")
    }

    /** 返回去掉 chrome 遮挡后的可点区域，tap 点落在其中；被顶栏/底栏压住时视为还没露出来。 */
    private fun waitForOnScreen(id: String, timeoutMs: Long = 2_000L): CliHitTargets.Box? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val live = CliHitResolve.liveId(id) ?: id
            CliHitTargets.tappable(live, CliWindowFrame.capture())?.let { return it }
            Thread.sleep(16)
        }
        val live = CliHitResolve.liveId(id) ?: id
        return CliHitTargets.tappable(live, CliWindowFrame.capture())
    }

    internal fun isOnScreen(id: String): Boolean {
        val live = CliHitResolve.liveId(id) ?: id
        return pressForTap(live) != null
    }

    private fun onScreen(id: String): Boolean = isOnScreen(id)

    internal fun checkOffMainForScroll() = checkOffMain()

    private fun checkOffMain() {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "真机点一下不得堵在主线程，否则按压和切页动画播不出来"
        }
    }

    internal fun injectFling(
        view: View,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        salt: Int = 0,
    ) {
        val frames = (durationMs / MoveFrameMs).toInt().coerceAtLeast(8)
        val moves = CliHumanPointer.movePath(startX, startY, endX, endY, frames, salt, fling = true)
        injectSamples(view, CliHumanPointer.downSample(startX, startY), moves, holdMs = 0L)
    }

    /**
     * 慢拖：缓入缓出走到终点，停住 [releaseHoldMs] 再抬手。停够 40ms 以上，列表读到的松手速度为零，不带惯性。
     */
    internal fun injectDrag(
        view: View,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        releaseHoldMs: Long,
        salt: Int = 0,
    ) {
        val frames = (durationMs / MoveFrameMs).toInt().coerceAtLeast(8)
        val moves = CliHumanPointer.movePath(startX, startY, endX, endY, frames, salt, fling = false)
        injectSamples(view, CliHumanPointer.downSample(startX, startY), moves, holdMs = 0L, holdBeforeUpMs = releaseHoldMs)
    }

    private fun injectSamples(
        view: View,
        down: CliHumanPointer.Sample,
        moves: List<CliHumanPointer.Sample>,
        holdMs: Long,
        holdBeforeUpMs: Long = 0L,
    ) {
        val downTime = SystemClock.uptimeMillis()
        CliMainThread.run { dispatch(view, MotionEvent.ACTION_DOWN, down, downTime) }
        if (holdMs > 0L) {
            val tremor = CliHumanPointer.holdTremor(down.x, down.y, down.x.toInt())
            val each = (holdMs / tremor.size.coerceAtLeast(1)).coerceAtLeast(16L)
            for (sample in tremor) {
                Thread.sleep(each)
                CliMainThread.run { dispatch(view, MotionEvent.ACTION_MOVE, sample, downTime) }
            }
            val leftover = holdMs - each * tremor.size
            if (leftover > 0L) Thread.sleep(leftover)
        }
        for (sample in moves) {
            CliMainThread.run { dispatch(view, MotionEvent.ACTION_MOVE, sample, downTime) }
            Thread.sleep(MoveFrameMs)
        }
        if (holdBeforeUpMs > 0L) Thread.sleep(holdBeforeUpMs)
        val up = moves.lastOrNull() ?: CliHumanPointer.upSample(down.x, down.y)
        CliMainThread.run {
            dispatch(view, MotionEvent.ACTION_UP, up.copy(pressure = CliHumanPointer.PressureUp), downTime)
        }
    }

    private fun dispatch(view: View, action: Int, sample: CliHumanPointer.Sample, downTime: Long) {
        val target = view.rootView ?: view
        val loc = IntArray(2)
        target.getLocationInWindow(loc)
        val x = sample.x - loc[0]
        val y = sample.y - loc[1]
        val props = arrayOf(
            PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            },
        )
        val coords = arrayOf(
            PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = sample.pressure
                size = sample.size
            },
        )
        val ev = MotionEvent.obtain(
            downTime,
            SystemClock.uptimeMillis(),
            action,
            1,
            props,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
        target.dispatchTouchEvent(ev)
        ev.recycle()
    }
}

object CliSwitchTap {
    fun needsOppositeFirst(@Suppress("UNUSED_PARAMETER") current: Boolean, @Suppress("UNUSED_PARAMETER") desired: Boolean): Boolean =
        false

    fun to(id: String, desired: Boolean, current: () -> Boolean): String? {
        val now = CliMainThread.run(current)
        android.util.Log.i("LightSpotCli", "switch $id now=$now desired=$desired once")
        return CliFinger.swipeSwitch(id, desired)
    }
}

object CliStepArrive {
    fun tab(index: Int, hitId: String): String? {
        val route = currentRoute()
        if (CliArrivePolicy.alreadyOnTab(route, index)) {
            android.util.Log.i("LightSpotCli", "arrive skip $hitId already $route")
            return null
        }
        CliFinger.tap(hitId)?.let { return it }
        val after = currentRoute()
        if (!after.startsWith("tab=$index")) return "${CliFinger.MissingHit}:$hitId"
        return null
    }

    fun currentRoute(): String = CliMainThread.run { CliHost.currentRoute?.invoke().orEmpty() }
}

object CliArticleMenu {
    fun ensureOpen(link: String? = null): String? {
        val wanted = link.orEmpty()
        if (menuOpen() && (wanted.isBlank() || alreadyOpenArticle(wanted))) return null
        if (wanted.isNotBlank() && !alreadyOpenArticle(wanted)) {
            CliArticleOpen.tap(mapOf("link" to wanted))?.let { return it }
        } else if (wanted.isBlank() && !articleChromeOpen()) {
            return "${CliFinger.MissingHit}:article.menu"
        }
        if (menuOpen()) return null
        return CliFinger.tap("article.menu")
    }

    private fun menuOpen(): Boolean = CliHitTargets.get("article.menu.favorite") != null

    private fun articleChromeOpen(): Boolean =
        CliHitTargets.get("article.menu") != null || CliHitTargets.get("article.close") != null
}

object CliArticleOpen {
    fun tap(args: Map<String, String>): String? {
        dialogBlockingError()?.let { return it }
        val link = args["link"].orEmpty()
        if (link.isNotBlank() && alreadyOpenArticle(link)) {
            android.util.Log.i("LightSpotCli", "article already open link=$link")
            return null
        }
        openCard(link)?.let { return it }
        return verifyOpened(link)
    }

    fun currentLayout(): CliLayout {
        val route = CliStepArrive.currentRoute()
        val articleOpen = CliMainThread.run {
            CliHost.currentArticleLink?.invoke().orEmpty().isNotBlank()
        } || CliHitTargets.get("article.close") != null || CliHitTargets.get("article.menu") != null
        return CliPaneModel.layout(
            route = route,
            hitLayer = CliHost.preferredHitLayer,
            viewportNames = CliHitTargets.viewportNames(),
            articleOpen = articleOpen,
        )
    }

    private fun openCard(link: String): String? {
        val layout = currentLayout()
        val surfaces = CliPaneModel.searchSurfacesForArticle(link, layout)
        if (link.isBlank()) {
            val first = revealFirstCard() ?: return "${CliFinger.MissingHit}:article.card."
            return CliFinger.tap(first)
        }
        val id = "article.card.$link"
        if (CliHitTargets.get(id) != null) {
            return tapInLane(id, CliListRevealRunner.surfaceOf(id, surfaces))
        }
        CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")?.let { return it }
        for (surface in surfaces) {
            if (surface == CliPaneModel.HomeSearchSub &&
                !CliArrivePolicy.alreadyOnAiSearchResult(CliStepArrive.currentRoute()) &&
                !CliArrivePolicy.alreadyOnListViewport(surface)
            ) {
                continue
            }
            val flingErr = CliListFling.untilVisible(id, surface)
            if (flingErr == CliFinger.Unwired) return flingErr
            if (CliHitTargets.get(id) != null) return tapInLane(id, surface)
        }
        return "${CliFinger.MissingHit}:$id"
    }

    /** 卡整张进了顶栏和底栏之间的空档才点；量一次、慢拖一次、再量，拖不进来就报缺内容。 */
    private fun tapInLane(id: String, surface: String): String? {
        if (!CliListRevealRunner.intoLane(id, surface)) return "${CliFinger.MissingHit}:$id"
        return CliFinger.tap(id)
    }

    private fun verifyOpened(link: String): String? {
        val deadline = android.os.SystemClock.elapsedRealtime() + 2_000L
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            dialogBlockingError()?.let { return it }
            if (articleLooksOpen(link)) return null
            Thread.sleep(32)
        }
        dialogBlockingError()?.let { return it }
        return "${CliFinger.MissingHit}:article.close"
    }

    private fun articleLooksOpen(link: String): Boolean {
        val current = CliMainThread.run { CliHost.currentArticleLink?.invoke().orEmpty() }
        return CliArrivePolicy.articleOpenLooksDone(link, current, liveHitIds())
    }

    private fun dialogBlockingError(): String? {
        if (!CliArrivePolicy.dialogIsBlocking(liveHitIds())) return null
        android.util.Log.i("LightSpotCli", "article open blocked by dialog")
        return CliFinger.DialogBlocking
    }

    private fun liveHitIds(): Set<String> =
        CliHitTargets.snapshotHits().map { it.first }.toSet()

    private fun revealFirstCard(): String? {
        CliHitTargets.firstLivePrefix("article.card.")?.let { return it }
        return null
    }
}

internal fun alreadyOpenArticle(link: String): Boolean {
    if (link.isBlank()) return false
    val current = CliMainThread.run { CliHost.currentArticleLink?.invoke().orEmpty() }
    return CliArrivePolicy.articleOpenLooksDone(
        wantedLink = link,
        currentLink = current,
        hitIds = CliHitTargets.snapshotHits().map { it.first },
    )
}
