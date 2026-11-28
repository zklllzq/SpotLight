package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import com.xmankevin.lightspot.data.json.stream.encode
import android.util.Log
import java.io.File
import java.io.Writer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

internal object ConfigExportImageFill {
    /**
     * 确保配置涉及图片已落盘（[imageCacheDataStore] 或 [exportStagingDir]），不在内存中构建 imageCacheData Map。
     * 导出请用 [exportToDownloads] 或 [streamImageCacheDataToJson] 流式写出；勿依赖 [toJson] 内嵌 image_cache_data。
     *
     * @param exportStagingDir 无 DataStore 时的导出暂存目录（与 DataStore 单条文件格式一致）
     * @return config（[ExportedConfig.imageCacheData] 保持 null）
     */
    suspend fun collectAndFillImageCacheData(
        config: ExportedConfig,
        imageCacheDataStore: ImageCacheDataStore? = null,
        exportStagingDir: File? = null,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
    ): ExportedConfig = withContext(Dispatchers.IO) {
        require(imageCacheDataStore != null || exportStagingDir != null) {
            "collectAndFillImageCacheData requires imageCacheDataStore or exportStagingDir"
        }
        val urlList = ConfigExportImages.allImageUrlsFromConfig(config)
        val total = urlList.size
        val doneCounter = java.util.concurrent.atomic.AtomicInteger(0)
        val needDownload = mutableListOf<String>()
        for (url in urlList) {
            val alreadyCached = when {
                imageCacheDataStore != null -> imageCacheDataStore.exists(url)
                exportStagingDir != null -> exportStagingCacheFile(exportStagingDir, url) != null
                else -> false
            }
            if (alreadyCached) {
                val done = doneCounter.incrementAndGet()
                onProgress?.invoke(done, total)
            } else {
                needDownload.add(url)
            }
        }
        if (needDownload.isNotEmpty()) {
            val semaphore = Semaphore(DOWNLOAD_CONCURRENCY)
            coroutineScope {
                needDownload.map { url ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            when {
                                imageCacheDataStore != null ->
                                    ConfigExportImages.downloadAndCacheToImageStore(url, imageCacheDataStore)
                                exportStagingDir != null ->
                                    ConfigExportImages.downloadAndStageExportImage(exportStagingDir, url)
                                else -> false
                            }
                        }
                        val done = doneCounter.incrementAndGet()
                        onProgress?.invoke(done, total)
                    }
                }.forEach { it.await() }
            }
        }
        config.copy(imageCacheData = null)
    }

    /**
     * 将 image_cache_data 流式写入 JSON（从 DataStore 或导出暂存目录读取，不构建全量 Map）。
     * [downloadMissingUrls] 为 true 时从网络下载 DataStore 未命中的 URL 并流式写入（供 [writeExportToStream] 使用）。
     */
    suspend fun streamImageCacheDataToJson(
        config: ExportedConfig,
        jsonWriter: JsonStreamWriteEngine,
        writer: Writer,
        imageCacheDataStore: ImageCacheDataStore? = null,
        exportStagingDir: File? = null,
        onStageProgress: (suspend (ConfigExportStage, Int) -> Unit)? = null,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        downloadMissingUrls: Boolean = false,
    ) {
        require(imageCacheDataStore != null || exportStagingDir != null) {
            "streamImageCacheDataToJson requires imageCacheDataStore or exportStagingDir"
        }
        if (downloadMissingUrls) {
            require(imageCacheDataStore != null) {
                "downloadMissingUrls requires imageCacheDataStore"
            }
        }
        val urlList = ConfigExportImages.allImageUrlsFromConfig(config)
        val imageTotal = urlList.size.coerceAtLeast(1)
        var imageDone = 0

        onStageProgress?.invoke(ConfigExportStage.EXPORT_IMAGES, 20)

        jsonWriter.name("image_cache_data")
        jsonWriter.beginObject()

        if (downloadMissingUrls) {
            val store = imageCacheDataStore!!
            val localUrls = mutableListOf<String>()
            val needDownload = mutableListOf<String>()
            for (url in urlList) {
                if (store.exists(url)) localUrls.add(url) else needDownload.add(url)
            }
            for (url in localUrls) {
                try {
                    writeCachedImageUrlToJson(jsonWriter, writer, store, url)
                } catch (_: Exception) {
                }
                imageDone++
                reportImageCacheExportProgress(onStageProgress, onProgress, imageDone, imageTotal)
            }
            if (needDownload.isNotEmpty()) {
                coroutineScope {
                    val channel = Channel<Pair<String, File>>(capacity = DOWNLOAD_CHANNEL_BUFFER)
                    val semaphore = Semaphore(DOWNLOAD_CONCURRENCY)
                    launch(Dispatchers.IO) {
                        try {
                            val jobs = needDownload.map { url ->
                                async(Dispatchers.IO) {
                                    semaphore.withPermit {
                                        downloadUrlToTempFile(imageHttpClient, url)?.let { temp ->
                                            channel.send(url to temp)
                                        }
                                    }
                                }
                            }
                            jobs.forEach { it.await() }
                        } catch (e: Exception) {
                            Log.e(TAG_EXPORT, "导出时图片下载失败", e)
                            throw e
                        } finally {
                            channel.close()
                        }
                    }
                    for ((url, tempFile) in channel) {
                        try {
                            jsonWriter.name(url)
                            writeJsonObjectStringValueFromBinaryFile(jsonWriter, writer, tempFile)
                        } finally {
                            tempFile.delete()
                        }
                        imageDone++
                        reportImageCacheExportProgress(onStageProgress, onProgress, imageDone, imageTotal)
                    }
                }
            }
        } else {
            for (url in urlList) {
                try {
                    when {
                        imageCacheDataStore != null -> {
                            writeCachedImageUrlToJson(jsonWriter, writer, imageCacheDataStore, url)
                        }
                        exportStagingDir != null -> {
                            val staged = exportStagingCacheFile(exportStagingDir, url)
                            if (staged != null) {
                                jsonWriter.name(url)
                                writeJsonObjectStringValueFromExportStagingFile(jsonWriter, writer, staged)
                            }
                        }
                    }
                } catch (_: Exception) {
                }
                imageDone++
                reportImageCacheExportProgress(onStageProgress, onProgress, imageDone, imageTotal)
            }
        }

        jsonWriter.endObject()
    }

    suspend fun writeCachedImageUrlToJson(
        jsonWriter: JsonStreamWriteEngine,
        writer: Writer,
        imageCacheDataStore: ImageCacheDataStore,
        url: String,
    ) {
        val cacheFile = imageCacheDataStore.getCacheFile(url)
        if (cacheFile != null) {
            jsonWriter.name(url)
            writeJsonObjectStringValueFromExportStagingFile(jsonWriter, writer, cacheFile)
        }
    }

    suspend fun reportImageCacheExportProgress(
        onStageProgress: (suspend (ConfigExportStage, Int) -> Unit)?,
        onProgress: (suspend (Int, Int) -> Unit)?,
        done: Int,
        total: Int,
    ) {
        val totalSafe = total.coerceAtLeast(1)
        val percent = 20 + ((done * 50) / totalSafe)
        onStageProgress?.invoke(ConfigExportStage.EXPORT_IMAGES, percent.coerceIn(20, 70))
        onProgress?.invoke(done, total)
    }
}
