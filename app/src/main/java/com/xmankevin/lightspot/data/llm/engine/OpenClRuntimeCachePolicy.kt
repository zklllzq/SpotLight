package com.xmankevin.lightspot.data.llm.engine
import java.io.File

import com.xmankevin.lightspot.data.llm.policy.MmapCacheClearPolicy
/**
 * OpenCL 分块预编译进度：盘上 cachefile + sidecar + 完整档快照。
 *
 * 仅 warmup size=1 的 cache 实测约 0.8–1.1MB；编到 size=16 约 2.1MB；串行 1→512 完整档约 3.7MB+。
 * generate 前只补 [OpenClChunkWarmupSizes.GPU_RUNTIME] 里还没按当前 chunk_limits 落盘的档。
 * 旧缓存把 2、4、8、16、32 记成已完成，但当时它们被补到 64，需要按原长度再编一次。
 *
 * MNN load 的 size=1 warmup 不得把完整档覆盖成 size=1。完整档须另存快照，load 后若被冲掉则还原。
 * 快照是否有效看「是否大于仅 size=1 的现档」，不把 3.2MB 当唯一真理（有的设备完整档只有 2.xMB）。
 */
object OpenClRuntimeCachePolicy {

    /**
     * 达到该体积视为串行档已齐。须高于「编到 size=16 的半成品」（约 2.1MB），
     * 低于完整 1→512（约 3.7MB）。仅作体积快路径，不是快照是否有效的唯一门槛。
     */
    const val MIN_SERIAL_CHUNK_CACHE_BYTES: Long = 3_200_000L

    /** 有 size=1 cachefile 的下限（实测约 1,001,648）。 */
    const val SIZE1_CACHE_BYTES: Long = 800_000L

    /** size=1 现档实测上限；超过才可能是完整/半成品，禁止把 ~1MB 当完整快照。 */
    const val SIZE1_CACHE_MAX_BYTES: Long = 1_200_000L

    const val CHUNK_PROGRESS_FILE: String = ".opencl_serial_chunks"

    /** 完整档的旁路副本；MNN 不读此文件。 */
    const val READY_SNAPSHOT_FILE: String = ".opencl_serial_ready.bin"

    /**
     * 当前运行时 chunk_limits 已经按这些长度编过。
     * 没有此文件时，2、4、8、16、32 即使写在进度里也不算完成。
     */
    const val RUNTIME_CHUNK_LIMITS_FILE: String = ".opencl_runtime_chunk_limits"

    private val LEGACY_PADDED_SIZES: Set<Int> = setOf(2, 4, 8, 16, 32)

    const val STAGE_CACHE_LOAD: String = "opencl_cache_load"
    const val STAGE_CACHE_REUSE: String = "opencl_cache_reuse"
    const val STAGE_CACHE_GENERATE: String = "opencl_cache_generate"

    fun isChunkProgressFileName(name: String): Boolean = name == CHUNK_PROGRESS_FILE

    fun isReadySnapshotFileName(name: String): Boolean = name == READY_SNAPSHOT_FILE

    fun isRuntimeChunkLimitsFileName(name: String): Boolean = name == RUNTIME_CHUNK_LIMITS_FILE

    fun runtimeChunkLimitsMatch(dir: File): Boolean {
        val file = File(dir, RUNTIME_CHUNK_LIMITS_FILE)
        return file.isFile && file.readText().trim() == OpenClChunkWarmupSizes.GPU_RUNTIME.joinToString(",")
    }

    fun markRuntimeChunkLimits(dir: File) {
        dir.mkdirs()
        File(dir, RUNTIME_CHUNK_LIMITS_FILE).writeText(OpenClChunkWarmupSizes.GPU_RUNTIME.joinToString(","))
    }

    fun isCacheProbeStageId(stageId: String): Boolean =
        stageId == STAGE_CACHE_LOAD ||
            stageId == STAGE_CACHE_REUSE ||
            stageId == STAGE_CACHE_GENERATE

    fun runtimeCacheBytes(dir: File): Long {
        if (!dir.isDirectory) return 0L
        return liveCacheFiles(dir).sumOf { it.length() }
    }

    fun readySnapshotBytes(dir: File): Long {
        val snap = File(dir, READY_SNAPSHOT_FILE)
        return if (snap.isFile) snap.length() else 0L
    }

