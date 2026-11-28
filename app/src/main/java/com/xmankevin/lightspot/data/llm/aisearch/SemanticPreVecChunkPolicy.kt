package com.xmankevin.lightspot.data.llm.aisearch

import com.xmankevin.lightspot.data.llm.prevec.PreVecRunMode
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate

/**
 * 预向量化 encode 的分块档位策略：按 [PreVecRunModeGate] 运行模式与转场保护窗决定 chunkSize / chunkGap。
 * 纯策略，不触碰 Embedding 与 VectorStore；由 [SemanticSearchHelper] 在每个 chunk 边界重新取值。
 */

internal data class PreVecChunkConfig(
    val chunkSize: Int,
    val chunkGapMs: Long,
)

private const val PREVEC_STD_CHUNK_SIZE_INTERACTIVE = 2
private const val PREVEC_STD_CHUNK_SIZE_NORMAL = 4
private const val PREVEC_STD_CHUNK_SIZE_BACKGROUND = 3
private const val PREVEC_STD_CHUNK_GAP_MS_INTERACTIVE = 18L
private const val PREVEC_ENH_CHUNK_SIZE_INTERACTIVE = 1
private const val PREVEC_ENH_CHUNK_SIZE_NORMAL = 3
private const val PREVEC_ENH_CHUNK_SIZE_BACKGROUND = 2
private const val PREVEC_ENH_CHUNK_GAP_MS_INTERACTIVE = 24L

/**
 * 按运行模式取 chunk 配置：
 * - RUNNING_FULL（后台/锁屏）→ 后台档（吞吐优先，无 gap）；
 * - RUNNING_CONCESSION（前台低占用）→ 小 chunk + gap；转场保护窗内进一步缩小。
 */
internal fun resolvePreVecChunkConfig(phase: SemanticSearchHelper.PreVecPhase, interactive: Boolean): PreVecChunkConfig {
    val mode = PreVecRunModeGate.mode.value
    val full = mode == PreVecRunMode.RUNNING_FULL
    val protectedWindow = !full && interactive
    return when (phase) {
        SemanticSearchHelper.PreVecPhase.STANDARD -> {
            when {
                full -> PreVecChunkConfig(
                    chunkSize = PREVEC_STD_CHUNK_SIZE_BACKGROUND,
                    chunkGapMs = 0L,
                )
                protectedWindow -> PreVecChunkConfig(
                    chunkSize = PREVEC_STD_CHUNK_SIZE_INTERACTIVE,
                    chunkGapMs = PREVEC_STD_CHUNK_GAP_MS_INTERACTIVE,
                )
                else -> PreVecChunkConfig(
                    chunkSize = PREVEC_STD_CHUNK_SIZE_INTERACTIVE,
                    chunkGapMs = PREVEC_STD_CHUNK_GAP_MS_INTERACTIVE,
                )
            }
        }
        SemanticSearchHelper.PreVecPhase.ENHANCEMENT -> {
            when {
                full -> PreVecChunkConfig(
                    chunkSize = PREVEC_ENH_CHUNK_SIZE_BACKGROUND,
                    chunkGapMs = 0L,
                )
                else -> PreVecChunkConfig(
                    chunkSize = PREVEC_ENH_CHUNK_SIZE_INTERACTIVE,
                    chunkGapMs = PREVEC_ENH_CHUNK_GAP_MS_INTERACTIVE,
                )
            }
        }
    }
}
