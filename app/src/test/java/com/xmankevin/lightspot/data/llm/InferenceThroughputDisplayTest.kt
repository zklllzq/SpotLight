package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay
class InferenceThroughputDisplayTest {

    @Test
    fun resolve_preVectorization_showsItemsPerSecWithoutUnitInValue() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "bg_prevec_1",
                taskType = "后台预向量化",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                modelPipeline = "QNN NPU",
                pipelineDescription = "Embedding",
                itemCount = 10,
            ),
        )
        assertEquals("2.00", detail.throughput.valueText)
        assertEquals("条/秒", detail.throughput.label)
        assertFalse(detail.throughput.appendUnitToValue)
        assertEquals("处理条数", detail.secondaryTitle)
        assertEquals("10", detail.secondary.valueText)
        assertEquals("本轮条数", detail.secondary.label)
    }

    @Test
    fun formatItemsPerSec_returnsNullWhenNoItems() {
        assertEquals(null, InferenceThroughputDisplay.formatItemsPerSec(0, 5000L))
        assertEquals(null, InferenceThroughputDisplay.formatItemsPerSec(null, 5000L))
    }

    @Test
    fun resolve_cloud_withoutTokenTelemetry_usesFirstByteAndStreamMs() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "cloud_1",
                taskType = "翻译",
                backend = "云端",
                articleTitle = "t",
                articleLink = "https://example.com",
                completedAt = 1L,
                durationMs = 3000L,
                firstTokenMs = 420L,
                streamMs = 2100L,
                pipelineDescription = "DeepSeek V4 Flash",
            ),
        )
        assertEquals("首包时延", detail.throughputTitle)
        assertEquals("420", detail.throughput.valueText)
        assertEquals("毫秒", detail.throughput.label)
        assertEquals("流式耗时", detail.secondaryTitle)
        assertEquals("2100", detail.secondary.valueText)
        assertFalse(InferenceThroughputDisplay.hasUsableTokenMetrics(
            InferenceTaskRecord(
                taskId = "cloud_1",
                taskType = "翻译",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 1L,
            ),
        ))
    }

    @Test
    fun resolve_cloud_withLegacyTokenFields_stillShowsTokenMetrics() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "cloud_legacy",
                taskType = "翻译",
                backend = "云端",
                articleTitle = "t",
                articleLink = "https://example.com",
                completedAt = 1L,
                durationMs = 3000L,
                totalTokens = 120,
                tokensPerSec = 45.2,
                pipelineDescription = "DeepSeek V4 Flash",
            ),
        )
        assertEquals("吞吐性能", detail.throughputTitle)
        assertEquals("45.2", detail.throughput.valueText)
        assertFalse(detail.throughput.appendUnitToValue)
        assertEquals("Token/秒", detail.throughput.label)
        assertEquals("Token 总数", detail.secondaryTitle)
        assertEquals("120", detail.secondary.valueText)
    }

    @Test
    fun resolve_onDeviceGenerative_withoutTps_doesNotFabricateSpeed() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "local_1",
                taskType = "每日简报",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 8000L,
                modelPipeline = "QNN NPU",
                pipelineDescription = "Main Lite",
            ),
        )
        assertEquals("—", detail.throughput.valueText)
        assertEquals("Token/秒", detail.throughput.label)
        assertEquals("Main", detail.throughput.modelLabel)
    }

    @Test
    fun formatMeasuredThroughputFooter_embeddingUsesItemsPerSec() {
        val footer = InferenceThroughputDisplay.formatMeasuredThroughputFooter(
            InferenceTaskRecord(
                taskId = "bg",
                taskType = "后台增强预向量化",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 4000L,
                itemCount = 8,
            ),
        )
        assertEquals("实测吞吐：2.00 条/秒 · 共 8 条", footer)
    }

    @Test
    fun formatHistoryCardMetricsLine_cloudWithTokens_matchesDetailSemantics() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "c1",
                taskType = "翻译",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 3000L,
                totalTokens = 88,
                tokensPerSec = 22.0,
            ),
            durationLabel = "3 秒",
        )
        assertEquals("耗时 3 秒 · 22.0 Token/秒 · 88 Tokens", line)
    }

    @Test
    fun metricValueForCard_millisColumnFormatsSecondsWhenAtLeastOneSecond() {
        val metric = InferenceThroughputDisplay.Metric(
            valueText = "1500",
            label = "毫秒",
        )
        assertEquals("1.50s", InferenceThroughputDisplay.metricValueForCard(metric))
        assertEquals("", InferenceThroughputDisplay.metricLabelForCard(metric))
    }

    @Test
    fun formatHistoryCardMetricsLine_cloudWithoutTokens_showsFirstByteAndStream() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "c2",
                taskType = "翻译",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 3000L,
                firstTokenMs = 400L,
                streamMs = 2200L,
            ),
            durationLabel = "3 秒",
        )
        assertEquals("耗时 3 秒 · 首包 400ms · 流式 2.20s", line)
    }

    @Test
    fun formatHistoryCardMetricsLine_embedding_showsItemsPerSecAndCount() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "e1",
                taskType = "后台预向量化",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                itemCount = 10,
            ),
            durationLabel = "5 秒",
        )
        assertEquals("耗时 5 秒 · 2.00 条/秒 · 共 10 条", line)
    }

    @Test
    fun formatHistoryTokenCount_singularAndPlural() {
        assertEquals("1 Token", InferenceThroughputDisplay.formatHistoryTokenCount("1"))
        assertEquals("88 Tokens", InferenceThroughputDisplay.formatHistoryTokenCount("88"))
        assertEquals(null, InferenceThroughputDisplay.formatHistoryTokenCount("—"))
    }

    @Test
    fun formatHistoryCardMetricsLine_onDeviceWithTokens_showsTokenCountNotContextLabel() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "d1",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 8000L,
                totalTokens = 42,
                tokensPerSec = 5.5,
            ),
            durationLabel = "8 秒",
        )
        assertEquals("耗时 8 秒 · 5.5 Token/秒 · 42 Tokens", line)
    }

    @Test
    fun resolveModelLabel_extractsBillionParamOnlyWhenPresentInName() {
        val label = InferenceThroughputDisplay.resolveModelLabel(
            InferenceTaskRecord(
                taskId = "x",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 1L,
                modelPipeline = "DeepSeek-R1-7B",
            ),
        )
        assertEquals("7B", label)
    }

    @Test
    fun formatPrefillTokensPerSec_computesFromPromptLenAndPrefillUs() {
        val tps = InferenceThroughputDisplay.formatPrefillTokensPerSec(
            InferenceTaskRecord(
                taskId = "p1",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                promptLen = 100,
                prefillUs = 500_000L,
            ),
        )
        assertEquals("200.0", tps)
    }

    @Test
    fun formatPrefillTokensPerSec_nullWhenMissingMetrics() {
        assertEquals(null, InferenceThroughputDisplay.formatPrefillTokensPerSec(
            InferenceTaskRecord(
                taskId = "p2",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                promptLen = 0,
                prefillUs = 500_000L,
            ),
        ))
        assertEquals(null, InferenceThroughputDisplay.formatPrefillTokensPerSec(
            InferenceTaskRecord(
                taskId = "p3",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                promptLen = 100,
                prefillUs = null,
            ),
        ))
    }

    @Test
    fun resolve_hybridPodcast_showsDeepSeekTokenMetricsInDetailGrid() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "hybrid-pod-1",
                taskType = "文章播客",
                backend = "云端+端侧",
                articleTitle = "t",
                articleLink = null,
                completedAt = 1L,
                durationMs = 15_000L,
                totalTokens = 256,
                tokensPerSec = 12.3,
                firstTokenMs = 420L,
                streamMs = 2100L,
                pipelineDescription = "DeepSeek V4 Flash → 系统 TTS",
                stageEvents = listOf(
                    InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 3000L),
                ),
            ),
        )
        assertEquals("吞吐性能", detail.throughputTitle)
        assertEquals("12.3", detail.throughput.valueText)
        assertEquals("Token/秒", detail.throughput.label)
        assertEquals("Token 总数", detail.secondaryTitle)
        assertEquals("256", detail.secondary.valueText)
    }

    @Test
    fun formatHistoryCardMetricsLine_hybridPodcast_showsDurationTokenSpeedAndCount() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "hybrid-pod-2",
                taskType = "文章播客",
                backend = "云端+端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 15_000L,
                totalTokens = 256,
                tokensPerSec = 12.3,
                stageEvents = listOf(
                    InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 3000L),
                ),
            ),
            durationLabel = "15 秒",
        )
        assertEquals("耗时 15 秒 · 12.3 Token/秒 · 256 Tokens", line)
    }

    @Test
    fun resolve_onDevicePodcast_showsMainTokenMetrics() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "local-pod-1",
                taskType = "文章播客",
                backend = "QNN NPU",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 45_000L,
                totalTokens = 180,
                tokensPerSec = 8.5,
                pipelineDescription = "Main → TTS",
            ),
        )
        assertEquals("吞吐性能", detail.throughputTitle)
        assertEquals("8.5", detail.throughput.valueText)
        assertEquals("Token 总数", detail.secondaryTitle)
        assertEquals("180", detail.secondary.valueText)
    }

    @Test
    fun formatHistoryCardMetricsLine_onDevicePodcast_usesTotalDurationMs() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "local-pod-2",
                taskType = "文章播客",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 45_000L,
                totalTokens = 180,
                tokensPerSec = 8.5,
            ),
            durationLabel = "45 秒",
        )
        assertEquals("耗时 45 秒 · 8.5 Token/秒 · 180 Tokens", line)
    }

    @Test
    fun resolve_volcanoCloudPodcast_keepsFirstByteAndStreamMetrics() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "volcano-pod-1",
                taskType = "播客（单人云端）",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 8000L,
                firstTokenMs = 500L,
                streamMs = 3000L,
                pipelineDescription = "火山引擎",
            ),
        )
        assertEquals("首包时延", detail.throughputTitle)
        assertEquals("500", detail.throughput.valueText)
        assertEquals("流式耗时", detail.secondaryTitle)
        assertEquals("3000", detail.secondary.valueText)
    }

    @Test
    fun formatHistoryCardMetricsLine_volcanoCloudPodcast_showsFirstByteAndStream() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "volcano-pod-2",
                taskType = "播客（单人云端）",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 8000L,
                firstTokenMs = 500L,
                streamMs = 3000L,
            ),
            durationLabel = "8 秒",
        )
        assertEquals("耗时 8 秒 · 首包 500ms · 流式 3.00s", line)
    }

    @Test
    fun resolve_aiSearch_withMainModelTokens_showsGenerativeMetrics() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "ai-search-1",
                taskType = "AI 搜索",
                backend = "端侧",
                articleTitle = "关键词",
                articleLink = null,
                completedAt = 1L,
                durationMs = 6000L,
                totalTokens = 64,
                tokensPerSec = 10.0,
                pipelineDescription = "Main → Embedding",
                searchResultLinks = listOf("a", "b", "c"),
            ),
        )
        assertEquals("吞吐性能", detail.throughputTitle)
        assertEquals("10.0", detail.throughput.valueText)
        assertEquals("Token 总数", detail.secondaryTitle)
        assertEquals("64", detail.secondary.valueText)
    }

    @Test
    fun resolve_aiSearch_embeddingOnly_showsItemsPerSecAndCount() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "ai-search-2",
                taskType = "AI 搜索",
                backend = "端侧",
                articleTitle = "关键词",
                articleLink = null,
                completedAt = 1L,
                durationMs = 2000L,
                pipelineDescription = "Embedding",
                searchResultLinks = listOf("a", "b", "c", "d", "e"),
            ),
        )
        assertEquals("吞吐性能", detail.throughputTitle)
        assertEquals("2.50", detail.throughput.valueText)
        assertEquals("条/秒", detail.throughput.label)
        assertEquals("处理条数", detail.secondaryTitle)
        assertEquals("5", detail.secondary.valueText)
    }

    @Test
    fun formatHistoryCardMetricsLine_aiSearch_embeddingOnly_matchesEmbeddingSemantics() {
        val line = InferenceThroughputDisplay.formatHistoryCardMetricsLine(
            InferenceTaskRecord(
                taskId = "ai-search-3",
                taskType = "AI 搜索",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 2000L,
                pipelineDescription = "Embedding",
                searchResultLinks = listOf("a", "b", "c", "d", "e"),
            ),
            durationLabel = "2 秒",
        )
        assertEquals("耗时 2 秒 · 2.50 条/秒 · 共 5 条", line)
    }

    @Test
    fun formatMeasuredThroughputFooter_hybridAlignsWithTokenAndTtsThroughput() {
        val footer = InferenceThroughputDisplay.formatMeasuredThroughputFooter(
            InferenceTaskRecord(
                taskId = "hybrid-footer",
                taskType = "文章播客",
                backend = "云端+端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 12000L,
                totalTokens = 88,
                tokensPerSec = 11.0,
                firstTokenMs = 400L,
                streamMs = 2200L,
                stageEvents = listOf(
                    InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 2000L),
                ),
            ),
        )
        assertEquals(
            "端云分步：11.0 Token/秒 · 88 tokens · 云端首包 400ms · 流式 2.20s · TTS 0.5 轮/秒",
            footer,
        )
    }

    @Test
    fun formatMeasuredThroughputFooter_onDeviceSeparatesPrefillAndDecode() {
        val footer = InferenceThroughputDisplay.formatMeasuredThroughputFooter(
            InferenceTaskRecord(
                taskId = "g1",
                taskType = "翻译",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 8000L,
                promptLen = 80,
                prefillUs = 400_000L,
                totalTokens = 120,
                tokensPerSec = 15.5,
            ),
        )
        assertEquals("实测吞吐：Prefill 200.0 t/s · Decode 15.5 t/s · 120 tokens", footer)
    }

    @Test
    fun resolve_openClChunkCompile_replacesTokenMetrics() {
        val detail = InferenceThroughputDisplay.resolveDetailMetrics(
            InferenceTaskRecord(
                taskId = "ocl-metrics",
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main OpenCL 分块编译",
                articleLink = null,
                completedAt = 1L,
                durationMs = 180_000L,
                modelPipeline = "GPU (OpenCL)",
                pipelineDescription = "Main",
                stageEvents = listOf(
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(1),
                        "编译 size=1",
                        durationMs = 400L,
                        detail = "size=1 wall_ms=400 memStartMb=2048 memEndMb=2040",
                    ),
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(2),
                        "编译 size=2",
                        durationMs = 173_000L,
                        detail = "size=2 wall_ms=173000 memStartMb=2040 memEndMb=1980",
                    ),
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.STAGE_FLUSH,
                        "写盘缓存",
                        durationMs = 200L,
                        detail = "cacheBytes=4823449 memStartMb=2048 memEndMb=1980 ok=2 fail=0",
                    ),
                ),
            ),
        )
        assertEquals("最慢档", detail.throughputTitle)
        assertEquals("173.00s", detail.throughput.valueText)
        assertEquals("size=2", detail.throughput.label)
        assertEquals("缓存体积", detail.secondaryTitle)
        assertEquals("4.6 MB", detail.secondary.valueText)
    }

    @Test
    fun formatMeasuredThroughputFooter_openClChunkCompileUsesCompileMetrics() {
        val footer = InferenceThroughputDisplay.formatMeasuredThroughputFooter(
            InferenceTaskRecord(
                taskId = "ocl-footer",
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main Lite OpenCL 分块编译",
                articleLink = null,
                completedAt = 1L,
                durationMs = 180_000L,
                stageEvents = listOf(
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.chunkStageId(2),
                        "编译 size=2",
                        durationMs = 173_000L,
                        detail = "size=2 wall_ms=173000 memStartMb=2048 memEndMb=1980",
                    ),
                    InferenceStageEvent(
                        OpenClChunkCompileMetrics.STAGE_FLUSH,
                        "写盘缓存",
                        durationMs = 200L,
                        detail = "cacheBytes=4823449 memStartMb=2048 memEndMb=1980 ok=1 fail=0",
                    ),
                ),
            ),
        )
        assertEquals(
            "分块编译：1/1 档 · 最慢 size=2 173.00s · 缓存 4.6 MB · 2048 → 1980 MB（Δ -68）",
            footer,
        )
    }
}
