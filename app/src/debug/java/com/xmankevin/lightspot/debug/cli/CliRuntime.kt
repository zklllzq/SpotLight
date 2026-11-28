package com.xmankevin.lightspot.debug.cli

import android.app.Application
import android.app.KeyguardManager
import android.net.LocalServerSocket
import android.util.Log
import androidx.annotation.MainThread
import androidx.annotation.WorkerThread
import com.xmankevin.lightspot.cli.CliAgentGuide
import com.xmankevin.lightspot.cli.CliArrive
import com.xmankevin.lightspot.cli.CliArriveInput
import com.xmankevin.lightspot.cli.CliCatalog
import com.xmankevin.lightspot.cli.CliCommandOutcome
import com.xmankevin.lightspot.cli.CliDispatchContext
import com.xmankevin.lightspot.cli.CliDispatchRules
import com.xmankevin.lightspot.cli.CliDispatchWire
import com.xmankevin.lightspot.cli.CliEnvelope
import com.xmankevin.lightspot.cli.CliFinger
import com.xmankevin.lightspot.cli.CliForcedTier
import com.xmankevin.lightspot.cli.CliGestureAdapters
import com.xmankevin.lightspot.cli.CliHitTargets
import com.xmankevin.lightspot.cli.CliHitVisibilityPolicy
import com.xmankevin.lightspot.cli.CliHost
import com.xmankevin.lightspot.cli.CliMainThread
import com.xmankevin.lightspot.cli.CliObserveHub
import com.xmankevin.lightspot.cli.CliPaneModel
import com.xmankevin.lightspot.cli.CliObserveSnapshot
import com.xmankevin.lightspot.cli.CliResults
import com.xmankevin.lightspot.cli.CliSettingsArrive
import com.xmankevin.lightspot.cli.CliWarmPolicy
import com.xmankevin.lightspot.cli.CliWarmState
import com.xmankevin.lightspot.cli.CliWindowFrame
import com.xmankevin.lightspot.cli.UnfinishedCapabilityCommandGate
import com.xmankevin.lightspot.cli.CliFrameMetrics
import com.xmankevin.lightspot.cli.CliPersistSnapshot
import com.xmankevin.lightspot.debug.DebugSessionDiskLog
import com.xmankevin.lightspot.ui.FeatureFlags
import com.xmankevin.lightspot.ui.adaptive.isCandybarPhone
import com.xmankevin.lightspot.ui.adaptive.shortestWindowDpOf
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

object CliRuntime {
    private const val TAG = "LightSpotCli"
    private const val DefaultSettleMs = 280L
    private val started = AtomicBoolean(false)

    @Volatile
    var homeInteractive: Boolean = false

    @Volatile
    private var appRef: Application? = null

    @JvmStatic
    fun start(app: Application) {
        if (!started.compareAndSet(false, true)) return
        appRef = app
        Thread({ runServer() }, "lightspot-cli").apply {
            isDaemon = true
            start()
        }
        Log.i(TAG, "debug command socket ${CliSocket.NAME} starting")
    }

    @JvmStatic
    fun markPageReady() {
        homeInteractive = true
    }

    fun warmState(): CliWarmState = CliWarmState(
        homeInteractive = homeInteractive,
        pageLogicBound = CliHost.pageLogicBound(),
        glassReady = false,
    )

