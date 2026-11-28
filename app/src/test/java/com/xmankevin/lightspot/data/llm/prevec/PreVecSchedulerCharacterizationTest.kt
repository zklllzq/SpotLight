package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.data.llm.engine.MainLlmStatusSnapshot
import com.xmankevin.lightspot.data.prefs.EmbeddingBackendMode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段 5a 搬家前快照：预向量化双车道、三态门控、让路只问 Policy。
 * 注入后可见契约不得丢。文本锁之外，让路判定以真实输入驱动（异档不让路 / 同档让路）。
 * 车道执行器的行为例见 [PreVecLaneExecutorBehaviorTest]。
 */
class PreVecSchedulerCharacterizationTest {

    /** 主 LLM 已加载在 CPU：向量化档位 OpenCL（GPU）为异档 → 不让路、不等 generation idle。 */
    @Test
    fun contentionPolicy_differentTier_doesNotYield() {
        MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        try {
            assertFalse(
                NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                    configuredEmbeddingMode = EmbeddingBackendMode.OPENCL,
                    loadedEmbeddingBackend = "opencl",
                ),
            )
            assertFalse(
                NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding(
                    configuredEmbeddingMode = EmbeddingBackendMode.OPENCL,
                    loadedEmbeddingBackend = "opencl",
                ),
            )
        } finally {
            MainLlmStatusSnapshot.markUnloaded()
        }
    }

    /** 主 LLM 已加载在 CPU：向量化实际 backend 也是 CPU → 同档让路；主 LLM 卸载后同档也不让路。 */
    @Test
    fun contentionPolicy_sameTier_yieldsOnlyWhileMainLlmLoaded() {
        MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        try {
            assertTrue(
                NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                    configuredEmbeddingMode = EmbeddingBackendMode.CPU,
                    loadedEmbeddingBackend = "mnn_cpu",
                ),
            )
        } finally {
            MainLlmStatusSnapshot.markUnloaded()
        }
        assertFalse(
            NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork(
                configuredEmbeddingMode = EmbeddingBackendMode.CPU,
                loadedEmbeddingBackend = "mnn_cpu",
            ),
        )
    }

    /**
     * [PreVecWorkBlockers] 只缓存用户档位并转发给 Policy：
     * 未缓存档位 → 不让路；缓存 OpenCL 且主 LLM 在 CPU → 异档不让路；缓存 CPU → 同档让路。
     * 未装配 [PreVecGraph.runtime] 时主 LLM 加载中判定恒为 false（不因图未装配误挡）。
     */
    @Test
    fun workBlockers_useCachedEmbeddingMode_andDelegateTierDecisionToPolicy() {
        val previousRuntime = PreVecGraph.runtime
        PreVecGraph.runtime = null
        MainLlmStatusSnapshot.markLoaded("mnn_cpu")
        try {
            PreVecWorkBlockers.cacheEmbeddingBackendMode("")
            assertFalse(PreVecWorkBlockers.shouldYieldPreVectorizationToOnDeviceLlmQueue())

            PreVecWorkBlockers.cacheEmbeddingBackendMode(EmbeddingBackendMode.OPENCL)
            assertFalse("异档（OpenCL 向量化 vs CPU 主 LLM）不得让路", PreVecWorkBlockers.shouldYieldPreVectorizationToOnDeviceLlmQueue())

            PreVecWorkBlockers.cacheEmbeddingBackendMode(EmbeddingBackendMode.CPU)
            assertTrue("同档（CPU vs CPU）须让路", PreVecWorkBlockers.shouldYieldPreVectorizationToOnDeviceLlmQueue())

            assertFalse("图未装配时不得判定为主 LLM 加载中", PreVecWorkBlockers.isBlockedByMainLlmModelLoad())
        } finally {
            PreVecWorkBlockers.cacheEmbeddingBackendMode("")
            MainLlmStatusSnapshot.markUnloaded()
            PreVecGraph.runtime = previousRuntime
        }
    }

    @Test
    fun scheduler_exposesDualLaneAndModeCallbacks() {
        val scheduler = SourceGuard.read("data/llm/prevec/PreVecScheduler.kt")
        assertTrue(scheduler.hasCode("enum class PreVecLane { STANDARD, ENHANCEMENT }"))
        assertTrue(scheduler.hasCode("fun onEnterPausedInteractive("))
        assertTrue(scheduler.hasCode("fun onEnterConcession("))
        assertTrue(scheduler.hasCode("fun onEnterFull("))
        assertTrue(scheduler.hasCode("fun startMainLoop()"))
        assertTrue(scheduler.hasCode("fun wakeNotInterestedConsolidation()"))
        assertTrue(scheduler.hasCode("PreVecLaneExecutor("))
        assertTrue(scheduler.hasCode("internal val stores: PreVecSchedulerHost"))
        assertTrue(scheduler.hasCode("internal val runtime: PreVecLaneHost"))
        assertTrue(scheduler.hasCode("internal val notifier: PreVecNotifierHost"))
        assertFalse(scheduler.hasCode("AppContainer."))
    }

    @Test
    fun workBlockers_delegateContentionToPolicy() {
        val blockers = SourceGuard.read("data/llm/prevec/PreVecWorkBlockers.kt")
        assertTrue(blockers.hasCode("NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding"))
        assertTrue(blockers.hasCode("NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork"))
        assertTrue(blockers.hasCode("fun isBlockedForBackgroundGate()"))
        assertFalse(blockers.hasCode("AppContainer."))
    }

    @Test
    fun runModeGate_keepsThreeStates() {
        val gate = SourceGuard.read("data/llm/prevec/PreVecRunModeGate.kt")
        assertTrue(gate.hasCode("PAUSED_INTERACTIVE"))
        assertTrue(gate.hasCode("RUNNING_CONCESSION"))
        assertTrue(gate.hasCode("RUNNING_FULL"))
    }
}
