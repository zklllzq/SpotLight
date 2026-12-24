package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.data.prefs.ForcedBackendTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CliCoreContractTest {

    private val ready = CliWarmState(homeInteractive = true, pageLogicBound = true, glassReady = false)
    private val filledObserve = CliObserveSnapshot(
        logs = CliLogsObserve(complete = false, pumpAttached = false, lineCount = 0, note = "泵空或未齐"),
        ui = CliUiObserve(route = null, visible = false, summary = "route-pending"),
        persist = CliPersistObserve(changed = false, summary = "unchanged files=0"),
        runtime = CliRuntimeObserve(
            wallClockMs = 0,
            jankCount = 0,
            glass = CliGlassSampleState.NOT_YET_SAMPLED,
            captureInterference = false,
            note = "glass=NOT_YET_SAMPLED;roles=none;warm=false",
        ),
    )

    @Test
    fun pingDoesNotWaitForGlass() {
        assertTrue(CliWarmPolicy.canDispatch(ready))
        assertFalse(CliWarmPolicy.blockedByGlass(ready))
    }

    @Test
    fun handshakeSkipsWarmGate() {
        assertTrue(CliWarmPolicy.isHandshake("ping"))
        assertTrue(CliWarmPolicy.isHandshake("observe.env"))
        assertTrue(CliWarmPolicy.isHandshake("handbook"))
        assertTrue(CliWarmPolicy.isHandshake("catalog"))
        assertFalse(CliWarmPolicy.isHandshake("settings.more.hdr"))
        val cold = ready.copy(homeInteractive = false, pageLogicBound = false)
        val col = CliDispatchRules.evaluate(
            CliCatalog.requireRegistered("ping"),
            CliDispatchContext(warm = cold, handshake = true, wired = true),
        )
        assertEquals(CliCommandOutcome.SUCCESS, col.outcome)
    }

    @Test
    fun waitUntilReadySeesLaterBind() {
        var ticks = 0
        val ok = CliWarmPolicy.waitUntilDispatchReady(
            timeoutMs = 200,
            pollMs = 10,
            state = {
                ticks += 1
                if (ticks >= 3) ready else ready.copy(pageLogicBound = false)
            },
            sleep = {},
            clockMs = { ticks * 10L },
        )
        assertTrue(ok)
    }

    @Test
    fun dispatchWireUsesJourneyNotBind() {
        assertTrue(CliDispatchWire.isWired("settings.more.hdr", mapOf("enabled" to "1")))
        assertTrue(CliDispatchWire.isWired("ping", emptyMap()))
        assertFalse(CliDispatchWire.hostReady("debug.tts"))
    }

    @Test
    fun warmBlocksWhenHomeNotInteractive() {
        val cold = ready.copy(homeInteractive = false)
        assertFalse(CliWarmPolicy.canDispatch(cold))
        val col = CliDispatchRules.evaluate(CliCatalog.requireRegistered("nav.tab.settings"), CliDispatchContext(warm = cold))
        assertEquals(CliCommandOutcome.WARM_TIMEOUT, col.outcome)
    }

    @Test
    fun arriveNeedsSettleRouteAndVisible() {
        assertFalse(
            CliArrive.arrived(
                CliArriveInput(settleElapsedMs = 0, settleRequiredMs = 200, routeMatches = true, uiVisible = true),
            ),
        )
        assertFalse(
            CliArrive.arrived(
                CliArriveInput(settleElapsedMs = 200, settleRequiredMs = 200, routeMatches = true, uiVisible = false),
            ),
        )
        assertTrue(
            CliArrive.arrived(
                CliArriveInput(settleElapsedMs = 200, settleRequiredMs = 200, routeMatches = true, uiVisible = true),
            ),
        )
    }

    @Test
    fun commandSuccessNotRewrittenByIncompleteObserve() {
        val cmd = CliCommandColumn(CliCommandOutcome.SUCCESS, arrived = true)
        val kept = CliObservePolicy.commandOutcomeUnchangedByObserve(cmd, observeComplete = false)
        assertEquals(CliCommandOutcome.SUCCESS, kept.outcome)
    }

    @Test
    fun firstGlassEmptyIsNotYetSampled() {
        val state = CliObservePolicy.glassState(probeInstalled = false, mapComplete = false)
        assertEquals(CliGlassSampleState.NOT_YET_SAMPLED, state)
        assertFalse(CliObservePolicy.glassObserveFailed(state))
    }

    @Test
    fun claimedSamplingButEmptyFailsObserve() {
        val state = CliObservePolicy.glassState(probeInstalled = true, mapComplete = false)
        assertEquals(CliGlassSampleState.CLAIMED_SAMPLING_BUT_EMPTY, state)
        assertTrue(CliObservePolicy.glassObserveFailed(state))
    }

    @Test
    fun completeRoleMapIsPresentEvenIfNoneAttached() {
        val state = CliObservePolicy.glassState(probeInstalled = true, mapComplete = true)
        assertEquals(CliGlassSampleState.PRESENT, state)
        assertFalse(CliObservePolicy.glassObserveFailed(state))
    }

    @Test
    fun observeWaitSeesLaterProbes() {
        var ticks = 0
        val ok = CliWarmPolicy.waitUntilObserveReady(
            timeoutMs = 200,
            pollMs = 10,
            probes = {
                ticks += 1
                ticks >= 3
            },
            sleep = {},
            clockMs = { ticks * 10L },
        )
        assertTrue(ok)
    }

    @Test
    fun logsIncompleteWithoutPump() {
        assertFalse(CliObservePolicy.logsComplete(pumpAttached = false, lineCount = 12))
        assertTrue(CliObservePolicy.logsComplete(pumpAttached = true, lineCount = 1))
    }

    @Test
    fun featureGateUnavailable() {
        val entry = CliCatalog.requireRegistered("nav.settings.brief_builder")
        val col = CliDispatchRules.evaluate(
            entry,
            CliDispatchContext(warm = ready, featureEnabled = false, wired = true),
        )
        assertEquals(CliCommandOutcome.UNAVAILABLE, col.outcome)
        assertTrue(col.reason.orEmpty().contains("没有这项"))
        assertTrue(CliCatalog.get("nav.settings.reading_insights") == null)
    }

    @Test
    fun candybarPhoneGateUnavailableOnLargeScreen() {
        val entry = CliCatalog.requireRegistered("settings.more.candybar")
        assertEquals("candybar_phone", entry.featureGate)
        val col = CliDispatchRules.evaluate(
            entry,
            CliDispatchContext(warm = ready, featureEnabled = false, wired = true),
        )
        assertEquals(CliCommandOutcome.UNAVAILABLE, col.outcome)
        assertTrue(col.reason.orEmpty().contains("不显示直板机横屏开关"))
    }

    @Test
    fun missingContentDistinctFromFailure() {
        val entry = CliCatalog.requireRegistered("article.open")
        val col = CliDispatchRules.evaluate(
            entry,
            CliDispatchContext(warm = ready, hasRequiredContent = false, wired = true),
        )
        assertEquals(CliCommandOutcome.MISSING_CONTENT, col.outcome)
    }

    @Test
    fun interruptDoesNotAutoContinue() {
        val col = CliDispatchRules.evaluate(
            CliCatalog.requireRegistered("list.scroll.home"),
            CliDispatchContext(warm = ready, humanInterrupted = true, wired = true),
        )
        assertEquals(CliCommandOutcome.INTERRUPTED, col.outcome)
    }

    @Test
    fun destructiveRequiresConfirm() {
        val entry = CliCatalog.requireRegistered("data.cleanup.confirm")
        val denied = CliDispatchRules.evaluate(entry, CliDispatchContext(warm = ready, confirmed = false, wired = true))
        assertEquals(CliCommandOutcome.FAILURE, denied.outcome)
        val ok = CliDispatchRules.evaluate(entry, CliDispatchContext(warm = ready, confirmed = true, wired = true))
        assertEquals(CliCommandOutcome.SUCCESS, ok.outcome)
    }

    @Test
    fun forcedTierOnly012() {
        assertEquals(ForcedBackendTier.AUTO, CliForcedTier.parse(0))
        assertEquals(ForcedBackendTier.GPU_OPENCL, CliForcedTier.parse(1))
        assertEquals(ForcedBackendTier.CPU, CliForcedTier.parse(2))
        assertEquals(ForcedBackendTier.HEXAGON, CliForcedTier.parse(3))
        assertNull(CliForcedTier.parse(4))
        assertNull(CliForcedTier.parse(-1))
    }

    @Test
    fun catalogEntriesDeclareBothChains() {
        CliCatalog.entries.forEach { e ->
            assertTrue(e.id, e.portraitChain.isNotBlank())
            assertTrue(e.id, e.landscapeChain.isNotBlank())
        }
    }

    @Test
    fun envelopeAlwaysHasFourObserveColumns() {
        val env = CliResults.success("c1", "ping", filledObserve)
        assertTrue(env.observe.columnsPresent())
        assertFalse(CliObserveSnapshot().columnsPresent())
        assertEquals(CliCommandOutcome.SUCCESS, env.command.outcome)
    }

    @Test
    fun rejectAssignRouteAndTeleportAndTruncate() {
        val nav = CliCatalog.requireRegistered("nav.tab.settings")
        assertEquals(
            CliCommandOutcome.FAILURE,
            CliDispatchRules.evaluate(nav, CliDispatchContext(warm = ready, wired = true, assignRouteOnly = true)).outcome,
        )
        val scroll = CliCatalog.requireRegistered("list.scroll.home")
        assertEquals(
            CliCommandOutcome.FAILURE,
            CliDispatchRules.evaluate(scroll, CliDispatchContext(warm = ready, wired = true, scrollTeleport = true)).outcome,
        )
        val article = CliCatalog.requireRegistered("article.open")
        assertEquals(
            CliCommandOutcome.FAILURE,
            CliDispatchRules.evaluate(
                article,
                CliDispatchContext(warm = ready, wired = true, bodyTruncated = true),
            ).outcome,
        )
    }
}
