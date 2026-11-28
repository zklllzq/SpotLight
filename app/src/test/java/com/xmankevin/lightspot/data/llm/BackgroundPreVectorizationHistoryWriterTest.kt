package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.PreVecStageEvents
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
/** [BackgroundPreVectorizationHistoryWriter] 纯逻辑：flush 条件与 stageEvents 合成（无 AppContainer）。 */
class BackgroundPreVectorizationHistoryWriterTest {

    @Test
    fun shouldFlushLane_falseWhenNoExecutedOrNoDuration() {
        assertFalse(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(0, 5000L))
        assertFalse(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(3, 0L))
        assertFalse(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(0, 0L))
    }

    @Test
    fun shouldFlushLane_trueWhenBothPositive() {
        assertTrue(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(1, 1L))
        assertTrue(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(12, 48_000L))
    }

    @Test
    fun buildHistoryRecord_standard_mergesLoadAndEncodeChunks() {
        val encodeStages = listOf(
            InferenceStageEvent("load_model_std_1", "加载 Embedding", durationMs = 120L, detail = "本批"),
            InferenceStageEvent("encode_chunk_1", "编码 1/2", durationMs = 200L, detail = "4 条"),
            InferenceStageEvent("encode_chunk_2", "编码 2/2", durationMs = 180L, detail = "3 条"),
        )
        val record = BackgroundPreVectorizationHistoryWriter.buildHistoryRecord(
            taskIdPrefix = "bg_prevec",
            taskType = "后台预向量化",
            durationMs = 5000L,
            itemCount = 7,
            totalLoadMs = 120L,
            encodeStageEvents = encodeStages,
            encodePhase = SemanticSearchHelper.PreVecPhase.STANDARD,
            completedAtMs = 1_700_000_000_000L,
        )
        assertEquals("bg_prevec_1700000000000", record.taskId)
        assertEquals("后台预向量化", record.taskType)
        assertEquals(7, record.itemCount)
        val stages = record.stageEvents.orEmpty()
        assertEquals(2, stages.size)
        assertEquals("load_model", stages[0].stageId)
        assertEquals(120L, stages[0].durationMs)
        assertEquals("encode", stages[1].stageId)
        assertEquals(380L, stages[1].durationMs)
        assertTrue(stages[1].label.contains("向量编码"))
    }

    @Test
    fun buildHistoryRecord_enhancement_usesEnhancementChunkLabels() {
        val encodeStages = PreVecStageEvents.buildEncodeChunkStageEvents(
            listOf(
                SemanticSearchHelper.PreVecChunkTiming(1, 2, 2, 90L, SemanticSearchHelper.PreVecPhase.ENHANCEMENT),
                SemanticSearchHelper.PreVecChunkTiming(2, 2, 1, 85L, SemanticSearchHelper.PreVecPhase.ENHANCEMENT),
            ),
            SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
        )
        val record = BackgroundPreVectorizationHistoryWriter.buildHistoryRecord(
            taskIdPrefix = "bg_enhance",
            taskType = "后台增强预向量化",
            durationMs = 3000L,
            itemCount = 3,
            totalLoadMs = 400L,
            encodeStageEvents = encodeStages,
            encodePhase = SemanticSearchHelper.PreVecPhase.ENHANCEMENT,
            completedAtMs = 1_700_000_000_001L,
        )
        val encodeStage = record.stageEvents.orEmpty().single { it.stageId == "encode" }
        assertEquals("增强融合（3 条）", encodeStage.label)
        assertEquals(175L, encodeStage.durationMs)
    }

    @Test
    fun buildHistoryRecord_usesProvidedModelPipeline() {
        val record = BackgroundPreVectorizationHistoryWriter.buildHistoryRecord(
            taskIdPrefix = "bg_prevec",
            taskType = "后台预向量化",
            durationMs = 5000L,
            itemCount = 7,
            totalLoadMs = 120L,
            encodeStageEvents = emptyList(),
            encodePhase = SemanticSearchHelper.PreVecPhase.STANDARD,
            backend = "NeuroPilot",
            modelPipeline = "NeuroPilot",
        )
        assertEquals("NeuroPilot", record.modelPipeline)
        assertEquals("NeuroPilot", record.backend)
    }

