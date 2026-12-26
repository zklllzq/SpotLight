package com.xmankevin.lightspot.cli

import androidx.annotation.WorkerThread

object CliSettingsPages {
    val byCommand: Map<String, String> = CliProductSurface.settingsL2Keys.associate { key ->
        "nav.settings.$key" to key
    }
}

object CliTabIndex {
    const val HOME = 0
    const val PODCAST = 1
    const val SETTINGS = 2
}

/**
 * 只打已登记命中点或宿主已挂上的完整链。
 * 本文件禁止出现页码赋值、瞬移滚动、以及把 [CliHost.invokeBound] 当 UI 主路径。
 */
object CliGestureAdapters {
    @WorkerThread
    fun invoke(name: String, args: Map<String, String>): String? = when {
        name == "panel.dismiss" -> CliMainThread.run { invokeOrUnwired(CliHost.dismissPanel) }
        name == "article.gallery.close" -> CliMainThread.run { invokeOrUnwired(CliHost.dismissGallery) }
        name.startsWith("list.scroll.") -> flingRail(name, args)
        name.startsWith("list.top.") -> topRail(name)
        name == "app.background" -> CliMainThread.run { invokeOrUnwired(CliHost.moveTaskToBack) }
        name == "app.foreground" -> CliMainThread.run { invokeOrUnwired(CliHost.bringToFront) }
        name == "debug.tts" -> CliMainThread.run { CliHost.invokeBound(name, args) }
        name == "ai.home.insight.batch" -> {
            CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")?.let { return it }
            CliMainThread.run {
                val fn = CliHost.scheduleHomeInsight ?: return@run CliFinger.Unwired
                fn()
                null
            }
        }
        name == "settings.profile.insight.this_week" ||
            name == "settings.profile.insight.last_week" ||
            name == "settings.profile.insight.last_30_days" ||
            name == "settings.profile.insight.last_90_days" ||
            name == "settings.profile.insight.last_half_year" -> {
            CliSettingsArrive.openPage("my_ai_profile")?.let { return it }
            CliMainThread.run {
                val fn = CliHost.selectInsightPeriod ?: return@run CliFinger.Unwired
                fn(name)
                null
            }
        }
        name.startsWith("ui.") -> CliScreenActionPolicy.run(name, args)
        else -> CliUserGesture.run(name, args)
    }

    private fun flingRail(name: String, args: Map<String, String>): String? {
        val rail = CliListScrollSurfaces.byId[name] ?: return CliFinger.Unwired
        arriveRail(rail)?.let { return it }
        return CliListFling.page(
            rail.surface,
            towardEnd = CliListFling.parseTowardEnd(args),
            gestureMs = CliListFling.parseGestureMs(args),
            travelFraction = args["fraction"]?.toFloatOrNull(),
        )
    }

    private fun topRail(name: String): String? {
        if (name == "list.top.article") {
            return CliFinger.tap(name)
        }
        val rail = CliListScrollSurfaces.byTopId[name] ?: return CliFinger.Unwired
        arriveRail(rail)?.let { return it }
        return CliFinger.tap(name)
    }

    private fun arriveRail(rail: CliListScrollRail): String? {
        val route = CliStepArrive.currentRoute()
        if (CliArrivePolicy.alreadyOnTargetSurface(route, rail, CliArrivePolicy.alreadyOnListViewport(rail.surface))) {
            return null
        }
        rail.settingsL3Command?.let { return CliUserGesture.run(it, emptyMap()) }
        return when (rail.arrive) {
            CliArriveKind.TAB_HOME -> {
                CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")?.let { return it }
                if (rail.viaCommand == "nav.settings.ai_search_result") {
                    CliFinger.tap("home.search.more_results")
                } else if (rail.viaCommand == "home.heap.more") {
                    CliFinger.tap("home.heap.more.")
                } else {
                    null
                }
            }
            CliArriveKind.TAB_PODCAST -> CliStepArrive.tab(CliTabIndex.PODCAST, "nav.tab.podcast")
            CliArriveKind.SETTINGS -> {
                val page = rail.settingsPage
                if (page.isNullOrBlank()) {
                    if (CliArrivePolicy.settingsNeedsBackToMain(route)) {
                        CliFinger.tap("nav.settings.back")?.let { return it }
                        if (!CliFinger.waitForPrefix("nav.settings.")) {
                            return "${CliFinger.MissingHit}:settings_list"
                        }
                        null
                    } else {
                        CliStepArrive.tab(CliTabIndex.SETTINGS, "nav.tab.settings")
                    }
                } else {
                    CliSettingsArrive.openPage(page)
                }
            }
            else -> null
        }
    }

    private fun invokeOrUnwired(fn: (() -> Unit)?): String? {
        if (fn == null) return "未接线"
        fn()
        return null
    }
}
