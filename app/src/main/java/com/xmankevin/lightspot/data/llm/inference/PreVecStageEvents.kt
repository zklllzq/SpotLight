package com.xmankevin.lightspot.data.llm.inference

import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper

/**
 * 预向量化 / Embedding 类任务的阶段事件构建与折叠：加载 Embedding、向量编码（分块 / 合成分块 / 整轮折叠）、
 * 不感兴趣向量整理。供后台向量化历史写入与 [InferenceStageEventMerge.resolveOnDeviceStagesForRecord] 复用。
 */
object PreVecStageEvents {

    /** 由 [SemanticSearchHelper.drainChunkTimingsForBatch] 分块日志生成多段 encode 时间轴。 */
    fun buildEncodeChunkStageEvents(
        chunks: List<SemanticSearchHelper.PreVecChunkTiming>,
        phase: SemanticSearchHelper.PreVecPhase = SemanticSearchHelper.PreVecPhase.STANDARD,
    ): List<InferenceStageEvent> {
        val actionLabel = when (phase) {
            SemanticSearchHelper.PreVecPhase.STANDARD -> "编码"
            SemanticSearchHelper.PreVecPhase.ENHANCEMENT -> "增强融合"
        }
        return chunks.map { chunk ->
            InferenceStageEvent(
                stageId = "encode_chunk_${chunk.chunkIndex}",
                label = "$actionLabel ${chunk.chunkIndex}/${chunk.totalChunks}",
                durationMs = chunk.durationMs.coerceAtLeast(1L),
                detail = "${chunk.chunkSize} 条",
            )
        }
    }

    internal fun isLoadEmbeddingStage(event: InferenceStageEvent): Boolean =
        event.stageId == "load_model" || event.stageId.startsWith("load_model_")

    internal fun isPreVecEncodeStage(event: InferenceStageEvent): Boolean =
        event.stageId.startsWith("encode_chunk_") || event.stageId == "encode"

    /**
     * 后台预向量化时间轴：合并所有加载段与所有编码/增强段，避免多批产生大量细条。
     * 写入历史与详情页解析共用。
     */
    fun collapsePreVecTimelineStages(
        stages: List<InferenceStageEvent>,
        itemCount: Int,
        encodePhase: SemanticSearchHelper.PreVecPhase = SemanticSearchHelper.PreVecPhase.STANDARD,
        fallbackLoadMs: Long = 0L,
        fallbackEncodeMs: Long = 0L,
    ): List<InferenceStageEvent> {
        val loadMs = stages.filter { isLoadEmbeddingStage(it) }.sumOf { it.durationMs }
            .let { if (it > 0L) it else fallbackLoadMs.coerceAtLeast(0L) }
        val encodeMs = stages.filter { isPreVecEncodeStage(it) }.sumOf { it.durationMs }
            .let { if (it > 0L) it else fallbackEncodeMs.coerceAtLeast(0L) }
        val others = stages.filter { !isLoadEmbeddingStage(it) && !isPreVecEncodeStage(it) }
        return buildList {
            if (loadMs > 0L) {
                add(
                    InferenceStageEvent(
                        stageId = "load_model",
                        label = "加载 Embedding",
                        durationMs = loadMs,
                    ),
                )
            }
            if (encodeMs > 0L) {
                val label = when (encodePhase) {
                    SemanticSearchHelper.PreVecPhase.ENHANCEMENT ->
                        if (itemCount > 0) "增强融合（${itemCount} 条）" else "增强融合"
                    SemanticSearchHelper.PreVecPhase.STANDARD ->
                        if (itemCount > 0) "向量编码（${itemCount} 条）" else "向量编码"
                }
                val perItem = if (itemCount > 0) encodeMs / itemCount else null
                add(
                    InferenceStageEvent(
                        stageId = "encode",
                        label = label,
                        durationMs = encodeMs,
                        detail = perItem?.let { "约 ${it.coerceAtLeast(1L)} ms/条" },
                    ),
                )
            }
            addAll(others)
        }
    }

