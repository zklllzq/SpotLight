package com.xmankevin.lightspot.data.llm

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.coroutines.EmptyCoroutineContext

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.residency.OnDeviceModelResidencyController
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OnDeviceModelResidencyControllerTest {

    @Test
    fun `pressure flicker does not trigger second preload within min interval`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val residencyEnabled = MutableStateFlow(true)
        val demand = MutableStateFlow(true)

        val pressure = MutableStateFlow(ResourcePressureState(uiPerformanceProtected = true))
        val preloadCalls = AtomicInteger(0)
        val clock = AtomicLong(0L)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = { preloadCalls.incrementAndGet() },
            clockMillis = { clock.get() },
            preloadSummaryMinIntervalMs = 10_000L,
            modelResidencyEnabled = residencyEnabled,
            cpuResidencyDemand = demand,
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceUntilIdle()

        pressure.value = ResourcePressureState()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(1, preloadCalls.get())

        pressure.value = ResourcePressureState(uiPerformanceProtected = true)
        advanceTimeBy(50)
        advanceUntilIdle()
        pressure.value = ResourcePressureState()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(
            "second false→true edge within interval should not call preload again",
            1,
            preloadCalls.get(),
        )

        clock.set(15_000L)
        pressure.value = ResourcePressureState(uiPerformanceProtected = true)
        advanceTimeBy(50)
        advanceUntilIdle()
        pressure.value = ResourcePressureState()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(2, preloadCalls.get())
    }

    @Test
    fun `openCl ineligible does not skip unload or preload`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val residencyEnabled = MutableStateFlow(true)
        val pressure = MutableStateFlow(ResourcePressureState(uiPerformanceProtected = true))
        val preloadCalls = AtomicInteger(0)
        val eligible = MutableStateFlow(false)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = { preloadCalls.incrementAndGet() },
            isCpuResidencyEligible = { eligible.value },
            shouldPreloadForceCpu = { eligible.value },
            modelResidencyEnabled = residencyEnabled,
            cpuResidencyDemand = MutableStateFlow(true),
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceUntilIdle()

        pressure.value = ResourcePressureState()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(0, preloadCalls.get())
        assertFalse(c.shouldSkipSummaryIdleUnload())
        assertFalse(c.isCpuResidencyEffective())

        eligible.value = true
        // eligible 变化本身不触发 combine；再打一枪压力边沿
        pressure.value = ResourcePressureState(uiPerformanceProtected = true)
        advanceTimeBy(50)
        advanceUntilIdle()
        pressure.value = ResourcePressureState()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(1, preloadCalls.get())
        assertTrue(c.shouldSkipSummaryIdleUnload())
        assertTrue(c.isCpuResidencyEffective())
    }

    @Test
    fun `demand true to false unloads after debounce when main still loaded`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val residencyEnabled = MutableStateFlow(true)
        val demand = MutableStateFlow(true)
        val pressure = MutableStateFlow(ResourcePressureState())
        val unloadReasons = AtomicReference<String?>(null)
        val unloadCalls = AtomicInteger(0)
        val loaded = MutableStateFlow(true)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = {},
            unloadOnResidencyRelease = { reason ->
                unloadCalls.incrementAndGet()
                unloadReasons.set(reason)
                loaded.value = false
            },
            isCpuResidencyEligible = { true },
            shouldPreloadForceCpu = { true },
            mainBackendSnapshot = { loaded.value to "mnn_cpu" },
            demandDropDebounceMs = 1_200L,
            modelResidencyEnabled = residencyEnabled,
            cpuResidencyDemand = demand,
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertEquals(0, unloadCalls.get())
        assertTrue(c.isCpuResidencyEffective())

        demand.value = false
        advanceTimeBy(500)
        advanceUntilIdle()
        assertEquals("debounce not elapsed", 0, unloadCalls.get())

        advanceTimeBy(800)
        advanceUntilIdle()
        assertEquals(1, unloadCalls.get())
        assertEquals("demand_false", unloadReasons.get())
        assertFalse(c.isCpuResidencyEffective())
        assertFalse(c.shouldSkipSummaryIdleUnload())
    }

    @Test
    fun `demand flicker within debounce does not unload`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val demand = MutableStateFlow(true)
        val pressure = MutableStateFlow(ResourcePressureState())
        val unloadCalls = AtomicInteger(0)
        val loaded = MutableStateFlow(true)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = {},
            unloadOnResidencyRelease = { unloadCalls.incrementAndGet() },
            isCpuResidencyEligible = { true },
            shouldPreloadForceCpu = { true },
            mainBackendSnapshot = { loaded.value to "mnn_cpu" },
            demandDropDebounceMs = 1_200L,
            modelResidencyEnabled = MutableStateFlow(true),
            cpuResidencyDemand = demand,
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceTimeBy(700)
        advanceUntilIdle()

        demand.value = false
        advanceTimeBy(400)
        advanceUntilIdle()
        demand.value = true
        advanceTimeBy(1_000)
        advanceUntilIdle()
        assertEquals(0, unloadCalls.get())
        assertTrue(c.isCpuResidencyEffective())
    }

    @Test
    fun `demand drop waits for busy queue then unloads`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val demand = MutableStateFlow(true)
        val pressure = MutableStateFlow(ResourcePressureState())
        val unloadCalls = AtomicInteger(0)
        val loaded = MutableStateFlow(true)
        val busy = AtomicBoolean(true)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = {},
            unloadOnResidencyRelease = {
                unloadCalls.incrementAndGet()
                loaded.value = false
            },
            hasActiveOnDeviceSummaryWork = { busy.get() },
            isCpuResidencyEligible = { true },
            shouldPreloadForceCpu = { true },
            mainBackendSnapshot = { loaded.value to "mnn_cpu" },
            demandDropDebounceMs = 200L,
            releaseBusyPollMs = 100L,
            modelResidencyEnabled = MutableStateFlow(true),
            cpuResidencyDemand = demand,
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceTimeBy(700)
        advanceUntilIdle()

        demand.value = false
        advanceTimeBy(200)
        advanceUntilIdle()
        assertEquals("still busy", 0, unloadCalls.get())

        busy.set(false)
        advanceTimeBy(150)
        advanceUntilIdle()
        assertEquals(1, unloadCalls.get())
    }

    @Test
    fun `disabling residency switch releases unload`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val ds = OnDeviceLlmDataStore(ctx)
        val residencyEnabled = MutableStateFlow(true)
        val demand = MutableStateFlow(true)
        val pressure = MutableStateFlow(ResourcePressureState())
        val unloadReasons = AtomicReference<String?>(null)
        val unloadCalls = AtomicInteger(0)
        val loaded = MutableStateFlow(true)

        val c = OnDeviceModelResidencyController(
            scope = backgroundScope,
            onDeviceLlmDataStore = ds,
            resourcePressure = pressure,
            runPreloadSummaryForResidency = {},
            unloadOnResidencyRelease = { reason ->
                unloadCalls.incrementAndGet()
                unloadReasons.set(reason)
                loaded.value = false
            },
            isCpuResidencyEligible = { true },
            shouldPreloadForceCpu = { true },
            mainBackendSnapshot = { loaded.value to "mnn_cpu" },
            modelResidencyEnabled = residencyEnabled,
            cpuResidencyDemand = demand,
            preloadContext = EmptyCoroutineContext,
            collectContext = EmptyCoroutineContext,
        )
        c.start()
        advanceTimeBy(700)
        advanceUntilIdle()
        assertTrue(c.isCpuResidencyEffective())

        residencyEnabled.value = false
        advanceTimeBy(150)
        advanceUntilIdle()
        assertEquals(1, unloadCalls.get())
        assertEquals("residency_disabled", unloadReasons.get())
        assertFalse(c.shouldSkipSummaryIdleUnload())
    }
}
