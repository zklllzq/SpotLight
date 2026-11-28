package com.xmankevin.lightspot.cli

object CliObserveHub {
    val sixRoles: List<String> = listOf(
        "Page",
        "TopBarList",
        "MenuSample",
        "Card",
        "OverlayExport",
        "Gallery",
    )

    fun logsComplete(pumpAttached: Boolean, lineCount: Int): Boolean =
        CliObservePolicy.logsComplete(pumpAttached, lineCount)

    fun persistChanged(
        baseline: Map<String, String>,
        after: Map<String, String>,
        memoryOnlyKeys: Set<String> = emptySet(),
    ): Boolean {
        val diskBefore = baseline.filterKeys { it !in memoryOnlyKeys }
        val diskAfter = after.filterKeys { it !in memoryOnlyKeys }
        return diskBefore != diskAfter
    }

    fun inferencePrimaryLines(
        executionLogLines: List<String>?,
        configExportStripped: List<String>?,
    ): Pair<List<String>, Boolean> {
        val stored = executionLogLines.orEmpty()
        if (stored.isNotEmpty()) return stored to false
        val stripped = configExportStripped.orEmpty()
        return stripped to stripped.isNotEmpty()
    }

    fun runtimeFields(
        wallClockMs: Long,
        perfLogJank20ms: Int,
        frameMetricDrops: Int,
        captureInterference: Boolean,
    ): CliRuntimeObserve = CliRuntimeObserve(
        wallClockMs = wallClockMs,
        jankCount = perfLogJank20ms + frameMetricDrops,
        glass = CliGlassSampleState.NOT_YET_SAMPLED,
        captureInterference = captureInterference,
        note = if (captureInterference) "采集自卡" else null,
    )

    fun glassFromRoles(
        probeInstalled: Boolean,
        roles: Map<String, Boolean>,
    ): CliGlassSampleState {
        val complete = sixRoles.all { it in roles }
        return CliObservePolicy.glassState(probeInstalled, complete)
    }

    fun rolesAttached(roles: Map<String, Boolean>): String =
        roles.filterValues { it }.keys.joinToString(",").ifBlank { "none" }

    fun hdrSplit(windowMode: String?, layerAttached: Boolean): Pair<String?, String?> =
        windowMode to if (layerAttached) "local" else "none"

    fun env(
        processForeground: Boolean,
        activityResumed: Boolean,
        screenOn: Boolean,
        keyguardLocked: Boolean,
        uiInteractive: Boolean,
        darkTheme: Boolean,
        coldStart: Boolean,
        fromBackground: Boolean,
        candybarPhone: Boolean? = null,
    ): CliEnvObserve {
        val cold = coldStart && !fromBackground
        return CliEnvObserve(
            processForeground = processForeground,
            activityResumed = activityResumed,
            screenOn = screenOn,
            keyguardLocked = keyguardLocked,
            uiInteractive = uiInteractive,
            darkTheme = darkTheme,
            coldStart = cold,
            candybarPhone = candybarPhone,
        )
    }

    fun coldAndResumeExclusive(coldStart: Boolean, fromBackground: Boolean): Boolean =
        !(coldStart && fromBackground)

    fun queueAnomalies(sameLaneRaced: Boolean): List<String> =
        if (sameLaneRaced) listOf("同车道抢跑") else emptyList()

    fun taskRow(lane: String, type: String, backend: String, taskId: String, link: String?): String =
        "$lane:$type|$backend|${taskId.take(8)}|${link.orEmpty()}"

    fun queueFromTasks(running: List<String>, queued: List<String>): CliQueueObserve {
        val timeline = buildString {
            append("run=${running.size};wait=${queued.size}")
            if (running.isNotEmpty()) append("|").append(running.joinToString(";"))
            if (queued.isNotEmpty()) append("|").append(queued.joinToString(";"))
        }
        return CliQueueObserve(timeline = timeline.ifBlank { "empty" }, anomalies = emptyList())
    }

    fun hitIds(all: List<String>, limit: Int = 80): Pair<Int, List<String>> {
        val distinct = all.distinct()
        return distinct.size to distinct.take(limit.coerceAtLeast(0))
    }

    /**
     * 观察栏 hits：只报当前屏、按从上到下。堆卡里屏外行不得进 `$HIT_ARTICLE`。
     */
    fun observeHits(
        hits: List<Pair<String, CliHitTargets.Box>>,
        limit: Int = 80,
        onScreen: (CliHitTargets.Box) -> Boolean,
    ): Pair<Int, List<String>> {
        val live = hits
            .filter { it.second.isValid() && onScreen(it.second) }
            .sortedWith(compareBy({ it.second.top }, { it.second.left }, { it.first }))
            .map { it.first }
            .distinct()
        return live.size to live.take(limit.coerceAtLeast(0))
    }
}
