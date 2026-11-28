package com.xmankevin.lightspot.data.llm.engine

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** App 内端侧模型根目录名：`files/on_device_llm_models/`。 */
internal const val ON_DEVICE_MODELS_DIR_NAME = "on_device_llm_models"

private val ON_DEVICE_TEMP_ARTIFACT_PREFIXES = listOf(
    "on_device_llm_import_",
    "draft_import_",
    "draft_extract_",
    "draft_lite_import_",
    "draft_lite_extract_",
)

internal fun resolveManagedModelCleanupTarget(storedPath: String?, slotDir: File): File? {
    if (storedPath.isNullOrBlank()) return null
    val target = File(storedPath)
    val candidate = if (target.isDirectory) target else target.parentFile ?: return null
    val candidateName = candidate.name
    val protected = candidateName == "draft" || candidateName == "draft_lite" ||
        candidateName.startsWith("extract_")
    if (protected) return null
    return if (candidate.parentFile?.absolutePath == slotDir.absolutePath) candidate else null
}

internal fun clearOnDeviceDeploymentArtifacts(filesDir: File, cacheDir: File): Int {
    var removedCount = 0
    fun deleteArtifact(target: File) {
        if (!target.exists()) return
        val removed = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (removed) removedCount++
    }

    deleteArtifact(File(filesDir, ON_DEVICE_MODELS_DIR_NAME))
    deleteArtifact(File(filesDir, "mnn_data/mmap"))
    cacheDir.listFiles()
        ?.filter { file -> ON_DEVICE_TEMP_ARTIFACT_PREFIXES.any { prefix -> file.name.startsWith(prefix) } }
        .orEmpty()
        .forEach(::deleteArtifact)
    return removedCount
}

/**
 * 端侧模型部署产物清理：Main 模型目录 / Main Lite / 整槽位 / 全部模型 / 导入临时产物与 mmap 脏数据。
 * 由 [com.xmankevin.lightspot.data.llm.OnDeviceLlmManager] 持有并转发；[slotDirectory] 与 Manager 共用同一目录解析。
 */
