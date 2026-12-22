package com.xmankevin.lightspot.data.llm.engine
import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.CloudLlmTimeout
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.estimateLlmTokenCount
import com.xmankevin.lightspot.data.llm.policy.MmapCacheClearPolicy
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
import com.xmankevin.lightspot.data.llm.residency.V14717ResidencyDebugLog
    /** 估算中文/英文混合文本的 token 数（粗略：1 CJK 字符 ≈ 0.67 token，1 英文字符 ≈ 0.25 token） */
internal fun LlmTaskRouter.estimateTokenCount(text: String): Int = estimateLlmTokenCount(text)

internal suspend fun LlmTaskRouter.generateWithTimeout(
        systemPrompt: String,
        userPrompt: String,
        prefixCacheKey: String? = null,
        maxNewTokens: Int = -1,
        timeoutMs: Long = 300_000L,
        structuredJsonDecode: Boolean = false,
        translationGreedyDecode: Boolean = false,
        freeformSummaryGreedyDecode: Boolean = false,
        inboxTriageExpectedBuckets: Int? = null,
        skipOpenClChunkWarmup: Boolean = false,
    ): Result<String> = onDeviceGenerate.generateWithTimeout(
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        prefixCacheKey = prefixCacheKey,
        maxNewTokens = maxNewTokens,
        timeoutMs = timeoutMs,
        structuredJsonDecode = structuredJsonDecode,
        translationGreedyDecode = translationGreedyDecode,
        freeformSummaryGreedyDecode = freeformSummaryGreedyDecode,
        inboxTriageExpectedBuckets = inboxTriageExpectedBuckets,
        skipOpenClChunkWarmup = skipOpenClChunkWarmup,
    )

    /**
     * 收藏 / 速览 / 画像共用：成功只跑一轮；空壳同会话再生成一次；
     * 最近一次仍是空壳则停（不重装、不去 CPU）；已有正文却仍解析失败则按强制档再 load 一次。
     */
internal suspend fun <T> LlmTaskRouter.generateOnDeviceWithEmptyShellRecovery(
        logLabel: String,
        capability: AiCapability,
        taskType: LlmTaskRouter.TaskType,
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int,
        prefixCacheKey: String?,
        timeoutMs: Long = 300_000L,
        structuredJsonDecode: Boolean = false,
        isEmptyShell: (String) -> Boolean,
        parse: suspend (String) -> Result<T>,
    ): Result<T> = onDeviceGenerate.generateOnDeviceWithEmptyShellRecovery(
        logLabel = logLabel,
        capability = capability,
        taskType = taskType,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        maxNewTokens = maxNewTokens,
        prefixCacheKey = prefixCacheKey,
        timeoutMs = timeoutMs,
        structuredJsonDecode = structuredJsonDecode,
        isEmptyShell = isEmptyShell,
        parse = parse,
    )

    /**
     * Fix 10: retry / 超时路径中安全卸载模型：先取消 + 等待 JNI 空闲，再按 [ResidencyRetryUnloadPolicy] 决定 unload 或仅 resetSession。
     */
