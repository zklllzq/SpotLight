package com.xmankevin.lightspot.cli

import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * 设置页到达：还没在设置 TAB 才点底栏/侧栏；已经在目标子页就不动 chrome。
 * 换 TAB / 进另一子页仍走真手指（点 TAB 或点子页返回，再点设置行）。
 * 禁止同一帧写完底栏+子页，禁止赋值路由瞬移。
 */
object CliSettingsArrive {
    const val MinStepMs = 640L
    private const val TAG = "LightSpotCli"

    @Volatile
    var commandSettleMs: Long = MinStepMs

    fun stepMs(): Long = commandSettleMs.coerceAtLeast(MinStepMs)

    fun openPage(key: String): String? {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "设置页分步不得堵在主线程，否则动画播不出来"
        }
        val now = CliStepArrive.currentRoute()
        if (key == "ai_search_result") {
            if (CliArrivePolicy.alreadyOnAiSearchResult(now) ||
                CliArrivePolicy.alreadyOnListViewport("ai_search_result")
            ) {
                Log.i(TAG, "openPage skip ai_search_result already $now")
                return null
            }
            Log.i(TAG, "openPage ai_search_result via home.search.more_results")
            CliStepArrive.tab(CliTabIndex.HOME, "nav.tab.home")?.let { return it }
            CliFinger.tap("home.search.more_results")?.let { return it }
            val after = CliStepArrive.currentRoute()
            if (!after.contains("sub=ai_search_result")) {
                return "${CliFinger.MissingHit}:home.search.more_results"
            }
            return null
        }
        if (CliArrivePolicy.alreadyOnSettingsPage(now, key)) {
            Log.i(TAG, "openPage skip $key already $now")
            return null
        }
        if (CliArrivePolicy.settingsNeedsTabTap(now)) {
            Log.i(TAG, "openPage tap tab settings then row=$key from $now")
            CliFinger.tap("nav.tab.settings")?.let { return it }
            val afterTab = CliStepArrive.currentRoute()
            if (!afterTab.startsWith("tab=${CliTabIndex.SETTINGS}")) {
                return "${CliFinger.MissingHit}:nav.tab.settings"
            }
        } else if (CliArrivePolicy.settingsNeedsBackToList(now, key)) {
            Log.i(TAG, "openPage back from $now then row=$key")
            CliFinger.tap("nav.settings.back")?.let { return it }
        } else {
            Log.i(TAG, "openPage already settings tab, row=$key")
        }
        if (!CliFinger.waitForPrefix("nav.settings.")) {
            return "${CliFinger.MissingHit}:settings_list"
        }
        val rowId = "nav.settings.$key"
        val visible = CliListFling.revealSettingsRow(rowId, surfaceContains = "settings_main")
            ?: return "${CliFinger.MissingHit}:$rowId"
        CliFinger.tapClick(rowId, visible.centerX(), visible.centerY())
        if (!waitForSubPage(key)) {
            return "${CliFinger.MissingHit}:$rowId"
        }
        return null
    }

    private fun waitForSubPage(key: String): Boolean {
        val fragment = "sub=$key"
        val deadline = SystemClock.elapsedRealtime() + 1_200L
        while (SystemClock.elapsedRealtime() < deadline) {
            if (CliStepArrive.currentRoute().contains(fragment)) return true
            Thread.sleep(40)
        }
        return CliStepArrive.currentRoute().contains(fragment)
    }
}