internal class OnDeviceModelCleanup(
    private val context: Context,
    private val dataStore: OnDeviceLlmDataStore,
    private val slotDirectory: (ModelSlot) -> File,
) {
    /** 清除指定槽位的 Main Lite 模型 */
    suspend fun cleanupMainLite(slot: ModelSlot): Boolean = withContext(Dispatchers.IO) {
        if (slot == ModelSlot.EMBED) return@withContext false
        try {
            dataStore.getMainLitePath(slot)?.let { path ->
                File(path).takeIf { it.exists() }?.delete()
            }
            val mainLiteDir = File(slotDirectory(slot), "main_lite")
            if (mainLiteDir.exists()) mainLiteDir.deleteRecursively()
            dataStore.setMainLitePath(slot, null)
            dataStore.setMainLiteName(slot, null)
            dataStore.setMainLiteDeployed(slot, false)
            true
        } catch (_: Exception) {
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
    suspend fun cleanupMainModelOnly(slot: ModelSlot): Boolean = withContext(Dispatchers.IO) {
        try {
            val modelPathStr = dataStore.getModelPath(slot) ?: run {
                dataStore.clearMainModelState(slot)
                return@withContext true
            }
            val mainFile = File(modelPathStr)
            val slotDir = File(File(context.filesDir, ON_DEVICE_MODELS_DIR_NAME), slot.prefix).apply {
                if (!exists()) mkdirs()
            }

            if (!mainFile.exists()) {
                dataStore.clearMainModelState(slot)
                Log.i(TAG, "cleanupMainModelOnly: path missing, cleared prefs only slot=$slot")
                return@withContext true
            }

            val deployDir = if (mainFile.isDirectory) mainFile else mainFile.parentFile ?: run {
                Log.w(TAG, "cleanupMainModelOnly: no parent for $modelPathStr")
                return@withContext false
            }

            // 遗留：llm.mnn 等直接在槽位根目录（与 draft/ 并列）
            if (deployDir.canonicalPath == slotDir.canonicalPath) {
                deleteLegacyMainFilesAtSlotRoot(slotDir, mainFile)
                dataStore.clearMainModelState(slot)
                Log.i(TAG, "cleanupMainModelOnly: legacy root layout cleared for slot=$slot")
                return@withContext true
            }

            if (deployDir.parentFile?.canonicalPath != slotDir.canonicalPath) {
                Log.w(TAG, "cleanupMainModelOnly: deploy dir not direct child of slot: ${deployDir.absolutePath}")
                return@withContext false
            }

            if (isProtectedMainSlotSubdir(deployDir.name)) {
                Log.w(TAG, "cleanupMainModelOnly: refused protected dir name=${deployDir.name}")
                return@withContext false
            }

            deployDir.deleteRecursively()
            dataStore.clearMainModelState(slot)
            Log.i(TAG, "cleanupMainModelOnly: removed ${deployDir.absolutePath} slot=$slot")
            true
        } catch (e: Exception) {
            Log.e(TAG, "cleanupMainModelOnly: failed slot=$slot", e)
            false
        }
    }

    private fun isProtectedMainSlotSubdir(name: String): Boolean {
        if (name == "draft" || name == "draft_lite") return true
        if (name.startsWith("extract_")) return true
        return false
    }

    /** 遗留布局：主模型文件在槽位根目录时，只删根目录下的模型文件，不递归删子目录（保留 draft 等）。 */
    private fun deleteLegacyMainFilesAtSlotRoot(slotDir: File, mainFile: File) {
        if (!slotDir.isDirectory) return
        if (mainFile.exists() && mainFile.parentFile?.canonicalPath == slotDir.canonicalPath) {
            mainFile.delete()
        }
        slotDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                val n = f.name.lowercase()
                if (n.endsWith(".mnn") || n.endsWith(".mnn.weight") || n == "config.json") {
                    f.delete()
                }
            }
        }
    }

    /** 清理指定槽位下全部模型文件（Main + Draft + Draft Lite 等），并 [OnDeviceLlmDataStore.clearSlot]。 */
    suspend fun cleanupSlotModel(slot: ModelSlot): Boolean = withContext(Dispatchers.IO) {
        try {
            val modelPath = dataStore.getModelPath(slot)
            if (modelPath != null) {
                File(modelPath).takeIf { it.exists() }?.delete()
            }
            val slotDir = File(File(context.filesDir, ON_DEVICE_MODELS_DIR_NAME), slot.prefix)
            if (slotDir.exists()) slotDir.deleteRecursively()
            dataStore.clearSlot(slot)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 兼容：清理全部已部署模型 */
    suspend fun cleanupDeployedModel(): Boolean = withContext(Dispatchers.IO) {
        try {
            for (slot in ModelSlot.entries) {
                cleanupSlotModel(slot)
            }
            val modelsDir = File(context.filesDir, ON_DEVICE_MODELS_DIR_NAME)
            if (modelsDir.exists()) modelsDir.deleteRecursively()
            dataStore.clear()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 删除已导入的端侧模型文件、临时导入产物与 mmap 脏数据，但保留模型选择等业务设置。 */
    suspend fun cleanupDeploymentArtifactsAndState(): Boolean = withContext(Dispatchers.IO) {
        try {
            clearOnDeviceDeploymentArtifacts(context.filesDir, context.cacheDir)
            dataStore.clearAllDeploymentState()
            true
        } catch (e: Exception) {
            Log.e(TAG, "cleanupDeploymentArtifactsAndState: failed", e)
            false
        }
    }

    private companion object {
        /** 与 Manager 同源 TAG，保持既有日志检索方式不变。 */
        const val TAG = "OnDeviceLlmManager"
    }
}
