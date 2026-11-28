package com.xmankevin.lightspot.data.llm

/**
 * 端侧模型部署与路径解析：App 内模型根目录为 `files/on_device_llm_models/`。
 * 与官方 Qwen MNN 包对照时重点核对 config、backend、mmap 与 JNI 加载契约（MNN 3.5）。
 */
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.xmankevin.lightspot.util.concurrent.sortedByLastModifiedSnapshotDescending
import android.util.Log
import com.xmankevin.lightspot.data.llm.engine.ON_DEVICE_MODELS_DIR_NAME
import com.xmankevin.lightspot.data.llm.engine.OnDeviceModelCleanup
import com.xmankevin.lightspot.data.llm.engine.resolveManagedModelCleanupTarget
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 端侧大模型管理器（SUMMARY / EMBED 可部署；[ModelSlot.TTS] 已废弃，导入会被拒绝）。
 * 每个 [ModelSlot] 使用独立子目录 `on_device_llm_models/{slot.prefix}/`。
 * 负责 MNN 模型文件的选择、解压、部署和配置管理。
 */
class OnDeviceLlmManager(
    private val context: Context,
    private val dataStore: OnDeviceLlmDataStore,
    private val isLlmTaskRouterInitialized: () -> Boolean = { false },
    private val openClSerialChunkWarmup: (suspend (String, Boolean) -> String)? = null,
) {
    companion object {
        private const val TAG = "OnDeviceLlmManager"
        internal const val MODELS_DIR_NAME = ON_DEVICE_MODELS_DIR_NAME
    }

    /** 部署产物清理（Main / Main Lite / 槽位 / 全量 / 临时产物），与本类共用 [getSlotDirectory]。 */
    private val cleanup = OnDeviceModelCleanup(context, dataStore) { slot -> getSlotDirectory(slot) }

    /** 获取指定槽位的模型存储目录 */
    fun getSlotDirectory(slot: ModelSlot): File {
        return File(File(context.filesDir, MODELS_DIR_NAME), slot.prefix).apply {
            if (!exists()) mkdirs()
        }
    }

    /** 兼容：获取模型根目录 */
    fun getModelsDirectory(): File {
        return File(context.filesDir, MODELS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * SUMMARY Main / Main Lite 导入末段：若设备支持 OpenCL 则尽力分块冷编译写盘。
     * - 设备不支持 OpenCL：跳过，导入仍成功。
     * - 编译失败：不阻断导入（调用方不回滚），返回 false 供 toast 提示可手动重试。
     * @return true 表示跳过或编译成功；false 表示尝试过但失败（导入仍应成功）
     */
    private suspend fun runOpenClChunkWarmupBestEffortForSummaryImport(
        targetSlot: ModelSlot,
        modelPath: String,
        isMainLite: Boolean,
    ): Boolean {
        if (targetSlot != ModelSlot.SUMMARY) return true
        if (!isLlmTaskRouterInitialized()) {
            Log.w(TAG, "runOpenClChunkWarmup: router not ready, skip")
            markOpenClWarmupNotDone(isMainLite, targetSlot, "路由器未就绪")
            return false
        }
        val openClOk = runCatching {
            dataStore.getOpenClSupported()
        }.getOrDefault(true)
        if (!openClOk) {
            Log.i(TAG, "runOpenClChunkWarmup: device OpenCL unsupported, skip")
            return true
        }
        val stage = "OpenCL 分块冷编译中（1→512，约数分钟）⋯"
        if (isMainLite) {
            dataStore.setDeployStageMessageForMainLite(stage, targetSlot)
            dataStore.setDeployProgressForMainLite(80, targetSlot)
        } else {
            dataStore.setDeployStageMessage(stage, targetSlot)
            dataStore.setDeployProgress(80, targetSlot)
        }
        val warmup = openClSerialChunkWarmup
        if (warmup == null) {
            Log.w(TAG, "runOpenClChunkWarmup: warmup callback not wired, skip")
            markOpenClWarmupNotDone(isMainLite, targetSlot, "预编译未接入")
            return false
        }
        val result = try {
            warmup(modelPath, isMainLite)
        } catch (e: CancellationException) {
            Log.w(TAG, "runOpenClChunkWarmup: cancelled (import continues)", e)
            "error:cancelled:${e.message ?: e.javaClass.simpleName}"
        }
        if (!result.startsWith("ok")) {
            Log.w(TAG, "runOpenClChunkWarmup: failed (import continues) result=$result")
            val soft = "部署文件已就绪；OpenCL 预编译失败，可稍后点「OpenCL 预编译」重试"
            if (isMainLite) {
                dataStore.setDeployStageMessageForMainLite(soft, targetSlot)
            } else {
                dataStore.setDeployStageMessage(soft, targetSlot)
            }
            return false
        }
        Log.i(TAG, "runOpenClChunkWarmup: success mainLite=$isMainLite result=$result")
        return true
    }

    /** 导入可以成功，但不得把「没跑预编译」说成已经分块编译完成。 */
    private suspend fun markOpenClWarmupNotDone(
        isMainLite: Boolean,
        targetSlot: ModelSlot,
        reason: String,
    ) {
        val soft = "部署文件已就绪；OpenCL 预编译失败（$reason），可稍后点「OpenCL 预编译」重试"
        if (isMainLite) {
            dataStore.setDeployStageMessageForMainLite(soft, targetSlot)
        } else {
            dataStore.setDeployStageMessage(soft, targetSlot)
        }
    }

    /** 检测是否为 MNN 模型目录（llm.mnn、embedding.mnn、config.json、*.mnn 等）。不含 ONNX/Sherpa TTS 包。 */
    fun isMnnModelDirectory(dir: File): Boolean {
        if (!dir.isDirectory) return false
        val files = dir.listFiles()?.map { it.name.lowercase() } ?: return false

        // 检查是否包含 MNN 模型文件（llm.mnn、embedding.mnn、llm.mnn.weight、embedding.mnn.weight、config.json）
        // 或者包含任何 .mnn 文件（更宽松的检查）
        return files.any { 
            it == "llm.mnn" || 
            it == "embedding.mnn" ||
            it == "llm.mnn.weight" || 
            it == "embedding.mnn.weight" ||
            it == "config.json" ||
            it.endsWith(".mnn") ||
            it.endsWith(".mnn.weight")
        }
    }

    /**
     * 在目录中查找 MNN 模型主文件（按槽位：llm.mnn / embedding.mnn 或同目录下其它 .mnn）。
     */
    fun findMnnModelFile(dir: File, slot: ModelSlot = ModelSlot.SUMMARY): File? {
        if (!dir.isDirectory) return null
        if (slot == ModelSlot.TTS) return null
        val files = dir.listFiles()?.filter { it.isFile } ?: return null
        return when (slot) {
            ModelSlot.EMBED -> files.firstOrNull { it.name.lowercase() == "embedding.mnn" }
                ?: files.firstOrNull { it.name.lowercase() == "llm.mnn" }
            ModelSlot.SUMMARY -> files.firstOrNull { it.name.lowercase() == "llm.mnn" }
                ?: files.firstOrNull { it.name.lowercase() == "embedding.mnn" }
            ModelSlot.TTS -> null
        }
    }

    /** 兼容：无槽位时按 llm.mnn / embedding.mnn 查找 */
    fun findMnnModelFile(dir: File): File? = findMnnModelFile(dir, ModelSlot.SUMMARY)

    /** 在 SUMMARY 槽位中优先解析真正的主模型路径，避免误用 draft/draft_lite。 */
    private fun resolvePreferredSummaryMainPath(slotDir: File, storedPath: String?): String? {
        val normalized = storedPath?.replace('\\', '/') ?: return null
        val pointsToDraft = normalized.contains("/draft/") || normalized.endsWith("/draft") ||
            normalized.contains("/draft_lite/") || normalized.endsWith("/draft_lite")
        if (!pointsToDraft) return storedPath

        val candidates = slotDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("model_") }
            ?.sortedByLastModifiedSnapshotDescending()
            .orEmpty()

        val mainFromModelDir = candidates.firstNotNullOfOrNull { dir ->
            val llm = File(dir, "llm.mnn")
            llm.takeIf { it.exists() && it.isFile }?.absolutePath
        }
        return mainFromModelDir ?: storedPath
    }

    /** 检查指定槽位的模型是否已部署 */
    suspend fun isModelDeployed(slot: ModelSlot = ModelSlot.SUMMARY): Boolean {
        if (!dataStore.isDeployed(slot)) return false
        return getDeployedModelPath(slot)?.let { File(it).exists() } == true
    }

    /** 获取指定槽位已部署模型的路径 */
    suspend fun getDeployedModelPath(slot: ModelSlot = ModelSlot.SUMMARY): String? {
        if (!dataStore.isDeployed(slot)) return null
        val storedPath = dataStore.getModelPath(slot) ?: return null
        val resolvedPath = if (slot == ModelSlot.SUMMARY) {
            val slotDir = getSlotDirectory(slot)
            resolvePreferredSummaryMainPath(slotDir, storedPath)
        } else {
            storedPath
        }
        if (slot == ModelSlot.SUMMARY && resolvedPath != null && resolvedPath != storedPath) {
            Log.w(TAG, "getDeployedModelPath: summary path corrected from $storedPath to $resolvedPath")
            dataStore.setModelPath(slot, resolvedPath)
            val correctedName = File(resolvedPath).parentFile?.name
            if (!correctedName.isNullOrBlank()) dataStore.setModelName(slot, correctedName)
        }
        return resolvedPath?.takeIf { File(it).exists() }
    }

    /** 检查指定槽位 Main Lite 是否已部署（仅 SUMMARY 支持） */
    suspend fun isMainLiteDeployed(slot: ModelSlot): Boolean {
        if (slot == ModelSlot.EMBED) return false
        return dataStore.isMainLiteDeployed(slot) &&
            dataStore.getMainLitePath(slot)?.let { File(it).exists() } == true
    }

    /** 获取指定槽位已部署 Main Lite 的路径 */
    suspend fun getDeployedMainLitePath(slot: ModelSlot): String? {
        if (slot == ModelSlot.EMBED) return null
        return if (isMainLiteDeployed(slot)) dataStore.getMainLitePath(slot) else null
    }

    /** 部署 Main Lite 第二套主模型到 `summary/main_lite/`（从 MNN 目录或 zip Uri） */
    suspend fun deployMainLiteFromMnnUri(uri: Uri, targetSlot: ModelSlot): Boolean = withContext(Dispatchers.IO) {
        if (targetSlot == ModelSlot.EMBED) {
            Log.w(TAG, "deployDraftFromMnnUri: EMBED slot does not support draft")
            return@withContext false
        }
        Log.d(TAG, "deployMainLiteFromMnnUri: start, slot=$targetSlot, uri=$uri")
        
        // 初始化进度和阶段消息（Main Lite 独立进度，不占用主模型卡）
        dataStore.setDeployError(null, targetSlot)
        dataStore.setDeployStageMessageForMainLite(null, targetSlot)
        dataStore.setDeployProgressForMainLite(0, targetSlot)
        dataStore.setDeployStageMessageForMainLite("文件校验中⋯", targetSlot)
        dataStore.setDeployProgressForMainLite(5, targetSlot)
        
        try {
            val slotDir = getSlotDirectory(targetSlot)
            val mainLiteDir = File(slotDir, "main_lite")
            if (!mainLiteDir.exists() && !mainLiteDir.mkdirs()) {
                Log.e(TAG, "deployMainLiteFromMnnUri: failed to create main_lite dir: ${mainLiteDir.absolutePath}")
                return@withContext false
            }
            
            // 检查是否为 zip 文件：优先检查 MIME type，其次检查文件名和 URI
            val mimeType = try {
                context.contentResolver.getType(uri) ?: ""
            } catch (e: Exception) {
                Log.w(TAG, "deployDraftFromMnnUri: failed to get MIME type for $uri", e)
                ""
            }
            val fileName = uri.lastPathSegment ?: ""
            val uriString = uri.toString()
            val isZip = mimeType.contains("zip", ignoreCase = true) || 
                       mimeType.contains("application/x-zip", ignoreCase = true) ||
                       mimeType.contains("application/zip", ignoreCase = true) ||
                       fileName.endsWith(".zip", ignoreCase = true) ||
                       uriString.endsWith(".zip", ignoreCase = true) ||
                       uriString.contains(".zip", ignoreCase = true)
            
            Log.d(TAG, "deployDraftFromMnnUri: uri=$uri, mimeType=$mimeType, fileName=$fileName, isZip=$isZip")
            
            var zipMnnDirName: String? = null // zip 内 MNN 模型目录名，用于副标题（避免 document:xxx）
            if (isZip) {
                // ZIP 包：先解压到临时目录，然后扫描找到 MNN 模型目录
                dataStore.setDeployStageMessageForMainLite("正在读取所选文件⋯", targetSlot)
                val tempZip = File(context.cacheDir, "draft_import_${System.currentTimeMillis()}.zip")
                val extractDir = File(context.cacheDir, "draft_extract_${System.currentTimeMillis()}")
                if (!extractDir.mkdirs()) {
                    Log.e(TAG, "deployDraftFromMnnUri: failed to create extract dir: ${extractDir.absolutePath}")
                    dataStore.setDeployError("无法创建解压目录", targetSlot)
                    dataStore.setDeployStageMessageForMainLite("受阻：解压目录创建失败", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                val inputStream = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    Log.e(TAG, "deployDraftFromMnnUri: cannot open input stream for uri=$uri")
                    extractDir.deleteRecursively()
                    dataStore.setDeployError("无法读取所选文件", targetSlot)
                    dataStore.setDeployStageMessageForMainLite("受阻：无法读取所选文件", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                var draftTotalSize: Long? = null
                try {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst() && cursor.getColumnIndex(OpenableColumns.SIZE) >= 0) {
                            val size = cursor.getLong(cursor.getColumnIndexOrThrow(OpenableColumns.SIZE))
                            draftTotalSize = if (size <= 0L) null else size
                        }
                    }
                } catch (_: Exception) { /* ignore */ }
                
                val sizeForProgress = draftTotalSize
                inputStream.use { input ->
                    FileOutputStream(tempZip).use { output ->
                        if (sizeForProgress != null && sizeForProgress > 0L) {
                            val buffer = ByteArray(512 * 1024)
                            var copied = 0L
                            var lastP = 5
                            var n: Int
                            while (input.read(buffer).also { n = it } != -1) {
                                output.write(buffer, 0, n)
                                copied += n
                                val p = (5 + (copied * 5) / sizeForProgress).toInt().coerceIn(5, 9)
                                if (p != lastP) { lastP = p; dataStore.setDeployProgressForMainLite(p, targetSlot) }
                            }
                            Log.d(TAG, "deployDraftFromMnnUri: copied $copied bytes to temp zip (with progress)")
                        } else {
                            val bytesCopied = input.copyTo(output)
                            Log.d(TAG, "deployDraftFromMnnUri: copied $bytesCopied bytes to temp zip")
                        }
                    }
                }
                if (!tempZip.exists() || tempZip.length() == 0L) {
                    val errorMsg = "临时 zip 文件创建失败或为空"
                    Log.e(TAG, "deployDraftFromMnnUri: $errorMsg")
                    extractDir.deleteRecursively()
                    dataStore.setDeployError(errorMsg, targetSlot)
                    dataStore.setDeployStageMessageForMainLite("受阻：文件读取失败", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                dataStore.setDeployProgressForMainLite(10, targetSlot)
                
                dataStore.setDeployStageMessageForMainLite("正在解压⋯", targetSlot)
                ZipInputStream(FileInputStream(tempZip)).use { zip ->
                    var entry = zip.nextEntry
                    var entryCount = 0
                    while (entry != null) {
                        val entryFile = File(extractDir, entry.name)
                        // 跳过 __MACOSX 等系统目录
                        if (entry.name.contains("__MACOSX") || entry.name.contains(".DS_Store")) {
                            entry = zip.nextEntry
                            continue
                        }
                        if (entry.isDirectory) {
                            if (!entryFile.mkdirs()) {
                                Log.w(TAG, "deployDraftFromMnnUri: failed to create dir: ${entryFile.absolutePath}")
                            }
                        } else {
                            entryFile.parentFile?.mkdirs()
                            FileOutputStream(entryFile).use { zip.copyTo(it) }
                            entryCount++
                        }
                        entry = zip.nextEntry
                    }
                    Log.d(TAG, "deployDraftFromMnnUri: extracted $entryCount files")
                }
                tempZip.delete()
                dataStore.setDeployProgressForMainLite(30, targetSlot)
                
                dataStore.setDeployStageMessageForMainLite("正在识别 MNN 模型⋯", targetSlot)
                // 扫描解压目录，查找 MNN 模型目录（递归查找）
                val mnnDirs = extractDir.walkTopDown()
                    .filter { it.isDirectory && isMnnModelDirectory(it) }
                    .toList()
                Log.d(TAG, "deployDraftFromMnnUri: found ${mnnDirs.size} MNN model directories")
                
                if (mnnDirs.isEmpty()) {
                    val dirContents = extractDir.listFiles()?.joinToString { it.name } ?: "空"
                    val errorMsg = "未找到有效 MNN 模型目录（需包含 llm.mnn、embedding.mnn 或任何 .mnn 文件）。解压目录内容：$dirContents"
                    Log.e(TAG, "deployDraftFromMnnUri: $errorMsg")
                    extractDir.deleteRecursively()
                    dataStore.setDeployError("未找到有效 MNN 模型目录（需包含 llm.mnn、embedding.mnn 或任何 .mnn 文件）", targetSlot)
                    dataStore.setDeployStageMessageForMainLite("受阻：未找到有效 MNN 模型目录", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                // 使用第一个找到的 MNN 模型目录
                val mnnModelDir = mnnDirs.first()
                zipMnnDirName = mnnModelDir.name
                Log.d(TAG, "deployDraftFromMnnUri: selected MNN model dir: ${mnnModelDir.absolutePath}")
                dataStore.setDeployProgressForMainLite(50, targetSlot)
                
                dataStore.setDeployStageMessageForMainLite("正在复制部署⋯", targetSlot)
                // 将 MNN 模型目录的内容复制到 mainLiteDir
                try {
                    mnnModelDir.listFiles()?.forEach { file ->
                        val targetFile = File(mainLiteDir, file.name)
                        if (file.isDirectory) {
                            file.copyRecursively(targetFile, overwrite = true)
                        } else {
                            file.copyTo(targetFile, overwrite = true)
                        }
                    }
                    Log.d(TAG, "deployDraftFromMnnUri: copied MNN model files to mainLiteDir")
                } catch (e: Exception) {
                    val errorMsg = "复制 MNN 模型文件失败: ${e.message}"
                    Log.e(TAG, "deployDraftFromMnnUri: $errorMsg", e)
                    extractDir.deleteRecursively()
                    mainLiteDir.deleteRecursively()
                    dataStore.setDeployError(errorMsg, targetSlot)
                    dataStore.setDeployStageMessageForMainLite("错误：复制失败", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                // 清理临时解压目录
                extractDir.deleteRecursively()
                dataStore.setDeployProgressForMainLite(70, targetSlot)
            } else {
                // 非 ZIP URI：尝试作为单个文件处理（与主模型/embedding 非 ZIP 流程阶段一致）
                dataStore.setDeployStageMessageForMainLite("正在读取所选文件⋯", targetSlot)
                dataStore.setDeployProgressForMainLite(10, targetSlot)
                
                // 检查文件名，如果是 .mnn 相关文件，直接复制到 draft 目录
                val fileName = uri.lastPathSegment ?: ""
                val isMnnFile = fileName.endsWith(".mnn", ignoreCase = true) || 
                                fileName.endsWith(".mnn.weight", ignoreCase = true) ||
                                fileName.endsWith(".bin", ignoreCase = true) ||
                                fileName.endsWith(".json", ignoreCase = true) ||
                                fileName.endsWith(".txt", ignoreCase = true)
                
                if (!isMnnFile) {
                    val errorMsg = "不支持的文件类型：$fileName。Draft 模型请使用 zip 格式（包含完整的 MNN 模型目录）"
                    Log.w(TAG, "deployDraftFromMnnUri: $errorMsg, uri=$uri")
                    dataStore.setDeployError(errorMsg, targetSlot)
                    dataStore.setDeployStageMessageForMainLite("错误：不支持的文件类型", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                dataStore.setDeployStageMessageForMainLite("正在复制部署⋯", targetSlot)
                dataStore.setDeployProgressForMainLite(30, targetSlot)
                
                Log.d(TAG, "deployDraftFromMnnUri: copying single file: $fileName")
                val inputStream = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    val errorMsg = "无法读取所选文件（URI: $uri）"
                    Log.e(TAG, "deployDraftFromMnnUri: $errorMsg")
                    dataStore.setDeployError(errorMsg, targetSlot)
                    dataStore.setDeployStageMessageForMainLite("受阻：无法读取所选文件", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                val targetFile = File(mainLiteDir, fileName)
                try {
                    inputStream.use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val bytesCopied = input.copyTo(output)
                            Log.d(TAG, "deployDraftFromMnnUri: copied $bytesCopied bytes to ${targetFile.absolutePath}")
                        }
                    }
                } catch (e: Exception) {
                    val errorMsg = "复制文件失败: ${e.message}"
                    Log.e(TAG, "deployDraftFromMnnUri: $errorMsg", e)
                    dataStore.setDeployError(errorMsg, targetSlot)
                    dataStore.setDeployStageMessageForMainLite("错误：复制失败", targetSlot)
                    dataStore.setDeployProgressForMainLite(0, targetSlot)
                    return@withContext false
                }
                
                // 如果只复制了一个文件，检查是否需要复制其他相关文件（如 llm.mnn.weight）
                // 注意：content URI 只能访问单个文件，无法访问目录，所以用户需要选择 zip 包来导入完整模型目录
                if (fileName.endsWith(".mnn", ignoreCase = true) && !fileName.endsWith(".mnn.weight", ignoreCase = true)) {
                    Log.w(TAG, "deployDraftFromMnnUri: copied single .mnn file, but model may require additional files (.mnn.weight, config.json, etc.). Consider using zip format for complete model directory.")
                }
                dataStore.setDeployProgressForMainLite(70, targetSlot)
            }
            
            // 验证是否为有效的 MNN 模型目录
            if (!isMnnModelDirectory(mainLiteDir)) {
                val dirContents = mainLiteDir.listFiles()?.joinToString { it.name } ?: "空"
                val errorMsg = "Draft 目录不是有效的 MNN 模型目录（需包含 llm.mnn 或 llm.mnn.weight 或 config.json），当前内容：$dirContents。请使用 zip 格式导入完整的 MNN 模型目录"
                Log.e(TAG, "deployDraftFromMnnUri: $errorMsg")
                mainLiteDir.deleteRecursively()
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessageForMainLite("错误：模型目录无效", targetSlot)
                dataStore.setDeployProgressForMainLite(0, targetSlot)
                return@withContext false
            }
            
            val oldPath = dataStore.getMainLitePath(targetSlot)
            if (oldPath != null && oldPath != mainLiteDir.absolutePath) {
                File(oldPath).takeIf { it.exists() && it.isDirectory }?.deleteRecursively()
            }
            
            // 副标题显示名：优先使用 zip 内 MNN 目录名，避免 content URI 的 document:xxx；清洗路径前缀（如 primary:Download/）
            val modelName = if (isZip) {
                val raw = fileName.ifEmpty { uriString.substringAfterLast("/").substringBefore("?") }
                    .removeSuffix(".zip").removeSuffix(".ZIP").takeIf { it.isNotBlank() } ?: ""
                val fromUri = raw.substringAfterLast("/").substringAfterLast(":")
                if (fromUri.startsWith("document:") || fromUri.isBlank()) (zipMnnDirName ?: "main_lite") else fromUri
            } else {
                val singleFileName = fileName.ifEmpty { uriString.substringAfterLast("/").substringBefore("?") }
                singleFileName.takeIf { it.isNotBlank() } ?: "main_lite"
            }
            
            dataStore.setMainLitePath(targetSlot, mainLiteDir.absolutePath)
            dataStore.setMainLiteName(targetSlot, modelName)
            dataStore.setDeployProgressForMainLite(70, targetSlot)

            val openClWarmupOk = runOpenClChunkWarmupBestEffortForSummaryImport(
                targetSlot,
                mainLiteDir.absolutePath,
                isMainLite = true,
            )

            dataStore.setMainLiteDeployed(targetSlot, true)
            dataStore.setDeployProgressForMainLite(100, targetSlot)
            if (openClWarmupOk) {
                dataStore.setDeployStageMessageForMainLite("部署完成", targetSlot)
            }
            dataStore.setDeployError(null, targetSlot)
            Log.i(
                TAG,
                "deployDraftFromMnnUri: success, slot=$targetSlot, path=${mainLiteDir.absolutePath}, " +
                    "name=$modelName openClWarmupOk=$openClWarmupOk",
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "deployDraftFromMnnUri: exception, slot=$targetSlot", e)
            false
        }
    }

    /** Draft Lite 已移除（1.4.3.05）；恒为 false。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun deployDraftLiteFromMnnUri(uri: Uri, targetSlot: ModelSlot): Boolean = false

    /** 清除指定槽位的 Main Lite 模型 */
    suspend fun cleanupMainLite(slot: ModelSlot): Boolean = cleanup.cleanupMainLite(slot)

    /** Draft Lite 已移除；恒为 false。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun cleanupDraftLite(slot: ModelSlot): Boolean = false

    /**
     * 从 zip Uri 部署 MNN 模型到指定槽位。
     * 解压 → 扫描 MNN 模型目录（包含 llm.mnn、llm.mnn.weight、config.json 等）→ 先部署新再删旧，进度与错误写回 DataStore。
     */
    suspend fun deployFromZipUri(uri: Uri, targetSlot: ModelSlot = ModelSlot.SUMMARY): Boolean = withContext(Dispatchers.IO) {
        Log.d(TAG, "deployFromZipUri: start, slot=$targetSlot, uri=$uri")
        if (targetSlot == ModelSlot.TTS) {
            val msg = "TTS 模型槽位已移除：端侧播客仅使用 Android 系统 TTS，请在系统设置中配置朗读引擎与语言"
            Log.w(TAG, "deployFromZipUri: $msg")
            dataStore.setDeployError(msg, targetSlot)
            dataStore.setDeployStageMessage("不支持导入 TTS 模型", targetSlot)
            dataStore.setDeployProgress(0, targetSlot)
            return@withContext false
        }

        // 尝试从 ContentResolver 获取真实文件名
        var contentResolverName: String? = null
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME) >= 0) {
                    contentResolverName = cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                }
            }
        } catch (_: Exception) { /* ignore */ }

        // 从 URI 提取压缩包名称（用于模型名称显示）；清洗路径前缀（如 primary:Download/）
        val uriFileName = contentResolverName ?: uri.lastPathSegment ?: ""
        val uriString = uri.toString()
        val zipFileName = uriFileName.ifEmpty { uriString.substringAfterLast("/").substringBefore("?") }
        val modelNameFromZip = (zipFileName.removeSuffix(".zip").removeSuffix(".ZIP").takeIf { it.isNotBlank() } ?: "model").substringAfterLast("/").substringAfterLast(":")
        Log.d(TAG, "deployFromZipUri: extracted model name from zip: $modelNameFromZip")
        
        dataStore.setDeployError(null, targetSlot)
        dataStore.setDeployStageMessage(null, targetSlot)
        dataStore.setDeployProgress(0, targetSlot)
        // 立即显示进度条和阶段，避免从选择文件到「正在解压」之间长时间无反馈
        dataStore.setDeployStageMessage("文件校验中⋯", targetSlot)
        dataStore.setDeployProgress(5, targetSlot)
        
        try {
            val tempZip = File(context.cacheDir, "on_device_llm_import_${System.currentTimeMillis()}.zip")
            Log.d(TAG, "deployFromZipUri: tempZip=$tempZip")
            dataStore.setDeployStageMessage("正在读取所选文件⋯", targetSlot)
            
            val inputStream = context.contentResolver.openInputStream(uri)
            if (inputStream == null) {
                val errorMsg = "无法读取所选文件（URI: $uri）"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("受阻：无法读取所选文件", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            
            // 尝试获取文件大小以在复制时更新进度
            var totalSize: Long? = null
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst() && cursor.getColumnIndex(OpenableColumns.SIZE) >= 0) {
                        val size = cursor.getLong(cursor.getColumnIndexOrThrow(OpenableColumns.SIZE))
                        totalSize = if (size <= 0L) null else size
                    }
                }
            } catch (_: Exception) { /* ignore */ }
            
            val sizeForProgress = totalSize
            inputStream.use { input ->
                FileOutputStream(tempZip).use { output ->
                    if (sizeForProgress != null && sizeForProgress > 0L) {
                        val buffer = ByteArray(512 * 1024) // 512KB
                        var copied = 0L
                        var lastProgress = 5
                        var n: Int
                        while (input.read(buffer).also { n = it } != -1) {
                            output.write(buffer, 0, n)
                            copied += n
                            val p = (5 + (copied * 5) / sizeForProgress).toInt().coerceIn(5, 9)
                            if (p != lastProgress) {
                                lastProgress = p
                                dataStore.setDeployProgress(p, targetSlot)
                            }
                        }
                        Log.d(TAG, "deployFromZipUri: copied $copied bytes to temp zip (with progress)")
                    } else {
                        val bytesCopied = input.copyTo(output)
                        Log.d(TAG, "deployFromZipUri: copied $bytesCopied bytes to temp zip")
                    }
                }
            }
            if (!tempZip.exists() || tempZip.length() == 0L) {
                val errorMsg = "临时 zip 文件创建失败或为空"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("受阻：文件读取失败", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            dataStore.setDeployProgress(10, targetSlot)

            val slotDir = getSlotDirectory(targetSlot)
            if (!slotDir.exists() && !slotDir.mkdirs()) {
                val errorMsg = "无法创建槽位目录: ${slotDir.absolutePath}"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("受阻：目录创建失败", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                tempZip.delete()
                return@withContext false
            }
            val extractDir = File(slotDir, "extract_${System.currentTimeMillis()}")
            if (!extractDir.mkdirs()) {
                val errorMsg = "无法创建解压目录: ${extractDir.absolutePath}"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("受阻：解压目录创建失败", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                tempZip.delete()
                return@withContext false
            }
            Log.d(TAG, "deployFromZipUri: extractDir=$extractDir")
            dataStore.setDeployStageMessage("正在解压⋯", targetSlot)
            var entryCount = 0
            ZipInputStream(FileInputStream(tempZip)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val entryFile = File(extractDir, entry.name)
                    if (entry.isDirectory) {
                        if (!entryFile.mkdirs()) {
                            Log.w(TAG, "deployFromZipUri: failed to create dir: ${entryFile.absolutePath}")
                        }
                    } else {
                        entryFile.parentFile?.mkdirs()
                        FileOutputStream(entryFile).use { zip.copyTo(it) }
                        entryCount++
                    }
                    entry = zip.nextEntry
                }
            }
            Log.d(TAG, "deployFromZipUri: extracted $entryCount files")
            tempZip.delete()
            dataStore.setDeployProgress(30, targetSlot)

            dataStore.setDeployStageMessage("正在识别 MNN 模型⋯", targetSlot)
            // 查找 MNN 模型目录（包含 llm.mnn、embedding.mnn 或任何 .mnn 文件）
            // 先记录所有目录和文件用于调试
            val allDirs = extractDir.walkTopDown().filter { it.isDirectory }.toList()
            Log.d(TAG, "deployFromZipUri: scanning ${allDirs.size} directories for MNN model")
            allDirs.forEach { dir ->
                val files = dir.listFiles()?.map { it.name } ?: emptyList()
                val mnnFiles = files.filter { it.lowercase().endsWith(".mnn") || it.lowercase().endsWith(".mnn.weight") || it.lowercase() == "config.json" }
                Log.d(TAG, "deployFromZipUri: dir=${dir.name} (${dir.absolutePath}), totalFiles=${files.size}, mnnFiles=${mnnFiles.joinToString()}")
            }
            
            val mnnDirs = extractDir.walkTopDown()
                .filter { it.isDirectory && isMnnModelDirectory(it) }
                .toList()
            Log.d(TAG, "deployFromZipUri: found ${mnnDirs.size} MNN model directories")
            mnnDirs.forEach { dir ->
                Log.d(TAG, "deployFromZipUri: MNN model dir: ${dir.absolutePath}")
            }
            
            if (mnnDirs.isEmpty()) {
                val errorMsg = "未找到有效 MNN 模型目录（需包含 llm.mnn、embedding.mnn 或任何 .mnn 文件）。解压目录内容：${extractDir.listFiles()?.joinToString { it.name } ?: "空"}"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                extractDir.deleteRecursively()
                dataStore.setDeployError("未找到有效 MNN 模型目录（需包含 llm.mnn、embedding.mnn 或任何 .mnn 文件）", targetSlot)
                dataStore.setDeployStageMessage("受阻：未找到有效 MNN 模型目录", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            // 选择最合适的模型目录：SUMMARY 优先非 draft/draft_lite 且含 llm.mnn；EMBED 取首个有效目录
            val mnnModelDir = when (targetSlot) {
                ModelSlot.SUMMARY -> {
                    val scored = mnnDirs
                        .map { dir ->
                            val path = dir.absolutePath.replace('\\', '/').lowercase()
                            val hasMain = File(dir, "llm.mnn").exists()
                            val hasConfig = File(dir, "config.json").exists()
                            val inDraft = path.contains("/draft/") || path.endsWith("/draft") ||
                                path.contains("/draft_lite/") || path.endsWith("/draft_lite")
                            val score = (if (hasMain) 100 else 0) +
                                (if (hasConfig) 10 else 0) +
                                (if (!inDraft) 20 else -50) -
                                dir.absolutePath.length / 1000
                            dir to score
                        }
                        .sortedByDescending { it.second }
                    scored.firstOrNull()?.first ?: mnnDirs.first()
                }
                else -> mnnDirs.first()
            }
            Log.d(TAG, "deployFromZipUri: selected MNN model dir: ${mnnModelDir.absolutePath}")
            dataStore.setDeployProgress(50, targetSlot)

            dataStore.setDeployStageMessage("正在复制部署⋯", targetSlot)
            val oldPath = dataStore.getModelPath(targetSlot)
            val deployedDir = File(slotDir, "model_${System.currentTimeMillis()}")
            if (!deployedDir.mkdirs()) {
                val errorMsg = "无法创建部署目录: ${deployedDir.absolutePath}"
                Log.e(TAG, "deployFromZipUri: $errorMsg")
                extractDir.deleteRecursively()
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("受阻：部署目录创建失败", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            Log.d(TAG, "deployFromZipUri: deploying to ${deployedDir.absolutePath}")
            // 复制整个 MNN 模型目录
            try {
                mnnModelDir.copyRecursively(deployedDir, overwrite = true)
            } catch (e: Exception) {
                val errorMsg = "复制模型文件失败: ${e.message}"
                Log.e(TAG, "deployFromZipUri: $errorMsg", e)
                deployedDir.deleteRecursively()
                extractDir.deleteRecursively()
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("错误：复制失败", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            // 存储模型目录路径（或主模型文件路径）
            val mainModelFile = findMnnModelFile(deployedDir, targetSlot)
            if (mainModelFile == null) {
                val errorMsg = when (targetSlot) {
                    ModelSlot.EMBED -> "部署目录中未找到 embedding.mnn / llm.mnn 文件"
                    else -> "部署目录中未找到 llm.mnn 文件"
                }
                Log.e(TAG, "deployFromZipUri: $errorMsg, deployedDir contents: ${deployedDir.listFiles()?.joinToString { it.name } ?: "空"}")
                deployedDir.deleteRecursively()
                extractDir.deleteRecursively()
                dataStore.setDeployError(errorMsg, targetSlot)
                dataStore.setDeployStageMessage("错误：模型文件缺失", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
            }
            val modelPath = mainModelFile.absolutePath
            Log.d(TAG, "deployFromZipUri: modelPath=$modelPath")
            // 副标题显示名：content URI 常返回 document:xxx 或纯数字 ID，优先使用 zip 内 MNN 模型目录名
            val zipNameLooksLikeDocId = modelNameFromZip.startsWith("document:") ||
                modelNameFromZip.all { it.isDigit() } ||
                modelNameFromZip.isBlank() ||
                modelNameFromZip.length <= 3
            val displayName = if (zipNameLooksLikeDocId) mnnModelDir.name else modelNameFromZip
            dataStore.setModelPath(targetSlot, modelPath)
            dataStore.setModelName(targetSlot, displayName)
            val modelSize = deployedDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            Log.d(TAG, "deployFromZipUri: modelSize=$modelSize bytes, modelName=$displayName")
            dataStore.setModelSize(targetSlot, modelSize)
            dataStore.setDeployProgress(70, targetSlot)

            if (oldPath != null && oldPath != modelPath) {
                val cleanupTarget = resolveManagedModelCleanupTarget(oldPath, slotDir)
                if (cleanupTarget != null && cleanupTarget.exists()) {
                    cleanupTarget.deleteRecursively()
                } else {
                    val oldFile = File(oldPath)
                    if (oldFile.exists()) {
                        if (oldFile.isDirectory) oldFile.deleteRecursively() else oldFile.delete()
                    }
                }
            }
            extractDir.deleteRecursively()

            val openClWarmupOk = runOpenClChunkWarmupBestEffortForSummaryImport(
                targetSlot,
                modelPath,
                isMainLite = false,
            )

            dataStore.setDeployed(targetSlot, true)
            dataStore.setDeployedAt(targetSlot, System.currentTimeMillis())
            dataStore.setDeployProgress(100, targetSlot)
            dataStore.setDeployError(null, targetSlot)
            if (openClWarmupOk) {
                dataStore.setDeployStageMessage("部署完成", targetSlot)
            }
            // 失败时 stage 已写软提示，仍视为部署成功
            Log.i(
                TAG,
                "deployFromZipUri: success, slot=$targetSlot, path=$modelPath openClWarmupOk=$openClWarmupOk",
            )
            true
        } catch (e: Exception) {
            val msg = e.message ?: "部署失败"
            Log.e(TAG, "deployFromZipUri: exception, slot=$targetSlot", e)
            dataStore.setDeployError("$msg (${e.javaClass.simpleName})", targetSlot)
            dataStore.setDeployStageMessage("错误：$msg", targetSlot)
            dataStore.setDeployProgress(0, targetSlot)
            false
        }
    }

    /**
     * 从 MNN 模型目录或 zip Uri 直接部署到指定槽位。
     * 支持 zip 包（解压后识别 MNN 目录）或直接选择目录（通过 DocumentFile API）。
     */
    suspend fun deployFromMnnUri(uri: Uri, targetSlot: ModelSlot): Boolean = withContext(Dispatchers.IO) {
        if (targetSlot == ModelSlot.TTS) {
            val msg = "TTS 模型槽位已移除：端侧播客仅使用 Android 系统 TTS"
            dataStore.setDeployError(msg, targetSlot)
            dataStore.setDeployStageMessage("不支持导入 TTS 模型", targetSlot)
            dataStore.setDeployProgress(0, targetSlot)
            return@withContext false
        }
        // 检测是否为 zip 文件：优先检查 MIME type，其次检查文件名和 URI
        val mimeType = try {
            context.contentResolver.getType(uri) ?: ""
        } catch (e: Exception) {
            Log.w(TAG, "deployFromMnnUri: failed to get MIME type for $uri", e)
            ""
        }
        val fileName = uri.lastPathSegment ?: ""
        val uriString = uri.toString()
        val isZip = mimeType.contains("zip", ignoreCase = true) || 
                   mimeType.contains("application/x-zip", ignoreCase = true) ||
                   mimeType.contains("application/zip", ignoreCase = true) ||
                   fileName.endsWith(".zip", ignoreCase = true) ||
                   uriString.endsWith(".zip", ignoreCase = true) ||
                   uriString.contains(".zip", ignoreCase = true)
        
        Log.d(TAG, "deployFromMnnUri: uri=$uri, mimeType=$mimeType, fileName=$fileName, isZip=$isZip")
        
        // 如果是 zip 文件，使用 deployFromZipUri
        if (isZip) {
            return@withContext deployFromZipUri(uri, targetSlot)
        }
        
        // 非 ZIP：与 Draft 非 ZIP 流程阶段一致（文件校验中 → 正在读取所选文件 → 正在复制部署）
        dataStore.setDeployError(null, targetSlot)
        dataStore.setDeployStageMessage("文件校验中⋯", targetSlot)
        dataStore.setDeployProgress(5, targetSlot)
        dataStore.setDeployStageMessage("正在读取所选文件⋯", targetSlot)
        dataStore.setDeployProgress(10, targetSlot)
        try {
            val slotDir = getSlotDirectory(targetSlot)
            val deployedDir = File(slotDir, "model_${System.currentTimeMillis()}")
            deployedDir.mkdirs()
            
            // 注意：Android content URI 通常不支持直接访问目录
            // 实际实现可能需要使用 DocumentFile API 或要求用户选择 zip 包
            // 这里简化处理，假设可以通过某种方式复制目录内容
            dataStore.setDeployStageMessage("正在复制部署⋯", targetSlot)
            dataStore.setDeployProgress(30, targetSlot)

            // TODO: 实现目录复制逻辑（可能需要 DocumentFile API）
            // 暂时返回 false，要求用户使用 zip 格式
            dataStore.setDeployError("请使用 zip 格式导入 MNN 模型目录", targetSlot)
                dataStore.setDeployProgress(0, targetSlot)
                return@withContext false
        } catch (e: Exception) {
            val msg = e.message ?: "部署失败"
            dataStore.setDeployError(msg, targetSlot)
            dataStore.setDeployStageMessage("错误：$msg", targetSlot)
            dataStore.setDeployProgress(0, targetSlot)
            false
        }
    }

    /**
     * 仅删除当前槽位的 **Main 模型** 部署目录（通常为 `model_时间戳/`），不删除同槽位下的
     * `draft/`、`draft_lite/` 等子目录，并 [OnDeviceLlmDataStore.clearMainModelState]。
     * 删除后应配合 [com.xmankevin.lightspot.data.llm.LlmTaskRouter.clearMmapCacheForSlot] 清除该槽位 mmap，避免残留权重映射。
     *
     * 若需清空整个槽位（含 Draft），请使用 [cleanupSlotModel]（当前仅用于全量清理等场景）。
     */
    suspend fun cleanupMainModelOnly(slot: ModelSlot): Boolean = cleanup.cleanupMainModelOnly(slot)

    /** 清理指定槽位下全部模型文件（Main + Draft + Draft Lite 等），并 [OnDeviceLlmDataStore.clearSlot]。 */
    suspend fun cleanupSlotModel(slot: ModelSlot): Boolean = cleanup.cleanupSlotModel(slot)

    /** 兼容：清理全部已部署模型 */
    suspend fun cleanupDeployedModel(): Boolean = cleanup.cleanupDeployedModel()

    /** 删除已导入的端侧模型文件、临时导入产物与 mmap 脏数据，但保留模型选择等业务设置。 */
    suspend fun cleanupDeploymentArtifactsAndState(): Boolean = cleanup.cleanupDeploymentArtifactsAndState()
}
