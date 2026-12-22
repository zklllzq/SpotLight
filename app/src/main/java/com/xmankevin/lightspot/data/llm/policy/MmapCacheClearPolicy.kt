package com.xmankevin.lightspot.data.llm.policy
import java.io.File

import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
/**
 * mmap 目录清理策略：垃圾输出 / 设置「清除全部 mmap」/ 按槽位清权重 mmap 时，
 * **必须保留** OpenCL 分块预编译产物 `*_mnn_cachefile.bin`，
 * 以及 OpenCL 串行进度 sidecar、完整档快照和当前运行档位标记
 * （`.opencl_serial_chunks`、`.opencl_serial_ready.bin`、`.opencl_runtime_chunk_limits`），
 * 避免再次冷编译（可达数分钟）。
 *
 * 显式要删构图缓存时走 [LlmTaskRouter.clearNpuRuntimeCacheOnlyForSlot]。
 */
object MmapCacheClearPolicy {

    fun isRuntimeCachefileName(name: String): Boolean =
        name.endsWith("_mnn_cachefile.bin") || name.endsWith(".mnn_cachefile.bin")

    fun isStaticMmapName(name: String): Boolean = name.endsWith(".static")

    /** Hexagon 按算子写下的重排权重（`hexagon_w_<hash>.bin`），只认所在目录，不带模型身份。 */
    fun isHexagonWeightCacheName(name: String): Boolean =
        name.startsWith("hexagon_w_") && name.endsWith(".bin")

    fun staticMmapBytes(dir: File): Long {
        if (!dir.isDirectory) return 0L
        return dir.listFiles().orEmpty()
            .filter { it.isFile && isStaticMmapName(it.name) }
            .sumOf { it.length() }
    }

    /** 供推理 debug 日志对照实际 tmp_path 目录内容。 */
    fun describeDirectory(dir: File): String {
        if (!dir.isDirectory) return "path=${dir.absolutePath} missing=true"
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val cacheFiles = files.filter { isRuntimeCachefileName(it.name) }
        val staticFiles = files.filter { isStaticMmapName(it.name) }
        return "path=${dir.absolutePath} cacheCount=${cacheFiles.size} cacheBytes=${cacheFiles.sumOf { it.length() }} " +
            "staticCount=${staticFiles.size} staticBytes=${staticFiles.sumOf { it.length() }}"
    }

    /**
     * 删除 [dir] 下内容，但保留 runtime cachefile（含子目录中的同名规则文件）。
     * @return 实际删除的文件/空目录数量
     */
    fun clearDirectoryPreservingRuntimeCachefiles(dir: File): Int {
        if (!dir.isDirectory) return 0
        var removed = 0
        dir.listFiles()?.forEach { child ->
            removed += when {
                child.isFile && isRuntimeCachefileName(child.name) -> 0
                child.isFile && OpenClRuntimeCachePolicy.isChunkProgressFileName(child.name) -> 0
                child.isFile && OpenClRuntimeCachePolicy.isReadySnapshotFileName(child.name) -> 0
                child.isFile && OpenClRuntimeCachePolicy.isRuntimeChunkLimitsFileName(child.name) -> 0
                child.isDirectory -> {
                    val nested = clearDirectoryPreservingRuntimeCachefiles(child)
                    val emptied = child.listFiles().isNullOrEmpty()
                    if (emptied && child.delete()) nested + 1 else nested
                }
                child.delete() -> 1
                else -> 0
            }
        }
        return removed
    }
}
