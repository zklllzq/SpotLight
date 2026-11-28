package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
import com.xmankevin.lightspot.data.llm.inference.MnnContextMetrics
import com.xmankevin.lightspot.data.llm.inference.PreVecStageEvents
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.podcast.PodcastInferenceStages
class InferenceStageEventMergeTest {

    @Test
    fun mergeCloudStageEvents_sumsDuplicateStageIds() {
        val merged = InferenceStageEventMerge.mergeCloudStageEvents(
            listOf(
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 120L),
                InferenceStageEvent("request", "请求", durationMs = 80L),
                InferenceStageEvent("first_byte", "首包", durationMs = 200L),
                InferenceStageEvent("stream", "流式", durationMs = 900L),
            ),
        )
        assertEquals(listOf("auth", "request", "first_byte", "stream"), merged.map { it.stageId })
        assertEquals(200L, merged.first { it.stageId == "request" }.durationMs)
    }

    @Test
    fun resolveCloudStagesForRecord_fallsBackWhenEmpty() {
        val stages = InferenceStageEventMerge.resolveCloudStagesForRecord(null, durationMs = 1000L)
        assertTrue(stages.size >= 3)
        assertEquals(1000L, stages.sumOf { it.durationMs })
    }

    @Test
    fun mergeVolcPodcastDisplayStages_collapsesLegacyRoundsIntoSingleStream() {
        val stages = InferenceStageEventMerge.mergeVolcPodcastDisplayStages(
            listOf(
                InferenceStageEvent("auth", "WebSocket 建连", durationMs = 40L),
                InferenceStageEvent("request", "等待首包", durationMs = 200L),
                InferenceStageEvent("first_byte", "首包音频", durationMs = 1L),
                InferenceStageEvent("volc_head", "片头音乐", durationMs = 100L),
                InferenceStageEvent("volc_round_1", "对话 1", durationMs = 400L),
                InferenceStageEvent("volc_round_2", "对话 2", durationMs = 300L),
                InferenceStageEvent("complete", "完成", durationMs = 1L),
            ),
        )
        assertEquals(
            listOf("auth", "request", "first_byte", "volc_head", "stream", "complete"),
            stages.map { it.stageId },
        )
        assertEquals(700L, stages.first { it.stageId == "stream" }.durationMs)
    }

    @Test
    fun deriveCloudMetricsFromStageEvents_sumsAuthRequestAndVolcStream() {
        val (first, stream) = InferenceStageEventMerge.deriveCloudMetricsFromStageEvents(
            listOf(
                InferenceStageEvent("auth", "鉴权", durationMs = 10L),
                InferenceStageEvent("request", "请求", durationMs = 90L),
                InferenceStageEvent("first_byte", "首包", durationMs = 1L),
                InferenceStageEvent("volc_round_1", "对话 1", durationMs = 500L),
            ),
        )
        assertEquals(101L, first)
        assertEquals(500L, stream)
    }

    @Test
    fun buildPreVecRunStageEvents_collapsesMultiBatchChunksToTwoStages() {
        val batchStages = listOf(
            InferenceStageEvent("load_model_b1", "加载 Embedding", durationMs = 200L),
            InferenceStageEvent("load_model_b2", "加载 Embedding", durationMs = 150L),
            InferenceStageEvent("encode_chunk_1", "编码 1/3", durationMs = 400L),
            InferenceStageEvent("encode_chunk_2", "编码 2/3", durationMs = 380L),
            InferenceStageEvent("encode_chunk_3", "编码 3/3", durationMs = 370L),
        )
        val stages = PreVecStageEvents.buildPreVecRunStageEvents(
            totalDurationMs = 5000L,
            totalLoadMs = 350L,
            encodeStages = batchStages,
            itemCount = 7,
        )
        assertEquals(2, stages.size)
        assertEquals("load_model", stages[0].stageId)
        assertEquals(350L, stages[0].durationMs)
        assertEquals("encode", stages[1].stageId)
        assertEquals(1150L, stages[1].durationMs)
        assertTrue(stages[1].label.contains("向量编码"))
    }

    @Test
    fun collapsePreVecTimelineStages_mergesConsecutiveLoadsAndEncodes() {
        val collapsed = PreVecStageEvents.collapsePreVecTimelineStages(
            stages = listOf(
                InferenceStageEvent("load_model_a", "加载 Embedding", durationMs = 100L),
                InferenceStageEvent("load_model_b", "加载 Embedding", durationMs = 80L),
                InferenceStageEvent("encode_chunk_1", "增强融合 1/2", durationMs = 200L),
                InferenceStageEvent("encode_chunk_2", "增强融合 2/2", durationMs = 180L),
            ),
            itemCount = 5,
            encodePhase = SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
        )
        assertEquals(2, collapsed.size)
        assertEquals(180L, collapsed[0].durationMs)
        assertEquals("增强融合（5 条）", collapsed[1].label)
        assertEquals(380L, collapsed[1].durationMs)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_collapsesLegacyMultiChunkPreVecHistory() {
        val record = InferenceTaskRecord(
            taskId = "bg_prevec_test",
            taskType = "后台预向量化",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 10_000L,
            success = true,
            itemCount = 12,
            stageEvents = listOf(
                InferenceStageEvent("load_model_1", "加载 Embedding", durationMs = 300L),
                InferenceStageEvent("load_model_2", "加载 Embedding", durationMs = 250L),
                InferenceStageEvent("load_model_3", "加载 Embedding", durationMs = 200L),
                InferenceStageEvent("encode_chunk_1", "编码 1/8", durationMs = 500L),
                InferenceStageEvent("encode_chunk_2", "编码 2/8", durationMs = 480L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(2, stages.size)
        assertEquals(750L, stages.first { it.stageId == "load_model" }.durationMs)
        assertEquals("向量编码（12 条）", stages.first { it.stageId == "encode" }.label)
    }

    @Test
    fun buildEmbeddingTaskStageEvents_splitsLoadAndEncode() {
        val stages = PreVecStageEvents.buildEmbeddingTaskStageEvents(
            durationMs = 5000L,
            loadMs = 800L,
            itemCount = 10,
        )
        assertEquals(2, stages.size)
        assertEquals(800L, stages.first { it.stageId == "load_model" }.durationMs)
        assertEquals(4200L, stages.first { it.stageId == "encode" }.durationMs)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_translationKeepsMultipleLoadModelSegments() {
        val record = InferenceTaskRecord(
            taskId = "tr1",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = "t",
            articleLink = "https://example.com/a",
            completedAt = 1L,
            durationMs = 8000L,
            success = true,
            prefillUs = 500_000L,
            decodeUs = 2_000_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 800L, detail = "chunk 1/3"),
                InferenceStageEvent("load_cache", "模型已驻留", durationMs = 1L, status = "skipped"),
                InferenceStageEvent("load_model", "加载模型", durationMs = 600L, detail = "translation-truncation-chunk 2/3"),
                InferenceStageEvent("prefill", "Prefill", durationMs = 500L),
                InferenceStageEvent("decode", "Decode", durationMs = 2000L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(2, stages.count { it.stageId == "load_model" })
        assertTrue(stages.any { it.stageId == "load_cache" })
        assertTrue(stages.any { it.stageId == "prefill" && it.label == "Prefill" })
        assertTrue(stages.any { it.stageId == "decode" && it.label == "Decode" })
        assertTrue(stages.none { it.stageId in InferenceStageEventMerge.CLOUD_ONLY_STAGE_IDS })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_translationDropsReadyOpenClCacheProbes() {
        val record = InferenceTaskRecord(
            taskId = "tr-cache",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = "t",
            articleLink = "https://example.com/c",
            completedAt = 1L,
            durationMs = 8000L,
            success = true,
            prefillUs = 500_000L,
            decodeUs = 2_000_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 800L),
                InferenceStageEvent("opencl_cache_load", "OpenCL 缓存（加载后） 3.5 MB", durationMs = 1L),
                InferenceStageEvent("opencl_cache_generate", "OpenCL 缓存（生成前） 3.5 MB", durationMs = 1L),
                InferenceStageEvent("opencl_cache_generate", "OpenCL 缓存（生成前） 3.5 MB", durationMs = 1L),
                InferenceStageEvent("opencl_cache_generate", "OpenCL 缓存（生成前） 3.5 MB", durationMs = 1L),
                InferenceStageEvent("prefill", "Prefill", durationMs = 500L),
                InferenceStageEvent("decode", "Decode", durationMs = 2000L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertTrue(stages.none { OpenClRuntimeCachePolicy.isCacheProbeStageId(it.stageId) })
        assertEquals(1, stages.count { it.stageId == "load_model" })
        assertTrue(stages.any { it.stageId == "prefill" })
        assertTrue(stages.any { it.stageId == "decode" })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_translationStripsCloudStagesAndPrefersMnnMetrics() {
        val record = InferenceTaskRecord(
            taskId = "tr2",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = "t",
            articleLink = "https://example.com/b",
            completedAt = 1L,
            durationMs = 10_000L,
            success = true,
            prefillUs = 800_000L,
            decodeUs = 3_000_000L,
            sampleUs = 120_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 9500L),
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 120L),
                InferenceStageEvent("first_byte", "首包", durationMs = 200L),
                InferenceStageEvent("stream", "流式", durationMs = 900L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertTrue(stages.none { it.stageId in InferenceStageEventMerge.CLOUD_ONLY_STAGE_IDS })
        assertEquals(listOf("load_model", "prefill", "decode", "sample"), stages.map { it.stageId })
        assertEquals(800L, stages.first { it.stageId == "prefill" }.durationMs)
        assertEquals(3000L, stages.first { it.stageId == "decode" }.durationMs)
        assertEquals(120L, stages.first { it.stageId == "sample" }.durationMs)
    }

    @Test
    fun mergeRecordedStageEventsWithMnn_filtersCloudStages() {
        val merged = InferenceStageEventMerge.mergeRecordedStageEventsWithMnn(
            recorded = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 900L),
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("stream", "流式", durationMs = 500L),
            ),
            mnnMetrics = MnnContextMetrics(
                totalTokens = 10,
                tokensPerSec = 5.0,
                prefillUs = 400_000L,
                decodeUs = 1_000_000L,
                sampleUs = null,
                promptLen = 8,
                genSeqLen = 10,
                hardwareBackend = "CPU",
            ),
        ).orEmpty()
        assertTrue(merged.none { it.stageId in InferenceStageEventMerge.CLOUD_ONLY_STAGE_IDS })
        assertTrue(merged.any { it.stageId == "prefill" })
        assertTrue(merged.any { it.stageId == "decode" })
    }

    @Test
    fun collapseTtsTimelineStages_mergesMultipleRoundsWithoutDetail() {
        val collapsed = InferenceStageEventMerge.collapseTtsTimelineStages(
            listOf(
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 120L, detail = "powerMw=2100"),
                InferenceStageEvent("tts_synth_round_2", "TTS 合成", durationMs = 95L, detail = "powerMw=2050"),
                InferenceStageEvent("tts_synth_round_3", "TTS 合成", durationMs = 110L, detail = "powerMw=2200"),
            ),
        )
        assertEquals(1, collapsed.size)
        assertEquals("tts_synth", collapsed[0].stageId)
        assertEquals("TTS 合成", collapsed[0].label)
        assertEquals(325L, collapsed[0].durationMs)
        assertEquals(null, collapsed[0].detail)
    }

    @Test
    fun computeTtsThroughput_usesRoundsPerSecWhenNoCharDetail() {
        val row = InferenceStageEventMerge.computeTtsThroughput(
            InferenceTaskRecord(
                taskId = "hybrid-tts",
                taskType = "文章播客",
                backend = InferenceBackendLabels.HYBRID_BACKEND,
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                stageEvents = listOf(
                    InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 1000L),
                    InferenceStageEvent("tts_synth_round_2", "TTS 合成", durationMs = 1000L),
                ),
            ),
        )
        assertEquals("TTS 吞吐" to "1.0 轮/秒", row)
    }

    @Test
    fun computeTtsThroughput_usesCharsPerSecWhenDetailHasChars() {
        val row = InferenceStageEventMerge.computeTtsThroughput(
            InferenceTaskRecord(
                taskId = "hybrid-tts-chars",
                taskType = "文章播客",
                backend = InferenceBackendLabels.HYBRID_BACKEND,
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 5000L,
                stageEvents = listOf(
                    InferenceStageEvent(
                        "tts_synth_round_1",
                        "TTS 合成",
                        durationMs = 2000L,
                        detail = "chars=200;powerMw=1200",
                    ),
                ),
            ),
        )
        assertEquals("TTS 吞吐" to "100.0 字/秒", row)
    }

    @Test
    fun formatHybridTtsMetricsRow_showsRoundAverageWhenMultiple() {
        val row = InferenceStageEventMerge.formatHybridTtsMetricsRow(
            listOf(
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 100L),
                InferenceStageEvent("tts_synth_round_2", "TTS 合成", durationMs = 120L),
            ),
        )
        assertEquals("TTS 合成" to "2 轮 · 约 110 ms/轮", row)
    }

    @Test
    fun formatHybridTtsMetricsRow_hiddenForSingleRound() {
        assertEquals(
            null,
            InferenceStageEventMerge.formatHybridTtsMetricsRow(
                listOf(InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 100L)),
            ),
        )
    }

    @Test
    fun resolveHybridStagesForRecord_ordersCloudThenTts() {
        val record = InferenceTaskRecord(
            taskId = "hybrid1",
            taskType = "播客（双人对话）",
            backend = InferenceBackendLabels.HYBRID_BACKEND,
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 5000L,
            success = true,
            stageEvents = listOf(
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 200L),
                InferenceStageEvent("stream", "流式", durationMs = 800L),
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 300L),
                InferenceStageEvent("tts_synth_round_2", "TTS 合成", durationMs = 400L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveHybridStagesForRecord(record)
        assertTrue(stages.size >= 2)
        assertEquals(PodcastInferenceStages.STAGE_TASK_COMPLETE, stages.last().stageId)
        assertEquals("tts_synth", stages[stages.size - 2].stageId)
        assertEquals(700L, stages[stages.size - 2].durationMs)
        assertTrue(stages.none { it.stageId == "complete" })
    }

    @Test
    fun resolveHybridStagesForRecord_completeAfterTtsAndEncode() {
        val record = InferenceTaskRecord(
            taskId = "hybrid2",
            taskType = "播客（单人云端）",
            backend = InferenceBackendLabels.HYBRID_BACKEND,
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 6000L,
            success = true,
            stageEvents = listOf(
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 100L),
                InferenceStageEvent("stream", "流式", durationMs = 500L),
                InferenceStageEvent("complete", "完成", durationMs = 1L),
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 200L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_ENCODE_M4A, "M4A 封装", durationMs = 800L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveHybridStagesForRecord(record)
        val labels = stages.map { it.stageId }
        assertTrue(labels.indexOf("tts_synth") < labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A))
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A) < labels.indexOf(PodcastInferenceStages.STAGE_TASK_COMPLETE))
        assertEquals(PodcastInferenceStages.STAGE_TASK_COMPLETE, stages.last().stageId)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_podcastInfersTtsWhenMissingStageEvents() {
        val record = InferenceTaskRecord(
            taskId = "pod_infer_tts",
            taskType = "文章播客",
            backend = "端侧",
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 5000L,
            success = true,
            prefillUs = 100_000L,
            decodeUs = 3_500_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 400L),
                InferenceStageEvent("prefill", "Prefill", durationMs = 100L),
                InferenceStageEvent("decode", "Decode", durationMs = 800L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertTrue(stages.any { it.stageId == "tts_synth" })
        val ttsMs = stages.first { it.stageId == "tts_synth" }.durationMs
        assertTrue(ttsMs >= 200L)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_podcastOrdersTtsBeforeTaskComplete() {
        val record = InferenceTaskRecord(
            taskId = "pod1",
            taskType = "文章播客",
            backend = "端侧",
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 4000L,
            success = true,
            prefillUs = 100_000L,
            decodeUs = 500_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 400L),
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 150L),
                InferenceStageEvent("tts_synth_round_2", "TTS 合成", durationMs = 180L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_ENCODE_M4A, "M4A 封装", durationMs = 600L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        val labels = stages.map { it.stageId }
        assertEquals(PodcastInferenceStages.STAGE_TASK_COMPLETE, stages.last().stageId)
        assertTrue(labels.indexOf("tts_synth") < labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A))
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A) < labels.indexOf(PodcastInferenceStages.STAGE_TASK_COMPLETE))
        assertEquals(330L, stages.first { it.stageId == "tts_synth" }.durationMs)
        assertEquals(600L, stages.first { it.stageId == PodcastInferenceStages.STAGE_ENCODE_M4A }.durationMs)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_podcastShowsInitAssemblyEncodeSave() {
        val record = InferenceTaskRecord(
            taskId = "pod_metrics",
            taskType = "文章播客",
            backend = "端侧",
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 8000L,
            success = true,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 300L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_TTS_SESSION_INIT, "TTS 初始化", durationMs = 120L),
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 200L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_PCM_ASSEMBLY, "PCM 拼接", durationMs = 80L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_ENCODE_M4A, "M4A 封装", durationMs = 900L),
                InferenceStageEvent(PodcastInferenceStages.STAGE_SAVE, "写入本地", durationMs = 50L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        val labels = stages.map { it.stageId }
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_TTS_SESSION_INIT) < labels.indexOf("tts_synth"))
        assertTrue(labels.indexOf("tts_synth") < labels.indexOf(PodcastInferenceStages.STAGE_PCM_ASSEMBLY))
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_PCM_ASSEMBLY) < labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A))
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_PCM_ASSEMBLY) < labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A))
        assertTrue(labels.indexOf(PodcastInferenceStages.STAGE_ENCODE_M4A) < labels.indexOf(PodcastInferenceStages.STAGE_SAVE))
        assertEquals(PodcastInferenceStages.STAGE_TASK_COMPLETE, stages.last().stageId)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_aiSearchOrdersMainThenEmbedding() {
        val record = InferenceTaskRecord(
            taskId = "ai_search_1",
            taskType = "AI 搜索",
            backend = "端侧",
            articleTitle = "AI 芯片",
            articleLink = null,
            completedAt = 1L,
            durationMs = 5000L,
            success = true,
            prefillUs = 300_000L,
            decodeUs = 700_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 400L),
                InferenceStageEvent("embed_load_model", "加载 Embedding 模型", durationMs = 350L),
                InferenceStageEvent("embed_encode_query", "Query 向量编码", durationMs = 120L),
                InferenceStageEvent("embed_knn_search", "KNN 向量检索", durationMs = 90L, detail = "top_k=100 命中=42"),
                InferenceStageEvent("embed_rrf_fusion", "RRF 融合重排", durationMs = 30L),
                // unload 在 Query 扩展后记录，不应进入检索时间轴。
                InferenceStageEvent("unload", "卸载", durationMs = 50L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        val ids = stages.map { it.stageId }
        // 顺序：主模型加载 → Prefill → Decode → Embedding 加载 → 编码 → KNN → RRF
        assertEquals(
            listOf(
                "load_model",
                "prefill",
                "decode",
                "embed_load_model",
                "embed_encode_query",
                "embed_knn_search",
                "embed_rrf_fusion",
            ),
            ids,
        )
        assertTrue(stages.none { it.stageId == "unload" })
        assertEquals(300L, stages.first { it.stageId == "prefill" }.durationMs)
        assertEquals(700L, stages.first { it.stageId == "decode" }.durationMs)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_aiSearchFallsBackWhenNoStageEvents() {
        val record = InferenceTaskRecord(
            taskId = "ai_search_2",
            taskType = "AI 搜索",
            backend = "端侧",
            articleTitle = "新能源车",
            articleLink = null,
            completedAt = 1L,
            durationMs = 4000L,
            success = true,
            stageEvents = null,
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(listOf("query_expansion", "embed_search"), stages.map { it.stageId })
        assertEquals(4000L, stages.sumOf { it.durationMs })
    }

    @Test
    fun formatPodcastEncodeMetricsRow_parsesCodecFromEncodeStage() {
        val row = InferenceStageEventMerge.formatPodcastEncodeMetricsRow(
            listOf(
                InferenceStageEvent(
                    stageId = PodcastInferenceStages.STAGE_ENCODE_M4A,
                    label = "M4A 封装",
                    durationMs = 1200L,
                    detail = "codec=c2.qti.aac.hw.encoder;channels=2;hw=true",
                ),
            ),
        )
        assertEquals("音频编码器", row?.first)
        assertTrue(row!!.second.contains("c2.qti.aac.hw.encoder"))
        assertTrue(row.second.contains("2ch"))
        assertTrue(row.second.contains("硬件"))
    }

    @Test
    fun resolveCloudStagesForRecord_prependsSummarySourceSelection() {
        val stages = InferenceStageEventMerge.resolveCloudStagesForRecord(
            stageEvents = listOf(
                InferenceStageEvent(
                    stageId = SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                    label = SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                    durationMs = 320L,
                ),
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 100L),
                InferenceStageEvent("stream", "流式", durationMs = 500L),
            ),
            durationMs = 921L,
        )
        assertEquals(SummaryInferenceStages.STAGE_SOURCE_SELECTION, stages.first().stageId)
        assertEquals(320L, stages.first().durationMs)
        assertTrue(stages.any { it.stageId == "stream" })
    }

    @Test
    fun resolveCloudStagesForRecord_alignsMergedHttpStagesToWallClock() {
        val stages = InferenceStageEventMerge.resolveCloudStagesForRecord(
            stageEvents = listOf(
                InferenceStageEvent("auth", "鉴权", durationMs = 1L),
                InferenceStageEvent("request", "请求", durationMs = 496L),
                InferenceStageEvent("first_byte", "首包", durationMs = 745L),
                InferenceStageEvent("stream", "流式", durationMs = 2900L),
                InferenceStageEvent("complete", "完成", durationMs = 1L),
            ),
            durationMs = 23200L,
        )
        assertEquals(23200L, stages.sumOf { it.durationMs })
        assertTrue(stages.any { it.stageId == "pipeline_overhead" })
    }

    @Test
    fun resolveHybridStagesForRecord_prependsSourceSelectionBeforePipeline() {
        val record = InferenceTaskRecord(
            taskId = "topic-1",
            taskType = "话题播客",
            backend = "端云协同",
            articleTitle = "关于「AI」的话题播客",
            articleLink = null,
            completedAt = 1L,
            durationMs = 2000L,
            stageEvents = listOf(
                InferenceStageEvent(
                    stageId = SummaryInferenceStages.STAGE_EMBED_ENCODE,
                    label = SummaryInferenceStages.LABEL_EMBED_ENCODE,
                    durationMs = 180L,
                ),
                InferenceStageEvent(
                    stageId = SummaryInferenceStages.STAGE_EMBED_KNN,
                    label = SummaryInferenceStages.LABEL_EMBED_KNN,
                    durationMs = 90L,
                ),
                InferenceStageEvent("request", "请求", durationMs = 100L),
                InferenceStageEvent("stream", "流式", durationMs = 500L),
                InferenceStageEvent(
                    stageId = "tts_synth",
                    label = "TTS 合成",
                    durationMs = 800L,
                ),
            ),
        )
        val stages = InferenceStageEventMerge.resolveHybridStagesForRecord(record)
        assertEquals(SummaryInferenceStages.STAGE_EMBED_ENCODE, stages.first().stageId)
        assertTrue(stages.indexOfFirst { it.stageId == "stream" } > stages.indexOfLast {
            SummaryInferenceStages.isSourceSelectionStage(it)
        })
        assertTrue(stages.any { InferenceStageEventMerge.isTtsSynthStage(it) })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_weeklySummaryOrdersSourceSelectionFirst() {
        val record = InferenceTaskRecord(
            taskId = "weekly-1",
            taskType = "7 天档案",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 5000L,
            prefillUs = 800_000L,
            decodeUs = 3_200_000L,
            stageEvents = listOf(
                InferenceStageEvent(
                    stageId = SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                    label = SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                    durationMs = 450L,
                ),
                InferenceStageEvent("load_model", "加载模型", durationMs = 800L),
                InferenceStageEvent("prefill", "Prefill", durationMs = 800L),
                InferenceStageEvent("decode", "Decode", durationMs = 3200L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(SummaryInferenceStages.STAGE_SOURCE_SELECTION, stages.first().stageId)
        assertEquals(SummaryInferenceStages.LABEL_SOURCE_SELECTION, stages.first().label)
        assertTrue(stages.any { it.stageId == "prefill" })
    }

    @Test
    fun buildNotInterestedConsolidationStages_includesPowerMwInDetail() {
        val stages = PreVecStageEvents.buildNotInterestedConsolidationStages(
            durationMs = 500L,
            loadMs = 100L,
            mergedRows = 3,
            powerMw = 1150L,
        )
        assertEquals(2, stages.size)
        assertTrue(stages[0].detail?.contains("powerMw=1150") == true)
        assertTrue(stages[1].detail?.contains("3 条") == true)
        assertTrue(stages[1].detail?.contains("powerMw=1150") == true)
    }

    @Test
    fun buildAiProfileHistoryStageEvents_composesPrefixLlmAndWrite() {
        val stages = InferenceStageEventMerge.buildAiProfileHistoryStageEvents(
            durationMs = 1000L,
            stageCollectMs = 100L,
            stageNiMs = 50L,
            llmExecutionStages = listOf(
                InferenceStageEvent("prefill", "Prefill", durationMs = 200L),
                InferenceStageEvent("decode", "Decode", durationMs = 500L),
            ),
        )
        assertEquals(listOf("collect", "ni_features", "prefill", "decode", "write_profile"), stages.map { it.stageId })
        assertEquals(1000L, stages.sumOf { it.durationMs })
    }

    @Test
    fun normalizeStagesToDuration_rescalesAndMatchesTarget() {
        val normalized = InferenceStageEventMerge.normalizeStagesToDuration(
            stages = listOf(
                InferenceStageEvent("s1", "阶段1", durationMs = 120L),
                InferenceStageEvent("s2", "阶段2", durationMs = 80L),
                InferenceStageEvent("s3", "阶段3", durationMs = 40L),
            ),
            targetDurationMs = 1000L,
        )
        assertEquals(1000L, normalized.sumOf { it.durationMs })
        assertEquals(listOf("s1", "s2", "s3"), normalized.map { it.stageId })
        assertTrue(normalized.all { it.durationMs > 0L })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_aiInsightParsesMnnAndNormalizesToWallClock() {
        val record = InferenceTaskRecord(
            taskId = "insight-batch-1",
            taskType = "AI 速览",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 1500L,
            success = true,
            prefillUs = 600_000L,
            decodeUs = 1_800_000L,
            stageEvents = listOf(
                InferenceStageEvent("load_model", "加载模型", durationMs = 250L),
                InferenceStageEvent("prefill", "Prefill", durationMs = 100L),
                InferenceStageEvent("decode", "Decode", durationMs = 200L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(listOf("load_model", "prefill", "decode"), stages.map { it.stageId })
        assertEquals(1500L, stages.sumOf { it.durationMs })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_aiInsightUsesMnnWhenNoStageEvents() {
        val record = InferenceTaskRecord(
            taskId = "insight-batch-2",
            taskType = "AI 速览",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 1000L,
            success = true,
            prefillUs = 300_000L,
            decodeUs = 700_000L,
            stageEvents = null,
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(listOf("prefill", "decode"), stages.map { it.stageId })
        assertEquals(1000L, stages.sumOf { it.durationMs })
    }

    @Test
    fun resolveOnDeviceStagesForRecord_openClChunkCompileKeepsChunkStages() {
        val record = InferenceTaskRecord(
            taskId = "ocl1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            backend = "mnn_opencl",
            articleTitle = "Main OpenCL 分块编译",
            articleLink = null,
            completedAt = 1L,
            durationMs = 180_000L,
            success = true,
            stageEvents = listOf(
                InferenceStageEvent(OpenClChunkCompileMetrics.STAGE_CLEAR, "清理旧缓存", durationMs = 20L),
                InferenceStageEvent("load_model", "加载模型中", durationMs = 800L),
                InferenceStageEvent(OpenClChunkCompileMetrics.chunkStageId(1), "编译 size=1", durationMs = 400L),
                InferenceStageEvent(OpenClChunkCompileMetrics.chunkStageId(2), "编译 size=2", durationMs = 173_000L),
                InferenceStageEvent(OpenClChunkCompileMetrics.STAGE_FLUSH, "写盘缓存", durationMs = 200L),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(
            listOf(
                OpenClChunkCompileMetrics.STAGE_CLEAR,
                "load_model",
                OpenClChunkCompileMetrics.chunkStageId(1),
                OpenClChunkCompileMetrics.chunkStageId(2),
                OpenClChunkCompileMetrics.STAGE_FLUSH,
            ),
            stages.map { it.stageId },
        )
        assertEquals(173_000L, stages.first { it.stageId == OpenClChunkCompileMetrics.chunkStageId(2) }.durationMs)
    }

    @Test
    fun resolveOnDeviceStagesForRecord_openClChunkCompileKeepsFailedChunk() {
        val record = InferenceTaskRecord(
            taskId = "ocl-fail-stage",
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            backend = "mnn_opencl",
            articleTitle = "Main OpenCL 分块编译",
            articleLink = null,
            completedAt = 1L,
            durationMs = 2000L,
            success = false,
            stageEvents = listOf(
                InferenceStageEvent(OpenClChunkCompileMetrics.chunkStageId(1), "编译 size=1", durationMs = 400L),
                InferenceStageEvent(
                    OpenClChunkCompileMetrics.chunkStageId(2),
                    "编译 size=2",
                    durationMs = 1600L,
                    status = "fail",
                    detail = "size=2 wall_ms=1600",
                ),
            ),
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(2, stages.size)
        assertEquals("fail", stages.last().status)
        assertEquals(2, OpenClChunkCompileMetrics.parseSizeFromStage(stages.last()))
    }

    @Test
    fun resolveOnDeviceStagesForRecord_openClChunkCompileFallsBackWhenNoStageEvents() {
        val record = InferenceTaskRecord(
            taskId = "ocl2",
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            backend = "mnn_opencl",
            articleTitle = "Main Lite OpenCL 分块编译",
            articleLink = null,
            completedAt = 1L,
            durationMs = 180_472L,
            success = true,
            stageEvents = null,
        )
        val stages = InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
        assertEquals(listOf(OpenClChunkCompileMetrics.STAGE_FALLBACK), stages.map { it.stageId })
        assertEquals(180_472L, stages.single().durationMs)
    }
}