internal suspend fun LlmTaskRouter.safeUnloadForRetry(
        forceUnload: Boolean = false,
        nonRoutinePathSwitch: Boolean = false,
    ) {
        MnnNative.requestCancelGeneration()
        withContext(Dispatchers.IO) { MnnNative.waitForGenerationIdle() }
        val residency = runtime.onDeviceModelResidencyController.shouldSkipSummaryIdleUnload()
        val pressure = runtime.flags.resourcePressureState.value
        val shouldUnload = ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
            residencySkipIdleUnload = residency,
            resourcePressure = pressure,
            forceUnload = forceUnload,
            nonRoutinePathSwitch = nonRoutinePathSwitch,
        )
        if (!shouldUnload) {
            withContext(Dispatchers.IO) { MnnNative.resetLlmSession() }
            android.util.Log.d(LlmTaskRouter.TAG, "safeUnloadForRetry: skip unload (model residency), reset session")
            recordStageForCurrentTask("unload_skipped", "驻留跳过卸载", 0L, status = "skipped", detail = "residency_reset_session")
            V14717ResidencyDebugLog.emit(
                "retry_unload",
                mapOf(
                    "action" to "skip_reset_session",
                    "reason" to "cpu_residency_effective",
                    "actualBackend" to runCatching { MnnNative.getLastLoadBackend() }.getOrDefault(""),
                ),
            )
            return
        }
        val unloadStart = System.currentTimeMillis()
        engine.unloadModel()
        val unloadMs = (System.currentTimeMillis() - unloadStart).coerceAtLeast(1L)
        recordStageForCurrentTask("unload", "卸载", unloadMs)
        lastLoadedSummaryUsedMainLite.set(false)
        lastLoadedForcedLevel.set(0)
        lastLoadedPowerMode.set("normal")
        warmupCompletedByKey.clear()
        lastLoadedMmapDir.set(null)
    }

    /**
     * 收藏/标签等 **JSON 结构化输出** 的首次推理前调用：在模型已加载、且当前无进行中的 generate 时，
     * 显式 [MnnNative.resetLlmSession] 清掉上一任务（翻译、摘要等）残留在图内的状态。
     * 与 native generate 内的 reset 互补：确保「入队到本次 generate」之间无脏 KV。
     * 函数名为历史命名（Router 函数名冻结，只减不增），行为与后端无关。
     */
internal suspend fun LlmTaskRouter.prepareNpuSessionBeforeStructuredGenerate() {
        withContext(Dispatchers.IO) {
            MnnNative.waitForGenerationIdle(5_000L)
            MnnNative.resetLlmSession()
        }
    }

    /** D1：应用从后台恢复检测到任务卡死时调用，释放引擎以便后续 ensureEngineLoaded 干净加载。 */
suspend fun LlmTaskRouter.resetEngineAfterStuck() {
        safeUnloadForRetry(forceUnload = true)
    }

    /**
     * 清除指定槽位的 mmap 缓存目录，使下次推理重新 warmup 权重映射。
     * SUMMARY 且 [isMainLitePath] 非 null 时只清对应变体子目录。
     *
     * **保留** `*_mnn_cachefile.bin` / `.mnn_cachefile.bin`（OpenCL 分块预编译产物），
     * 禁止因垃圾输出等路径整目录 wipe 毁掉数分钟的冷编译结果。
     * 若需主动重编构图缓存，使用 [clearNpuRuntimeCacheOnlyForSlot]。
     *
     * @return true 表示清除成功或目录不存在
     */
fun LlmTaskRouter.clearMmapCacheForSlot(slot: ModelSlot, isMainLitePath: Boolean? = null): Boolean {
        val mnnDataRoot = java.io.File(context.filesDir, "mnn_data")
        val dirs = when {
            slot == ModelSlot.SUMMARY && isMainLitePath == null ->
                ResidencyRetryUnloadPolicy.summaryMmapDirectoriesToClear(mnnDataRoot)
            else ->
                listOf(ResidencyRetryUnloadPolicy.resolveMmapDirectory(mnnDataRoot, slot, isMainLitePath == true))
        }
        var ok = true
        for (dir in dirs) {
            if (!dir.exists()) continue
            ok = try {
                val removed = MmapCacheClearPolicy.clearDirectoryPreservingRuntimeCachefiles(dir)
                Log.i(
                    LlmTaskRouter.TAG,
                    "clearMmapCacheForSlot: cleared slot=${slot.name}, path=${dir.absolutePath}, " +
                        "removed=$removed (kept *_mnn_cachefile.bin)",
                )
                true
            } catch (e: Exception) {
                Log.e(LlmTaskRouter.TAG, "clearMmapCacheForSlot: failed slot=${slot.name} path=${dir.absolutePath}", e)
                false
            } && ok
        }
        warmupCompletedByKey.clear()
        return ok
    }

    /**
     * 仅清除 Runtime 构图缓存 / 版本文件，保留权重 mmap（*.static）与 prefix cache。
     * [backend] 非空时只清对应子目录（如 OpenCL 重编）；空则清变体根 + 各后端子目录。
     * 函数名为历史命名（Router 函数名冻结，只减不增），行为与后端无关。
     */
