package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.inference.MnnContextMetrics
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorTokenMetricsTest {

    @Test
    fun mergeMnnContextJson_sumsGenSeqLenAndDecodeUs() {
        val first = """{"gen_seq_len":400,"decode_us":100000000,"prefill_us":5000000,"prompt_len":120}"""
        val second = """{"gen_seq_len":544,"decode_us":150000000,"prefill_us":6000000,"prompt_len":80}"""
        val merged = InferenceTaskCoordinator.mergeMnnContextJson(first, second)
        val metrics = InferenceTaskCoordinator.parseMnnContextMetrics(merged)
        assertEquals(944, metrics.totalTokens)
        assertEquals(944, metrics.genSeqLen)
        assertEquals(250_000_000L, metrics.decodeUs)
        assertEquals(11_000_000L, metrics.prefillUs)
        assertEquals(3.776, metrics.tokensPerSec!!, 0.01)
    }

    @Test
    fun resolveTokenMetricsForHistory_hybridPrefersCloudOverStaleMnn() {
        val mnn = MnnContextMetrics(
            totalTokens = 944,
            tokensPerSec = 3.5,
            prefillUs = null,
            decodeUs = null,
            sampleUs = null,
            promptLen = null,
            genSeqLen = 944,
            hardwareBackend = "mnn_cpu",
        )
        val (tokens, tps) = InferenceTaskCoordinator.resolveTokenMetricsForHistory(
            backend = InferenceBackendLabels.HYBRID_BACKEND,
            mnnMetrics = mnn,
            cloudTotalTokens = 2100,
            cloudTokensPerSec = 18.2,
            durationMs = 120_000L,
        )
        assertEquals(2100, tokens)
        assertEquals(18.2, tps!!, 0.001)
    }

    @Test
    fun resolveTokenMetricsForHistory_pureOnDeviceUsesMnn() {
        val mnn = MnnContextMetrics(
            totalTokens = 512,
            tokensPerSec = 4.2,
            prefillUs = null,
            decodeUs = null,
            sampleUs = null,
            promptLen = null,
            genSeqLen = 512,
            hardwareBackend = "mnn_cpu",
        )
        val (tokens, tps) = InferenceTaskCoordinator.resolveTokenMetricsForHistory(
            backend = "端侧",
            mnnMetrics = mnn,
            cloudTotalTokens = null,
            cloudTokensPerSec = null,
            durationMs = 90_000L,
        )
        assertEquals(512, tokens)
        assertEquals(4.2, tps!!, 0.001)
    }

    @Test
    fun resolveTokenMetricsForHistory_hybridWithoutCloudReturnsNull() {
        val mnn = MnnContextMetrics(
            totalTokens = 944,
            tokensPerSec = 3.5,
            prefillUs = null,
            decodeUs = null,
            sampleUs = null,
            promptLen = null,
            genSeqLen = 944,
            hardwareBackend = null,
        )
        val (tokens, tps) = InferenceTaskCoordinator.resolveTokenMetricsForHistory(
            backend = "云端+端侧",
            mnnMetrics = mnn,
            cloudTotalTokens = null,
            cloudTokensPerSec = null,
            durationMs = 60_000L,
        )
        assertNull(tokens)
        assertNull(tps)
    }
}
