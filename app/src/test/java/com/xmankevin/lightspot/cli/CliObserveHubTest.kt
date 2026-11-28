package com.xmankevin.lightspot.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliObserveHubTest {

    @Test
    fun commandSuccessStaysWhenObserveIncomplete() {
        val cmd = CliCommandColumn(CliCommandOutcome.SUCCESS, arrived = true)
        val kept = CliObservePolicy.commandOutcomeUnchangedByObserve(cmd, observeComplete = false)
        assertEquals(CliCommandOutcome.SUCCESS, kept.outcome)
        assertTrue(
            CliResults.success(
                "1",
                "nav.tab.home",
                CliObserveSnapshot(
                    logs = CliLogsObserve(false, false, 0, "泵空或未齐"),
                    ui = CliUiObserve(null, false, "route-pending"),
                    persist = CliPersistObserve(false, "unchanged files=0"),
                    runtime = CliRuntimeObserve(0, 0, CliGlassSampleState.PRESENT, false, note = "glass=PRESENT;roles=none"),
                ),
            ).observe.columnsPresent(),
        )
        assertFalse(CliObserveSnapshot().columnsPresent())
    }

    @Test
    fun logsIncompleteWithoutPump() {
        assertFalse(CliObserveHub.logsComplete(pumpAttached = false, lineCount = 20))
        assertTrue(CliObserveHub.logsComplete(pumpAttached = true, lineCount = 2))
    }

    @Test
    fun memoryFlagIsNotPersistChange() {
        val before = mapOf("disk" to "a", "mem" to "0")
        val after = mapOf("disk" to "a", "mem" to "1")
        assertFalse(CliObserveHub.persistChanged(before, after, memoryOnlyKeys = setOf("mem")))
        assertTrue(CliObserveHub.persistChanged(before, mapOf("disk" to "b", "mem" to "0")))
    }

    @Test
    fun executionLogLinesBeatStrippedExport() {
        val (lines, synthesized) = CliObserveHub.inferencePrimaryLines(
            executionLogLines = listOf("line-a"),
            configExportStripped = listOf("peeled"),
        )
        assertEquals(listOf("line-a"), lines)
        assertFalse(synthesized)
        val (fallback, marked) = CliObserveHub.inferencePrimaryLines(null, listOf("peeled"))
        assertEquals(listOf("peeled"), fallback)
        assertTrue(marked)
    }

    @Test
    fun runtimeHasClockAndJank() {
        val r = CliObserveHub.runtimeFields(120, 2, 3, captureInterference = true)
        assertEquals(120L, r.wallClockMs)
        assertEquals(5, r.jankCount)
        assertTrue(r.captureInterference)
    }

    @Test
    fun glassThreeStates() {
        val empty = emptyMap<String, Boolean>()
        assertEquals(
            CliGlassSampleState.NOT_YET_SAMPLED,
            CliObserveHub.glassFromRoles(probeInstalled = false, roles = empty),
        )
        assertEquals(
            CliGlassSampleState.CLAIMED_SAMPLING_BUT_EMPTY,
            CliObserveHub.glassFromRoles(probeInstalled = true, roles = empty),
        )
        val noneAttached = CliObserveHub.sixRoles.associateWith { false }
        assertEquals(
            CliGlassSampleState.PRESENT,
            CliObserveHub.glassFromRoles(probeInstalled = true, roles = noneAttached),
        )
        val present = CliObserveHub.sixRoles.associateWith { true }
        assertEquals(
            CliGlassSampleState.PRESENT,
            CliObserveHub.glassFromRoles(probeInstalled = true, roles = present),
        )
        assertEquals("Page,TopBarList", CliObserveHub.rolesAttached(mapOf("Page" to true, "Card" to false, "TopBarList" to true)))
        assertEquals(6, CliObserveHub.sixRoles.size)
    }

    @Test
    fun hdrWindowAndLayerDiffer() {
        val (window, layer) = CliObserveHub.hdrSplit("hdr", layerAttached = false)
        assertEquals("hdr", window)
        assertEquals("none", layer)
        assertTrue(window != layer)
    }

    @Test
    fun envFieldsPresent() {
        val env = CliObserveHub.env(
            processForeground = true,
            activityResumed = true,
            screenOn = true,
            keyguardLocked = false,
            uiInteractive = true,
            darkTheme = false,
            coldStart = false,
            fromBackground = true,
            candybarPhone = false,
        )
        assertEquals(true, env.processForeground)
        assertEquals(true, env.activityResumed)
        assertEquals(false, env.coldStart)
        assertEquals(false, env.candybarPhone)
        assertTrue(CliObserveHub.coldAndResumeExclusive(coldStart = true, fromBackground = false))
        assertFalse(CliObserveHub.coldAndResumeExclusive(coldStart = true, fromBackground = true))
    }

    @Test
    fun sameLaneRaceIsAnomaly() {
        assertEquals(listOf("同车道抢跑"), CliObserveHub.queueAnomalies(true))
        assertTrue(CliObserveHub.queueAnomalies(false).isEmpty())
    }

    @Test
    fun queueFromTasksKeepsRunAndWait() {
        val row = CliObserveHub.taskRow("fg", "收藏一句话+标签", "mnn_opencl", "4463be7e-aaaa", "https://x")
        val q = CliObserveHub.queueFromTasks(listOf(row), emptyList())
        assertTrue(q.timeline.startsWith("run=1;wait=0"))
        assertTrue(q.timeline.contains("fg:收藏一句话+标签"))
        assertTrue(q.timeline.contains("4463be7e"))
        assertTrue(q.anomalies.isEmpty())
    }

    @Test
    fun hitIdsCapsAndCounts() {
        val (count, shown) = CliObserveHub.hitIds((1..100).map { "hit.$it" }, limit = 80)
        assertEquals(100, count)
        assertEquals(80, shown.size)
        assertEquals("hit.1", shown.first())
    }

    @Test
    fun observeHits_keepsOnScreenTopFirst_andDropsOffscreen() {
        fun box(top: Float, left: Float = 0f) = CliHitTargets.Box(left, top, left + 10f, top + 10f)
        val off = "article.card.https://off.example/a"
        val lower = "article.card.https://on.example/lower"
        val upper = "article.card.https://on.example/upper"
        val (count, shown) = CliObserveHub.observeHits(
            listOf(
                off to box(900f),
                lower to box(200f),
                upper to box(40f),
            ),
            limit = 80,
        ) { it.top < 400f }
        assertEquals(2, count)
        assertEquals(listOf(upper, lower), shown)
        assertFalse(shown.contains(off))
    }
}