fun LlmTaskRouter.clearNpuRuntimeCacheOnlyForSlot(
        slot: ModelSlot,
        isMainLitePath: Boolean = false,
        backend: String? = null,
    ): Boolean {
        val root = java.io.File(context.filesDir, "mnn_data")
        val variant = ResidencyRetryUnloadPolicy.resolveMmapDirectory(root, slot, isMainLitePath)
        val dirs = if (backend != null) {
            listOf(ResidencyRetryUnloadPolicy.resolveMmapDirectory(root, slot, isMainLitePath, backend))
        } else {
            listOf(variant) + ResidencyRetryUnloadPolicy.MMAP_BACKEND_BUCKETS.map { java.io.File(variant, it) }
        }
        return try {
            var removed = 0
            for (dir in dirs) {
                if (!dir.isDirectory) continue
                dir.listFiles()?.forEach { f ->
                    val name = f.name
                    val shouldRemove = name == ".mnn_cache_version" ||
                        MmapCacheClearPolicy.isRuntimeCachefileName(name) ||
                        OpenClRuntimeCachePolicy.isChunkProgressFileName(name) ||
                        OpenClRuntimeCachePolicy.isReadySnapshotFileName(name) ||
                        OpenClRuntimeCachePolicy.isRuntimeChunkLimitsFileName(name)
                    if (shouldRemove && f.delete()) removed++
                }
            }
            Log.i(
                LlmTaskRouter.TAG,
                "clearNpuRuntimeCacheOnlyForSlot: slot=${slot.name} backend=${backend ?: "all"} " +
                    "removed=$removed (kept .static weight mmap)",
            )
            true
        } catch (e: Exception) {
            Log.e(LlmTaskRouter.TAG, "clearNpuRuntimeCacheOnlyForSlot: failed slot=${slot.name} backend=$backend", e)
            false
        }
    }

    /**
     * 清除所有槽位的 mmap 权重/映射缓存。由设置页「清除 mmap 缓存」按钮触发。
     *
     * **保留**各子目录下 `*_mnn_cachefile.bin` / `.mnn_cachefile.bin`（OpenCL 分块预编译产物），
     * 与 [clearMmapCacheForSlot] 一致。若需删构图缓存，用 [clearNpuRuntimeCacheOnlyForSlot]
     * 或删除模型部署流程。
     *
     * @return true 表示全部清除成功
     */
fun LlmTaskRouter.clearAllMmapCache(): Boolean {
        val mmapRoot = java.io.File(java.io.File(context.filesDir, "mnn_data"), "mmap")
        if (!mmapRoot.exists()) return true
        return try {
            val removed = MmapCacheClearPolicy.clearDirectoryPreservingRuntimeCachefiles(mmapRoot)
            warmupCompletedByKey.clear()
            Log.i(
                LlmTaskRouter.TAG,
                "clearAllMmapCache: cleared mmap under ${mmapRoot.absolutePath}, removed=$removed " +
                    "(kept *_mnn_cachefile.bin)",
            )
            true
        } catch (e: Exception) {
            Log.e(LlmTaskRouter.TAG, "clearAllMmapCache: failed to clear all mmap cache", e)
            false
        }
    }

    /**
     * 仅在「构图损坏」或 JNI GarbageGuard 中止时自动清 mmap（受 autoCleanMmapOnGarbage 控制）。
     * 短输出 / 非 JSON / 仅缺结构锚点 → **不 wipe**，由调用方走重试或 CPU 回退。
     */