    fun readCompletedSizes(dir: File): Set<Int> {
        val file = File(dir, CHUNK_PROGRESS_FILE)
        if (!file.isFile) return emptySet()
        return file.readText()
            .split(',', ' ', '\n', '\r', '\t')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }
            .toSet()
    }

    fun recordCompletedSize(dir: File, size: Int) {
        if (size <= 0) return
        dir.mkdirs()
        val done = (readCompletedSizes(dir) + size).sorted()
        File(dir, CHUNK_PROGRESS_FILE).writeText(done.joinToString(","))
    }

    fun markSerialComplete(dir: File) {
        dir.mkdirs()
        File(dir, CHUNK_PROGRESS_FILE).writeText(OpenClChunkWarmupSizes.SERIAL.joinToString(","))
    }

    fun markGpuRuntimeComplete(dir: File) {
        dir.mkdirs()
        File(dir, CHUNK_PROGRESS_FILE).writeText(OpenClChunkWarmupSizes.GPU_RUNTIME.joinToString(","))
    }

    /**
     * sidecar 优先；没有 sidecar 时 ~1MB cache 只推断 size=1 已完成。
     */
    fun inferCompletedSizes(dir: File): Set<Int> {
        val recorded = readCompletedSizes(dir)
        if (recorded.isNotEmpty()) return recorded
        if (runtimeCacheBytes(dir) >= SIZE1_CACHE_BYTES) return setOf(1)
        return emptySet()
    }

    fun gpuRuntimeChunksComplete(dir: File): Boolean {
        val done = inferCompletedSizes(dir)
        return OpenClChunkWarmupSizes.GPU_RUNTIME.filter { it != 1 }.all { it in done }
    }

    fun hasValidReadySnapshot(dir: File): Boolean =
        readySnapshotBytes(dir) > SIZE1_CACHE_MAX_BYTES

    fun sizesNeedingWarmup(
        dir: File,
        serial: IntArray = OpenClChunkWarmupSizes.GPU_RUNTIME,
    ): IntArray {
        val limitsMatch = runtimeChunkLimitsMatch(dir)
        if (limitsMatch && isSerialChunkCacheReady(dir)) return intArrayOf()
        val recorded = inferCompletedSizes(dir)
        val done = if (limitsMatch) recorded else recorded - LEGACY_PADDED_SIZES
        val liveBytes = runtimeCacheBytes(dir)
        val cacheClobbered = !isSerialChunkCacheReady(dir) &&
            liveBytes >= SIZE1_CACHE_BYTES &&
            liveBytes < MIN_SERIAL_CHUNK_CACHE_BYTES &&
            serial.filter { it != 1 }.all { it in recorded }
        val missing = serial.filter { it !in done }
        val needed = when {
            cacheClobbered -> serial.filter { it != 1 }
            missing.isNotEmpty() -> missing
            !isSerialChunkCacheReady(dir) && liveBytes >= SIZE1_CACHE_BYTES -> serial.filter { it != 1 }
            !isSerialChunkCacheReady(dir) -> serial.toList()
            else -> emptyList()
        }
        if (limitsMatch) return needed.toIntArray()
        val withLegacy = needed.toMutableSet()
        LEGACY_PADDED_SIZES.filter { it in serial }.forEach { withLegacy.add(it) }
        return serial.filter { it in withLegacy }.toIntArray()
    }

    /**
     * 现档已达完整体积，或现档已对齐有效快照。
     * 调用方须先 [restoreReadyCacheIfClobbered]，再据此决定是否跳过补编。
     */
    fun isSerialChunkCacheReady(dir: File): Boolean {
        val live = runtimeCacheBytes(dir)
        if (live >= MIN_SERIAL_CHUNK_CACHE_BYTES) return true
        val snap = readySnapshotBytes(dir)
        return snap > SIZE1_CACHE_MAX_BYTES && live >= snap
    }

    /**
     * 现档大于 size=1 且 GPU 运行时档已齐（或体积已达完整体积门槛）时复制旁路快照。
     * 禁止把 ~1MB 的 size=1 现档覆盖已有完整快照。
     */
    fun snapshotReadyCache(dir: File): Boolean {
        val live = largestLiveCacheFile(dir) ?: return false
        val liveBytes = live.length()
        if (liveBytes <= SIZE1_CACHE_MAX_BYTES) return false
        if (liveBytes < MIN_SERIAL_CHUNK_CACHE_BYTES && !gpuRuntimeChunksComplete(dir)) return false
        dir.mkdirs()
        val snap = File(dir, READY_SNAPSHOT_FILE)
        if (snap.isFile && snap.length() >= liveBytes && snap.length() > SIZE1_CACHE_MAX_BYTES) {
            markReadyProgress(dir)
            return true
        }
        live.copyTo(snap, overwrite = true)
        markReadyProgress(dir)
        return snap.isFile && snap.length() > SIZE1_CACHE_MAX_BYTES
    }

    /**
     * load 后若现档小于有效快照，把快照写回 MNN 正在用的 cachefile 名。
     * @return 是否执行了还原
     */
    fun restoreReadyCacheIfClobbered(dir: File): Boolean {
        val snap = File(dir, READY_SNAPSHOT_FILE)
        val snapBytes = if (snap.isFile) snap.length() else 0L
        if (snapBytes <= SIZE1_CACHE_MAX_BYTES) return false
        if (runtimeCacheBytes(dir) >= snapBytes) return false
        val dest = largestLiveCacheFile(dir) ?: File(dir, "model_opencl_mnn_cachefile.bin")
        if (dest.canonicalPath == snap.canonicalPath) return false
        dest.parentFile?.mkdirs()
        snap.copyTo(dest, overwrite = true)
        markReadyProgress(dir)
        return dest.isFile && dest.length() >= snapBytes
    }

    private fun markReadyProgress(dir: File) {
        val recorded = readCompletedSizes(dir)
        if (OpenClChunkWarmupSizes.SERIAL.all { it in recorded }) {
            markSerialComplete(dir)
        } else {
            markGpuRuntimeComplete(dir)
        }
    }

    private fun liveCacheFiles(dir: File): List<File> {
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles().orEmpty().filter { f ->
            f.isFile && MmapCacheClearPolicy.isRuntimeCachefileName(f.name)
        }
    }

    private fun largestLiveCacheFile(dir: File): File? =
        liveCacheFiles(dir).maxByOrNull { it.length() }
}