    @WorkerThread
    private fun runServer() {
        try {
            LocalServerSocket(CliSocket.NAME).use { server ->
                while (true) {
                    val sock = server.accept() ?: continue
                    sock.use { client ->
                        try {
                            val reader = BufferedReader(InputStreamReader(client.inputStream, Charsets.UTF_8))
                            val line = reader.readLine() ?: return@use
                            val reply = handleLine(line)
                            client.outputStream.write((reply + "\n").toByteArray(Charsets.UTF_8))
                            client.outputStream.flush()
                        } catch (e: Exception) {
                            Log.e(TAG, "command handle failed", e)
                            val fail = org.json.JSONObject()
                                .put("commandId", "")
                                .put("name", "")
                                .put("command", org.json.JSONObject()
                                    .put("outcome", "FAILURE")
                                    .put("arrived", false)
                                    .put("reason", e.message ?: "命令执行失败"))
                                .put("observe", org.json.JSONObject()
                                    .put("logs", org.json.JSONObject())
                                    .put("ui", org.json.JSONObject())
                                    .put("persist", org.json.JSONObject())
                                    .put("runtime", org.json.JSONObject()))
                                .toString()
                            runCatching {
                                client.outputStream.write((fail + "\n").toByteArray(Charsets.UTF_8))
                                client.outputStream.flush()
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "command socket failed", e)
        }
    }

    @WorkerThread
    internal fun handleLine(line: String): String {
        val req = JSONObject(line)
        val name = req.optString("cmd", "ping")
        val commandId = req.optString("id").ifBlank { UUID.randomUUID().toString() }
        val confirmed = req.optBoolean("confirm", false)
        val settleMs = req.optLong("settleMs", DefaultSettleMs).coerceAtLeast(DefaultSettleMs)
        val args = mutableMapOf<String, String>()
        req.optJSONObject("args")?.let { obj ->
            obj.keys().forEach { key -> args[key] = obj.opt(key)?.toString().orEmpty() }
        }
        if (req.has("forced")) args["forced"] = req.opt("forced")?.toString().orEmpty()
        if (req.has("link")) args["link"] = req.optString("link")
        return toJson(dispatch(commandId, name, confirmed, settleMs, args))
    }

    @WorkerThread
    private fun dispatch(
        commandId: String,
        name: String,
        confirmed: Boolean,
        settleMs: Long,
        args: Map<String, String>,
    ): CliEnvelope {
        val entry = CliCatalog.get(name)
            ?: return CliResults.failure(commandId, name, "未登记命令", snapshotObserve())
        val handshake = CliWarmPolicy.isHandshake(name)
        if (!handshake && !CliWarmPolicy.waitUntilDispatchReady { warmState() }) {
            return CliResults.warmTimeout(commandId, name, "首页未可点或页面逻辑未接上", snapshotObserve())
        }
        val warm = warmState()
        val km = appRef?.getSystemService(KeyguardManager::class.java)
        val locked = km?.isKeyguardLocked == true
        val needsUnlock = name.startsWith("nav.") || name.startsWith("article.") || name.startsWith("panel.") ||
            name.startsWith("home.") || name.startsWith("podcast.") || name.startsWith("settings.")
        val hiddenResearch = UnfinishedCapabilityCommandGate.applies(
            args["id"] ?: args["capability"],
        ) && !FeatureFlags.showResearchTools
        if (hiddenResearch) {
            return CliResults.unavailable(
                commandId,
                name,
                CliDispatchRules.featureUnavailableReason("research_tools"),
                snapshotObserve(),
            )
        }
        val featureEnabled = when (entry.featureGate) {
            "research_tools" -> FeatureFlags.showResearchTools
            "candybar_phone" -> deviceIsCandybarPhone()
            else -> true
        }
        val hasContent = when {
            !entry.needsContent -> true
            name.startsWith("article.menu") ->
                CliHitTargets.get("article.menu") != null ||
                    CliHitTargets.get("article.close") != null ||
                    CliHitTargets.firstIdPrefix("article.card.") != null
            name.startsWith("article.") ||
                name.startsWith("home.favorite.") ||
                name.startsWith("home.not_interested.") ->
                CliHitTargets.firstIdPrefix("article.card.") != null
            name == "ai.home.insight.batch" -> CliHost.scheduleHomeInsight != null
            else -> true
        }
        val wired = CliDispatchWire.isWired(name, args)
        if (name == "ai.settings.forced_tier") {
            val parsed = args["forced"]?.toIntOrNull()?.let { CliForcedTier.parse(it) }
            if (parsed == null) {
                return CliResults.failure(commandId, name, "档位只允许 0/1/2", snapshotObserve())
            }
        }
        val column = CliDispatchRules.evaluate(
            entry,
            CliDispatchContext(
                warm = warm,
                confirmed = confirmed,
                wired = wired,
                featureEnabled = featureEnabled,
                hasRequiredContent = hasContent,
                humanInterrupted = CliHost.interruptFlag?.invoke() == true,
                keyguardLocked = locked,
                needsUnlock = needsUnlock,
                handshake = handshake,
            ),
        )
        if (column.outcome != CliCommandOutcome.SUCCESS) {
            return CliEnvelope(commandId, name, column, snapshotObserve())
        }
        val persistBefore = appRef?.let { CliPersistSnapshot.capture(it) }.orEmpty()
        CliFrameMetrics.reset()
        val startedAt = SystemClock.elapsedRealtime()
        if (!handshake) {
            CliSettingsArrive.commandSettleMs = settleMs
            val err = try {
                CliGestureAdapters.invoke(name, args)
            } finally {
                CliSettingsArrive.commandSettleMs = CliSettingsArrive.MinStepMs
            }
            if (err == "未接线") {
                return CliResults.failure(commandId, name, err, snapshotObserve())
            }
            if (err == CliFinger.DialogBlocking) {
                return CliResults.failure(commandId, name, err, snapshotObserve())
            }
            if (err == "缺少真实内容" || err?.startsWith("缺少真实内容:") == true) {
                return CliResults.missingContent(commandId, name, err, snapshotObserve())
            }
            if (err != null) {
                return CliResults.failure(commandId, name, err, snapshotObserve())
            }
            if (settleMs > 0) {
                Thread.sleep(settleMs)
            }
        }
        val (route, visible) = CliMainThread.run {
            CliHost.currentRoute?.invoke() to (CliHost.uiVisible?.invoke() == true)
        }
        val arrived = if (handshake) {
            true
        } else {
            CliArrive.arrived(
                CliArriveInput(
                    settleElapsedMs = settleMs,
                    settleRequiredMs = settleMs,
                    routeMatches = route != null,
                    uiVisible = visible,
                ),
            )
        }
        val persistAfter = appRef?.let { CliPersistSnapshot.capture(it) }.orEmpty()
        val persistChanged = CliObserveHub.persistChanged(persistBefore, persistAfter)
        val observe = snapshotObserve(
            route = route,
            visible = visible,
            persistChanged = persistChanged,
            persistAfter = persistAfter,
            wallClockMs = SystemClock.elapsedRealtime() - startedAt,
            frameDrops = CliFrameMetrics.dropCount(),
        )
        return CliEnvelope(
            commandId,
            name,
            column.copy(arrived = arrived),
            observe,
            guide = CliAgentGuide.payload(name, args),
        )
    }

    @WorkerThread
    private fun snapshotObserve(
        route: String? = null,
        visible: Boolean = false,
        persistChanged: Boolean = false,
        persistAfter: Map<String, String> = emptyMap(),
        wallClockMs: Long = 0,
        frameDrops: Int = 0,
    ): CliObserveSnapshot {
        val pumpLines = DebugSessionDiskLog.pumpLineCount()
        val logsOk = CliObserveHub.logsComplete(pumpAttached = pumpLines > 0, lineCount = pumpLines)
        CliWarmPolicy.waitUntilObserveReady {
            CliMainThread.run {
                CliHost.glassRoles != null && CliHost.currentRoute != null
            }
        }
        val window = CliHost.windowView
        // 窗口宽高、位置都是 View 状态，和命中快照一起在主线程读。
        val live = CliMainThread.run {
            val frame = window?.let(CliWindowFrame::of)
            LiveUi(
                route = route ?: CliHost.currentRoute?.invoke(),
                visible = visible || CliHost.uiVisible?.invoke() == true,
                hits = CliObserveHub.observeHits(CliHitTargets.snapshotHits()) { box -> box.isOnScreen(frame) },
                screen = screenNodes(window),
            )
        }
        val liveRoute = live.route
        val (hitCount, hits) = live.hits
        val articleOpen = CliMainThread.run {
            CliHost.currentArticleLink?.invoke().orEmpty().isNotBlank()
        } || hits.any { it == "article.close" || it == "article.menu" }
        val layout = CliPaneModel.layout(
            route = liveRoute,
            hitLayer = CliHost.preferredHitLayer,
            viewportNames = CliHitTargets.viewportNames(),
            articleOpen = articleOpen,
        )
        val queue = CliHost.observeQueue?.invoke()
            ?: com.xmankevin.lightspot.cli.CliQueueObserve(timeline = "empty", anomalies = emptyList())
        val roles = CliMainThread.run { CliHost.glassRoles?.invoke() }.orEmpty()
        val probe = CliHost.glassRoles != null
        val glass = CliObserveHub.glassFromRoles(probe, roles)
        val warm = warmState()
        val persistSummary = if (persistChanged) {
            "files=${persistAfter.size}"
        } else {
            "unchanged files=${persistAfter.size}"
        }
        return CliObserveSnapshot(
            logs = com.xmankevin.lightspot.cli.CliLogsObserve(
                complete = logsOk,
                pumpAttached = pumpLines > 0,
                lineCount = pumpLines,
                note = if (logsOk) "pump=$pumpLines" else "泵空或未齐",
            ),
            ui = com.xmankevin.lightspot.cli.CliUiObserve(
                route = liveRoute,
                visible = live.visible,
                summary = liveRoute ?: "route-pending",
                hitCount = hitCount,
                hits = hits,
                hitLayer = layout.hitLayer,
                left = layout.left,
                right = layout.right,
                leftover = layout.leftover,
                screen = live.screen,
            ),
            persist = com.xmankevin.lightspot.cli.CliPersistObserve(
                changed = persistChanged,
                summary = persistSummary,
            ),
            env = CliObserveHub.env(
                processForeground = CliHost.activityResumed,
                activityResumed = CliHost.activityResumed,
                screenOn = true,
                keyguardLocked = false,
                uiInteractive = warm.homeInteractive && warm.pageLogicBound,
                darkTheme = false,
                coldStart = !warm.homeInteractive,
                fromBackground = false,
                candybarPhone = deviceIsCandybarPhone(),
            ),
            runtime = CliObserveHub.runtimeFields(
                wallClockMs = wallClockMs,
                perfLogJank20ms = 0,
                frameMetricDrops = frameDrops,
                captureInterference = false,
            ).copy(
                glass = glass,
                note = "glass=${glass.name};roles=${CliObserveHub.rolesAttached(roles)};warm=${warm.homeInteractive && warm.pageLogicBound}",
            ),
            queue = queue,
        )
    }

    private data class LiveUi(
        val route: String?,
        val visible: Boolean,
        val hits: Pair<Int, List<String>>,
        val screen: List<com.xmankevin.lightspot.cli.CliScreenNode>,
    )

    private fun toJson(env: CliEnvelope): String {
        val command = JSONObject()
            .put("outcome", env.command.outcome.name)
            .put("arrived", env.command.arrived)
            .put("reason", env.command.reason)
        val observe = JSONObject()
            .put(
                "logs",
                JSONObject()
                    .put("complete", env.observe.logs.complete)
                    .put("pumpAttached", env.observe.logs.pumpAttached)
                    .put("lineCount", env.observe.logs.lineCount)
                    .put("note", env.observe.logs.note),
            )
            .put(
                "ui",
                JSONObject()
                    .put("route", env.observe.ui.route)
                    .put("visible", env.observe.ui.visible)
                    .put("summary", env.observe.ui.summary)
                    .put("hitCount", env.observe.ui.hitCount)
                    .put("hits", stringArray(env.observe.ui.hits))
                    .put("hitLayer", env.observe.ui.hitLayer)
                    .put("left", env.observe.ui.left)
                    .put("right", env.observe.ui.right)
                    .put("leftover", env.observe.ui.leftover)
                    .put("screen", screenArray(env.observe.ui.screen)),
            )
            .put(
                "persist",
                JSONObject()
                    .put("changed", env.observe.persist.changed)
                    .put("summary", env.observe.persist.summary),
            )
            .put(
                "queue",
                JSONObject()
                    .put("timeline", env.observe.queue?.timeline ?: "empty")
                    .put("anomalies", stringArray(env.observe.queue?.anomalies.orEmpty())),
            )
            .put(
                "env",
                JSONObject()
                    .put("processForeground", env.observe.env?.processForeground)
                    .put("activityResumed", env.observe.env?.activityResumed)
                    .put("screenOn", env.observe.env?.screenOn)
                    .put("keyguardLocked", env.observe.env?.keyguardLocked)
                    .put("uiInteractive", env.observe.env?.uiInteractive)
                    .put("darkTheme", env.observe.env?.darkTheme)
                    .put("coldStart", env.observe.env?.coldStart)
                    .put("candybarPhone", env.observe.env?.candybarPhone),
            )
            .put(
                "runtime",
                JSONObject()
                    .put("glass", env.observe.runtime.glass.name)
                    .put("note", env.observe.runtime.note)
                    .put("warm", env.observe.env?.uiInteractive == true)
                    .put("wallClockMs", env.observe.runtime.wallClockMs)
                    .put("jankCount", env.observe.runtime.jankCount),
            )
        val root = JSONObject()
            .put("commandId", env.commandId)
            .put("name", env.name)
            .put("command", command)
            .put("observe", observe)
        env.guide?.let { root.put("guide", jsonValue(it)) }
        return root.toString()
    }

    private fun jsonValue(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> {
            val obj = JSONObject()
            value.forEach { (key, item) ->
                if (key != null) obj.put(key.toString(), jsonValue(item))
            }
            obj
        }
        is Iterable<*> -> {
            val arr = JSONArray()
            value.forEach { arr.put(jsonValue(it)) }
            arr
        }
        is Boolean, is Int, is Long, is Double, is String -> value
        else -> value.toString()
    }

    private fun deviceIsCandybarPhone(): Boolean {
        CliHost.isCandybarPhone?.invoke()?.let { return it }
        val config = appRef?.resources?.configuration ?: return true
        return isCandybarPhone(shortestWindowDpOf(config), isHingeSeparating = false)
    }

    private fun stringArray(items: List<String>): JSONArray {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr
    }

    @MainThread
    private fun screenNodes(window: android.view.View?): List<com.xmankevin.lightspot.cli.CliScreenNode> {
        val width = window?.width?.toFloat() ?: 0f
        val height = window?.height?.toFloat() ?: 0f
        if (width <= 0f || height <= 0f) return emptyList()
        val frame = window?.let(CliWindowFrame::of)
        return com.xmankevin.lightspot.cli.CliScreenNodeStore.onScreen(width, height).map { node ->
            val visible = CliHitVisibilityPolicy.of(node.id, frame) ?: return@map node
            node.copy(
                state = node.state + (CliHitVisibilityPolicy.StateKey to visible),
                tappable = node.tappable && visible != CliHitVisibilityPolicy.Covered,
            )
        }
    }

    private fun screenArray(nodes: List<com.xmankevin.lightspot.cli.CliScreenNode>): JSONArray {
        val arr = JSONArray()
        nodes.forEach { node ->
            arr.put(
                JSONObject()
                    .put("id", node.id)
                    .put("kind", node.kind)
                    .put("meaning", node.meaning)
                    .put("text", node.text)
                    .put("label", node.label)
                    .put("state", JSONObject(node.state))
                    .put("left", node.left.toDouble())
                    .put("top", node.top.toDouble())
                    .put("right", node.right.toDouble())
                    .put("bottom", node.bottom.toDouble())
                    .put("tappable", node.tappable),
            )
        }
        return arr
    }
}