internal suspend fun LlmTaskRouter.autoClearMmapIfGarbage(raw: String, slot: ModelSlot) {
        val jniGarbageAborted = MnnNative.wasLastGenerationGarbage()
        if (!OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap(raw, jniGarbageAborted)) {
            if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(raw)) {
                Log.i(
                    LlmTaskRouter.TAG,
                    "autoClearMmapIfGarbage: skip wipe (parse/format anomaly, not graph corruption) " +
                        "slot=${slot.name} len=${raw.length} head=${raw.trim().take(40)}",
                )
            }
            return
        }
        val autoClean = dataStore.autoCleanMmapOnGarbage.first()
        if (!autoClean) return
        val backend = MnnNative.getLastLoadBackend()
        Log.w(
            LlmTaskRouter.TAG,
            "autoClearMmapIfGarbage: graph-corruption for slot=${slot.name} backend=$backend " +
                "jni=$jniGarbageAborted, clearing mmap (preserving *_mnn_cachefile.bin)",
        )
        val weightsPath = engine.currentModelPath()
        val isMainLite = weightsPath?.let { pathMatchesDeployedMainLite(it, slot) } ?: false
        if (engine.isLoaded()) {
            safeUnloadForRetry(forceUnload = true)
        }
        clearMmapCacheForSlot(slot, isMainLite)
    }

    /** 云端 DeepSeek 有效 API key（仅用户已保存的 Key）。 */
internal suspend fun LlmTaskRouter.resolveEffectiveDeepSeekKey(): String =
        runtime.deepSeekDataStore.getEffectiveApiKey()

internal suspend fun LlmTaskRouter.resolveDeepSeekModelForCapability(capability: AiCapability): String =
        CloudModelResolver.resolveModelId(dataStore, capability)

    /** 云端 DeepSeek 展示 / pipeline 文案（含 AI 能力管理中的云侧模型 override）。 */
internal suspend fun LlmTaskRouter.resolveCloudPipelineLabelForCapability(capability: AiCapability): String =
        CloudModelResolver.resolvePipelineLabel(dataStore, capability)

    /** 端云协同播客 pipeline：`DeepSeek V4 * → 系统 TTS`。 */
internal suspend fun LlmTaskRouter.resolvePodcastHybridCloudPipelineLabel(): String =
        CloudModelResolver.resolvePodcastHybridPipeline(dataStore)

    /**
     * 云端能力：只按输出形态走 [DeepSeekCloudEngine.chatJson] 或 [DeepSeekCloudEngine.chatText]。
     * 禁止再套「分点摘要」模板。模型 ID 由 [resolveDeepSeekModelForCapability] 解析，可用 [modelOverride] 覆盖（如画像分触发档）。
     */
internal suspend fun LlmTaskRouter.invokeCloudLlmForCapability(
        capability: AiCapability,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        articleLink: String? = null,
        output: CloudLlmOutput? = null,
        timeout: CloudLlmTimeout? = null,
        temperature: Float? = null,
        modelOverride: String? = null,
        jsonRetryCap: Int? = null,
    ): Result<String> = capabilityPrompt.invokeCloudLlmForCapability(
        capability = capability,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        maxTokens = maxTokens,
        articleLink = articleLink,
        output = output,
        timeout = timeout,
        temperature = temperature,
        modelOverride = modelOverride,
        jsonRetryCap = jsonRetryCap,
    )

internal suspend fun LlmTaskRouter.runCapabilityPrompt(
        capability: AiCapability,
        taskLabel: String,
        userPrompt: String,
        articleTitle: String? = null,
        articleLink: String? = null,
        taskType: LlmTaskRouter.TaskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
        maxNewTokens: Int = 768,
        reportToInferenceTaskList: Boolean = true,
        generateTimeoutMs: Long? = null,
    ): Result<String> = capabilityPrompt.runCapabilityPrompt(
        capability = capability,
        taskLabel = taskLabel,
        userPrompt = userPrompt,
        articleTitle = articleTitle,
        articleLink = articleLink,
        taskType = taskType,
        maxNewTokens = maxNewTokens,
        reportToInferenceTaskList = reportToInferenceTaskList,
        generateTimeoutMs = generateTimeoutMs,
    )

