package com.xmankevin.lightspot.data.llm.engine
import java.util.Locale

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
/**
 * OpenCL 分块冷编译：阶段 ID、JNI 汇总解析、详情页核心指标。
 * 该类任务无 decode tokens，不得套用生成类 TTFT / t/s。
 */
object OpenClChunkCompileMetrics {

    const val TASK_TYPE: String = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE

    const val STAGE_CLEAR: String = "opencl_clear_cache"
    const val STAGE_FLUSH: String = "opencl_flush_cache"
    const val STAGE_FALLBACK: String = "opencl_compile"
    const val STAGE_CHUNK_PREFIX: String = "opencl_chunk_s"

    data class Snapshot(
        val chunkCount: Int,
        val okCount: Int,
        val failCount: Int,
        val failedSizes: List<Int>,
        val slowestSize: Int?,
        val slowestMs: Long?,
        val compileMs: Long,
        val cacheBytes: Long?,
        val memStartMb: Long?,
        val memEndMb: Long?,
    )

    fun isTask(taskType: String): Boolean =
        InferenceTaskCoordinator.isOpenClChunkCompileTask(taskType)

    fun isMainLiteTitle(articleTitle: String?): Boolean =
        articleTitle?.contains("Lite", ignoreCase = true) == true

    fun chunkStageId(size: Int): String = "$STAGE_CHUNK_PREFIX$size"

    fun parseChunkWallMs(part: String, size: Int): Long? {
        Regex("""\bs$size=(\d+)ms""").find(part)?.groupValues?.getOrNull(1)?.toLongOrNull()
            ?.let { return it }
        return Regex("""totalMs=(\d+)""").find(part)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    fun parseMemStartMb(part: String): Long? =
        parseLongField(part, "memStartMb")

    fun parseMemEndMb(part: String): Long? =
        parseLongField(part, "memEndMb")

    fun parseLongField(text: String?, key: String): Long? {
        if (text.isNullOrBlank()) return null
        return Regex("""\b${Regex.escape(key)}=(-?\d+)""").find(text)
            ?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    fun parseSizeFromStage(event: InferenceStageEvent): Int? {
        event.stageId.removePrefix(STAGE_CHUNK_PREFIX).toIntOrNull()?.let { return it }
        return parseLongField(event.detail, "size")?.toInt()
    }

    fun isFailedStage(event: InferenceStageEvent): Boolean =
        event.status == "fail" || event.status == "error"

    fun isChunkStage(event: InferenceStageEvent): Boolean =
        event.stageId.startsWith(STAGE_CHUNK_PREFIX)

    fun timelineLabel(event: InferenceStageEvent): String {
        if (!isFailedStage(event)) return event.label
        val size = parseSizeFromStage(event)
        return if (size != null) "size=$size 失败" else "${event.label}（失败）"
    }

    fun formatFailedSizes(sizes: List<Int>): String =
        sizes.joinToString("、") { "size=$it" }

    fun fromRecord(record: InferenceTaskRecord): Snapshot {
        val events = record.stageEvents.orEmpty()
        val chunks = events.filter { it.stageId.startsWith(STAGE_CHUNK_PREFIX) }
        val flush = events.firstOrNull { it.stageId == STAGE_FLUSH }
        val failedChunks = chunks.filter { isFailedStage(it) }
        val failCount = failedChunks.size
        val okCount = (chunks.size - failCount).coerceAtLeast(0)
        val failedSizes = failedChunks.mapNotNull { parseSizeFromStage(it) }
        val slowest = chunks.maxByOrNull { it.durationMs }
        val cacheBytes = parseLongField(flush?.detail, "cacheBytes")
        val memStart = chunks.firstNotNullOfOrNull { parseLongField(it.detail, "memStartMb") }
            ?: parseLongField(flush?.detail, "memStartMb")
        val memEnd = chunks.asReversed().firstNotNullOfOrNull { parseLongField(it.detail, "memEndMb") }
            ?: parseLongField(flush?.detail, "memEndMb")
        val compileMs = events
            .filter {
                it.stageId == STAGE_CLEAR ||
                    it.stageId == "load_model" ||
                    it.stageId.startsWith(STAGE_CHUNK_PREFIX) ||
                    it.stageId == STAGE_FLUSH
            }
            .sumOf { it.durationMs.coerceAtLeast(0L) }
            .takeIf { it > 0L }
            ?: record.durationMs
        return Snapshot(
            chunkCount = chunks.size,
            okCount = okCount,
            failCount = failCount,
            failedSizes = failedSizes,
            slowestSize = slowest?.let { parseSizeFromStage(it) },
            slowestMs = slowest?.durationMs,
            compileMs = compileMs,
            cacheBytes = cacheBytes,
            memStartMb = memStart,
            memEndMb = memEnd,
        )
    }

    fun formatCacheBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    fun formatMemDelta(startMb: Long?, endMb: Long?): String? {
        if (startMb == null || endMb == null) return null
        val delta = endMb - startMb
        val sign = if (delta > 0L) "+" else ""
        return "$startMb → $endMb MB（Δ $sign$delta）"
    }

    fun formatPanelRows(record: InferenceTaskRecord): List<Pair<String, String>> {
        val snap = fromRecord(record)
        return listOfNotNull(
            if (snap.chunkCount > 0) {
                val failPart = if (snap.failCount > 0) "（失败 ${snap.failCount}）" else ""
                "编译档位" to "${snap.okCount}/${snap.chunkCount} 成功$failPart"
            } else {
                null
            },
            snap.failedSizes.takeIf { it.isNotEmpty() }?.let {
                "失败档" to formatFailedSizes(it)
            },
            snap.slowestSize?.let { size ->
                snap.slowestMs?.let { ms ->
                    "最慢档" to "size=$size · ${InferenceDurationFormat.formatMsLabel(ms)}"
                }
            },
            snap.cacheBytes?.takeIf { it > 0L }?.let { "缓存写盘" to formatCacheBytes(it) },
            formatMemDelta(snap.memStartMb, snap.memEndMb)?.let { "可用内存" to it },
            "合计编译" to InferenceDurationFormat.formatMsLabel(
                snap.compileMs.takeIf { it > 0L } ?: record.durationMs.coerceAtLeast(1L),
            ),
        )
    }

    fun formatThroughputFooter(record: InferenceTaskRecord): String {
        val snap = fromRecord(record)
        val parts = mutableListOf<String>()
        if (snap.chunkCount > 0) {
            parts.add("${snap.okCount}/${snap.chunkCount} 档")
        }
        if (snap.failedSizes.isNotEmpty()) {
            parts.add("失败 ${formatFailedSizes(snap.failedSizes)}")
        }
        if (snap.slowestSize != null && snap.slowestMs != null) {
            parts.add("最慢 size=${snap.slowestSize} ${InferenceDurationFormat.formatMsLabel(snap.slowestMs)}")
        }
        snap.cacheBytes?.takeIf { it > 0L }?.let {
            parts.add("缓存 ${formatCacheBytes(it)}")
        }
        formatMemDelta(snap.memStartMb, snap.memEndMb)?.let { parts.add(it) }
        return if (parts.isEmpty()) {
            "分块编译：总耗时 ${InferenceDurationFormat.formatMsLabel(record.durationMs.coerceAtLeast(1L))}"
        } else {
            "分块编译：${parts.joinToString(" · ")}"
        }
    }
}