    @Test
    fun buildHistoryRecord_synthesizesChunksWhenNoPerBatchEvents() {
        val record = BackgroundPreVectorizationHistoryWriter.buildHistoryRecord(
            taskIdPrefix = "bg_prevec",
            taskType = "后台预向量化",
            durationMs = 8000L,
            itemCount = 10,
            totalLoadMs = 800L,
            encodeStageEvents = emptyList(),
            encodePhase = SemanticSearchHelper.PreVecPhase.STANDARD,
            completedAtMs = 1_700_000_000_002L,
        )
        val stages = record.stageEvents.orEmpty()
        assertEquals(2, stages.size)
        assertEquals("load_model", stages[0].stageId)
        assertEquals("encode", stages[1].stageId)
        assertTrue(stages[1].label.contains("向量编码"))
    }

    @Test
    fun standardFlushContract_whenLaneHasWork_buildsRecordMatchingLaneTotals() {
        val executedCount = 4
        val totalSumMs = 12_000L
        assertTrue(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(executedCount, totalSumMs))
        val batchStages = listOf(
            InferenceStageEvent("load_model_b1", "加载 Embedding", durationMs = 150L),
            InferenceStageEvent("encode_chunk_1", "编码 1/1", durationMs = 2800L, detail = "4 条"),
        )
        val record = BackgroundPreVectorizationHistoryWriter.buildHistoryRecord(
            taskIdPrefix = "bg_prevec",
            taskType = "后台预向量化",
            durationMs = totalSumMs,
            itemCount = executedCount,
            totalLoadMs = 150L,
            encodeStageEvents = batchStages,
            encodePhase = SemanticSearchHelper.PreVecPhase.STANDARD,
        )
        assertEquals(executedCount, record.itemCount)
        assertEquals(totalSumMs, record.durationMs)
        assertEquals("encode", record.stageEvents.orEmpty().single { it.stageId == "encode" }.stageId)
    }

    @Test
    fun flushContract_secondFlushWouldBeSkippedAfterLaneReset() {
        assertFalse(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(0, 0L))
        assertFalse(BackgroundPreVectorizationHistoryWriter.shouldFlushLane(0, 12_000L))
    }

    @Test
    fun resolvePreVecFlushMetrics_usesBatchAccumulatorWhenStateWasReset() {
        val metrics = BackgroundPreVectorizationHistoryWriter.resolvePreVecFlushMetrics(
            stateExecutedCount = 0,
            stateTotalSumMs = 0L,
            batchProcessedItemCount = 12,
            batchTotalDurationMs = 48_000L,
            encodeStageEvents = emptyList(),
        )
        assertEquals(12 to 48_000L, metrics)
    }

    @Test
    fun resolvePreVecFlushMetrics_derivesDurationFromEncodeStagesWhenBatchDurationZero() {
        val stages = listOf(
            InferenceStageEvent("encode_chunk_1", "编码 1/1", durationMs = 900L, detail = "3 条"),
        )
        val metrics = BackgroundPreVectorizationHistoryWriter.resolvePreVecFlushMetrics(
            stateExecutedCount = 0,
            stateTotalSumMs = 0L,
            batchProcessedItemCount = 3,
            batchTotalDurationMs = 0L,
            encodeStageEvents = stages,
        )
        assertEquals(3 to 900L, metrics)
    }

    @Test
    fun resolvePreVecFlushMetrics_prefersMaxOfStateAndBatch() {
        val metrics = BackgroundPreVectorizationHistoryWriter.resolvePreVecFlushMetrics(
            stateExecutedCount = 5,
            stateTotalSumMs = 10_000L,
            batchProcessedItemCount = 12,
            batchTotalDurationMs = 48_000L,
            encodeStageEvents = emptyList(),
        )
        assertEquals(12 to 48_000L, metrics)
    }
}
