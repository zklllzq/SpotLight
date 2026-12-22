package com.xmankevin.lightspot.data.llm.engine

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.clearNpuRuntimeCacheOnlyForSlot
import com.xmankevin.lightspot.data.llm.policy.OnDeviceResumeStuckPolicy
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkWarmupSizes
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.data.prefs.ModelSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * OpenCL 分块冷编译 / 生成前补编。MnnNative 只经 [LlmTaskRouter] 薄封装，不新增旁路调用点。
 */
private fun openClChunkResult(message: String): Result<String> =
    if (message.startsWith("ok")) Result.success(message)
    else Result.failure(IllegalStateException(message))

internal class LlmOpenClWarmup(
    private val router: LlmTaskRouter,
    private val setUseOpenCl: (Boolean) -> Unit,
    private val setLookaheadEnabled: (Boolean) -> Unit,
    private val lastLoadBackend: () -> String,
    private val lastLoadModelErrorCode: () -> Int,
    private val warmupOpenClChunkSizes: (IntArray) -> String,
) {
    suspend fun openClSerialChunkWarmupForImport(
        modelPath: String,
        isMainLite: Boolean,
        sizes: IntArray = OpenClChunkWarmupSizes.SERIAL,
        taskTitle: String = "Main OpenCL 分块编译",
    ): String {
        val file = java.io.File(modelPath)
        if (!file.exists()) return "error:file_missing"
        Log.i(
            TAG,
            "openClSerialChunkWarmupForImport: begin mainLite=$isMainLite path=$modelPath " +
                "sizes=${sizes.joinToString(",")}",
        )
        router.runtime.flags.setLlmSettingsModelLoadInProgress(true)
        return try {
            val queued = router.runtime.onDeviceTaskQueue.runWithTaskId(
                slot = ModelSlot.SUMMARY,
                taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                articleTitle = taskTitle,
                articleLink = null,
                insertAtFront = InferenceEnqueuePolicy.insertAtFront(openClWarmup = true),
            ) { taskId ->
                val tClear = System.currentTimeMillis()
                router.progressReporter?.updatePhase(taskId, "清理旧缓存")
                router.clearNpuRuntimeCacheOnlyForSlot(
                    ModelSlot.SUMMARY,
                    isMainLitePath = isMainLite,
                    backend = "opencl",
                )
                router.recordStageForCurrentTask(
                    OpenClChunkCompileMetrics.STAGE_CLEAR,
                    "清理旧缓存",
                    (System.currentTimeMillis() - tClear).coerceAtLeast(1L),
                )
                if (router.engine.isLoaded()) {
                    runCatching { router.engine.unloadModel() }
                }
                val mmapDirFile = router.slotMmapDir(ModelSlot.SUMMARY, isMainLite, "opencl")
                val mmapDir = mmapDirFile.absolutePath
                setUseOpenCl(true)
                setLookaheadEnabled(false)
                val tLoad = System.currentTimeMillis()
                router.progressReporter?.updatePhase(taskId, "加载模型中")
                val loaded = try {
                    router.engine.loadModel(modelPath, null, mmapDir, -1)
                } catch (e: Exception) {
                    Log.e(TAG, "openClSerialChunkWarmupForImport: loadModel threw", e)
                    false
                }
                val loadMs = (System.currentTimeMillis() - tLoad).coerceAtLeast(1L)
                if (!loaded) {
                    router.recordStageForCurrentTask(
                        "load_model",
                        "加载模型中",
                        loadMs,
                        status = "fail",
                        detail = "load_failed",
                    )
                    return@runWithTaskId openClChunkResult(
                        "error:load_failed backend=${lastLoadBackend()} " +
                            "code=${lastLoadModelErrorCode()}",
                    )
                }
                val backend = lastLoadBackend()
                router.progressReporter?.updateBackend(taskId, backend)
                router.progressReporter?.updateModelPipeline(
                    taskId,
                    "GPU (OpenCL)",
                    "Main",
                )
                if (!backend.contains("opencl", ignoreCase = true)) {
                    router.recordStageForCurrentTask(
                        "load_model",
                        "加载模型中",
                        loadMs,
                        status = "fail",
                        detail = "not_opencl backend=$backend",
                    )
                    runCatching { router.engine.unloadModel() }
                    return@runWithTaskId openClChunkResult("error:not_opencl backend=$backend")
                }
                router.recordStageForCurrentTask(
                    "load_model",
                    "加载模型中",
                    loadMs,
                    detail = "backend=$backend",
                )
                val parts = ArrayList<String>(sizes.size)
                var memStartMb: Long? = null
                var memEndMb: Long? = null
                var okCount = 0
                var failCount = 0
                for (i in sizes.indices) {
                    val size = sizes[i]
                    router.progressReporter?.updatePhase(
                        taskId,
                        "编译分块 ${i + 1}/${sizes.size}（块大小 $size）",
                    )
                    val tChunk = System.currentTimeMillis()
                    val part = warmupOpenClChunkSizeWithHeartbeat(
                        taskId = taskId,
                        size = size,
                        index = i,
                        total = sizes.size,
                    )
                    val wallMs = OpenClChunkCompileMetrics.parseChunkWallMs(part, size)
                        ?: (System.currentTimeMillis() - tChunk).coerceAtLeast(1L)
                    val partMemStart = OpenClChunkCompileMetrics.parseMemStartMb(part)
                    val partMemEnd = OpenClChunkCompileMetrics.parseMemEndMb(part)
                    if (memStartMb == null) memStartMb = partMemStart
                    if (partMemEnd != null) memEndMb = partMemEnd
                    val failN = Regex("""\bfail=(\d+)""").find(part)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val failed = !part.startsWith("ok") ||
                        (failN != null && failN > 0) ||
                        part.contains("FAIL_s")
                    if (failed) failCount++ else okCount++
                    if (!failed) {
                        OpenClRuntimeCachePolicy.recordCompletedSize(mmapDirFile, size)
                    }
                    router.recordStageForCurrentTask(
                        OpenClChunkCompileMetrics.chunkStageId(size),
                        "编译 size=$size",
                        wallMs.coerceAtLeast(1L),
                        status = if (failed) "fail" else "ok",
                        detail = buildString {
                            append("size=$size wall_ms=$wallMs")
                            partMemStart?.let { append(" memStartMb=$it") }
                            partMemEnd?.let { append(" memEndMb=$it") }
                        },
                    )
                    if (failed) {
                        runCatching { router.engine.unloadModel() }
                        return@runWithTaskId openClChunkResult(
                            if (part.startsWith("error:")) part else "error:$part",
                        )
                    }
                    OpenClRuntimeCachePolicy.snapshotReadyCache(mmapDirFile)
                    parts.add(part)
                }
                val tFlush = System.currentTimeMillis()
                router.progressReporter?.updatePhase(taskId, "写盘缓存")
                OpenClRuntimeCachePolicy.snapshotReadyCache(mmapDirFile)
                if (failCount == 0 &&
                    sizes.toSet().containsAll(OpenClChunkWarmupSizes.GPU_RUNTIME.asList())
                ) {
                    OpenClRuntimeCachePolicy.markRuntimeChunkLimits(mmapDirFile)
                }
                val cacheBytes = OpenClRuntimeCachePolicy.runtimeCacheBytes(java.io.File(mmapDir))
                runCatching { router.engine.unloadModel() }
                OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(mmapDirFile)
                router.recordStageForCurrentTask(
                    OpenClChunkCompileMetrics.STAGE_FLUSH,
                    "写盘缓存",
                    (System.currentTimeMillis() - tFlush).coerceAtLeast(1L),
                    detail = buildString {
                        append("cacheBytes=$cacheBytes")
                        memStartMb?.let { append(" memStartMb=$it") }
                        memEndMb?.let { append(" memEndMb=$it") }
                        append(" ok=$okCount fail=$failCount")
                    },
                )
                openClChunkResult(parts.lastOrNull() ?: "ok")
            }
            queued.getOrElse { it.message ?: "error:load_failed" }
        } catch (e: CancellationException) {
            Log.w(TAG, "openClSerialChunkWarmupForImport: cancelled (caller may continue import)", e)
            "error:cancelled:${e.message ?: e.javaClass.simpleName}"
        } catch (e: Exception) {
            Log.e(TAG, "openClSerialChunkWarmupForImport failed", e)
            "error:exception:${e.message}"
        } finally {
            router.runtime.flags.setLlmSettingsModelLoadInProgress(false)
            Log.i(TAG, "openClSerialChunkWarmupForImport: end mainLite=$isMainLite")
        }
    }

    private suspend fun warmupOpenClChunkSizeWithHeartbeat(
        taskId: String,
        size: Int,
        index: Int,
        total: Int,
    ): String = coroutineScope {
        val startedAt = System.currentTimeMillis()
        val heartbeat = launch(Dispatchers.Default) {
            while (isActive) {
                delay(OnDeviceResumeStuckPolicy.OPENCL_CHUNK_COMPILE_HEARTBEAT_MS)
                val elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(1L)
                router.progressReporter?.updatePhase(
                    taskId,
                    "编译分块 ${index + 1}/$total（块大小 $size，已用 ${elapsedSec} 秒）",
                )
            }
        }
        try {
            warmupOpenClChunkSizes(intArrayOf(size))
        } finally {
            heartbeat.cancel()
        }
    }

    suspend fun debugOpenClSerialChunkWarmup(
        sizes: IntArray = OpenClChunkWarmupSizes.SERIAL,
    ): String {
        if (!BuildConfig.DEBUG) return "error:release_build"
        val path = router.manager.getDeployedModelPath(ModelSlot.SUMMARY)
            ?: return "error:main_not_deployed"
        return openClSerialChunkWarmupForImport(
            modelPath = path,
            isMainLite = false,
            sizes = sizes,
            taskTitle = "OpenCL 分块冷编译",
        )
    }

    suspend fun retryOpenClChunkWarmup(isMainLite: Boolean): String {
        val path = if (isMainLite) {
            router.manager.getDeployedMainLitePath(ModelSlot.SUMMARY)
        } else {
            router.manager.getDeployedModelPath(ModelSlot.SUMMARY)
        } ?: return if (isMainLite) "error:main_lite_not_deployed" else "error:main_not_deployed"
        Log.i(TAG, "retryOpenClChunkWarmup: mainLite=$isMainLite path=$path")
        return openClSerialChunkWarmupForImport(
            modelPath = path,
            isMainLite = isMainLite,
        )
    }

    suspend fun ensureOpenClSerialChunkCacheIfNeeded(allowWarmup: Boolean = true) {
        val backend = lastLoadBackend()
        if (!backend.contains("opencl", ignoreCase = true)) return
        if (!router.engine.isLoaded()) return
        val mmapPath = router.lastLoadedMmapDir.get()
        if (mmapPath.isNullOrBlank()) {
            Log.w(TAG, "ensureOpenClSerialChunkCache: skip, mmap dir unknown backend=$backend")
            return
        }
        val dir = java.io.File(mmapPath)
        if (OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir)) {
            router.infoAndCaptureToDisk(
                "ensureOpenClSerialChunkCache: restored ready snapshot bytes=" +
                    "${OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)} path=${dir.absolutePath}",
            )
            router.recordDebugOpenClCacheStage(
                OpenClRuntimeCachePolicy.STAGE_CACHE_GENERATE,
                "OpenCL 缓存（已还原）",
                dir,
            )
        }
        val bytes = OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)
        val needed = OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir)
        if (needed.isEmpty()) {
            OpenClRuntimeCachePolicy.snapshotReadyCache(dir)
            router.infoAndCaptureToDisk(
                "ensureOpenClSerialChunkCache: ready bytes=$bytes completed=" +
                    "${OpenClRuntimeCachePolicy.inferCompletedSizes(dir)} path=${dir.absolutePath}",
            )
            return
        }
        if (!allowWarmup) {
            router.infoAndCaptureToDisk(
                "ensureOpenClSerialChunkCache: skip warmup (interactive) needed=" +
                    "${needed.joinToString(",")} bytes=$bytes path=${dir.absolutePath}",
            )
            return
        }
        router.infoAndCaptureToDisk(
            "ensureOpenClSerialChunkCache: resume needed=${needed.joinToString(",")} " +
                "bytes=$bytes completed=${OpenClRuntimeCachePolicy.inferCompletedSizes(dir)} " +
                "path=${dir.absolutePath}",
        )
        router.reportPhase("编译 OpenCL 分块缓存")
        var failedAny = false
        for (i in needed.indices) {
            val size = needed[i]
            router.reportPhase("编译 OpenCL 分块 ${i + 1}/${needed.size}（size=$size）")
            val tChunk = System.currentTimeMillis()
            val part = warmupOpenClChunkSizes(intArrayOf(size))
            val wallMs = (System.currentTimeMillis() - tChunk).coerceAtLeast(1L)
            val failN = Regex("""\bfail=(\d+)""").find(part)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val failed = !part.startsWith("ok") || (failN != null && failN > 0) || part.contains("FAIL_s")
            router.recordStageForCurrentTask(
                OpenClChunkCompileMetrics.chunkStageId(size),
                "编译 size=$size",
                wallMs,
                status = if (failed) "fail" else "ok",
                detail = "pre_generate_warmup size=$size",
            )
            if (failed) {
                failedAny = true
                Log.w(TAG, "ensureOpenClSerialChunkCache: size=$size failed part=$part")
            } else {
                OpenClRuntimeCachePolicy.recordCompletedSize(dir, size)
                OpenClRuntimeCachePolicy.snapshotReadyCache(dir)
            }
        }
        if (!failedAny) {
            OpenClRuntimeCachePolicy.markRuntimeChunkLimits(dir)
        }
        OpenClRuntimeCachePolicy.snapshotReadyCache(dir)
        router.reportPhase("生成中")
    }

    private companion object {
        const val TAG = "LlmTaskRouter"
    }
}