    /**
     * 无分块日志时按条数拆成多段，避免长时间任务时间轴仅显示单条「向量编码」。
     */
    fun buildSyntheticEncodeChunkStages(
        encodeMs: Long,
        itemCount: Int,
        phase: SemanticSearchHelper.PreVecPhase = SemanticSearchHelper.PreVecPhase.STANDARD,
        batchSize: Int = 4,
    ): List<InferenceStageEvent> {
        if (encodeMs <= 0L || itemCount <= 0) return emptyList()
        val actionLabel = when (phase) {
            SemanticSearchHelper.PreVecPhase.STANDARD -> "编码"
            SemanticSearchHelper.PreVecPhase.ENHANCEMENT -> "增强融合"
        }
        val chunkCount = ((itemCount + batchSize - 1) / batchSize).coerceIn(1, 32)
        val perChunkMs = (encodeMs / chunkCount).coerceAtLeast(1L)
        var remainder = encodeMs
        return (1..chunkCount).map { index ->
            val ms = if (index == chunkCount) remainder.coerceAtLeast(1L) else perChunkMs.also { remainder -= it }
            InferenceStageEvent(
                stageId = "encode_chunk_$index",
                label = "$actionLabel $index/$chunkCount",
                durationMs = ms,
                detail = "约 $batchSize 条/批",
            )
        }
    }

    /** 整轮后台预向量化/增强：多批明细折叠为「加载 Embedding」+「向量编码/增强融合」两段（或仅一段）。 */
    fun buildPreVecRunStageEvents(
        totalDurationMs: Long,
        totalLoadMs: Long,
        encodeStages: List<InferenceStageEvent>,
        itemCount: Int,
        encodePhase: SemanticSearchHelper.PreVecPhase = SemanticSearchHelper.PreVecPhase.STANDARD,
    ): List<InferenceStageEvent> {
        val batchLoadMs = encodeStages.filter { isLoadEmbeddingStage(it) }.sumOf { it.durationMs }
        val loadMs = when {
            batchLoadMs > 0L -> batchLoadMs
            totalLoadMs > 0L -> totalLoadMs.coerceAtMost((totalDurationMs - 1L).coerceAtLeast(1L))
            else -> 0L
        }
        val encodeMs = (totalDurationMs - loadMs).coerceAtLeast(1L)
        val collapsed = collapsePreVecTimelineStages(
            stages = encodeStages,
            itemCount = itemCount,
            encodePhase = encodePhase,
            fallbackLoadMs = loadMs,
            fallbackEncodeMs = encodeMs,
        )
        if (collapsed.isNotEmpty()) return collapsed
        return buildEmbeddingTaskStageEvents(totalDurationMs, totalLoadMs, itemCount)
    }

    /** Embedding / 后台向量化类任务阶段。 */
    fun buildEmbeddingTaskStageEvents(
        durationMs: Long,
        loadMs: Long,
        itemCount: Int,
    ): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val load = loadMs.coerceIn(0L, total - 1L)
        val encode = (total - load).coerceAtLeast(1L)
        val perItem = if (itemCount > 0) encode / itemCount else encode
        return listOfNotNull(
            if (load > 0L) InferenceStageEvent("load_model", "加载 Embedding", durationMs = load) else null,
            InferenceStageEvent(
                stageId = "encode",
                label = if (itemCount > 0) "向量编码（${itemCount} 条）" else "向量编码",
                durationMs = encode,
                detail = if (itemCount > 0) "约 ${perItem.coerceAtLeast(1L)} ms/条" else null,
            ),
        )
    }

    /** 不感兴趣向量整理：加载 + 合并写入。 */
    fun buildNotInterestedConsolidationStages(
        durationMs: Long,
        loadMs: Long,
        mergedRows: Int,
        powerMw: Long? = null,
        scopeCount: Int? = null,
    ): List<InferenceStageEvent> {
        val total = durationMs.coerceAtLeast(1L)
        val load = loadMs.coerceIn(0L, total - 1L)
        val merge = (total - load).coerceAtLeast(1L)
        val powerDetail = powerMw?.let { "powerMw=$it" }
        val processedCount = scopeCount?.takeIf { it > 0 } ?: mergedRows.takeIf { it > 0 }
        return listOfNotNull(
            if (load > 0L) {
                InferenceStageEvent(
                    stageId = "load_model",
                    label = "加载 Embedding",
                    durationMs = load,
                    detail = powerDetail,
                )
            } else {
                null
            },
            InferenceStageEvent(
                stageId = "consolidate",
                label = "向量整理",
                durationMs = merge,
                detail = buildList {
                    processedCount?.let { add("${it} 条") }
                    if (mergedRows > 0) add("合并 ${mergedRows} 条")
                    powerDetail?.let { add(it) }
                }.joinToString(", ").takeIf { it.isNotBlank() },
            ),
        )
    }
}
