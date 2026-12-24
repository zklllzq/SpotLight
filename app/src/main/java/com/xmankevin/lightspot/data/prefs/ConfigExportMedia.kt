package com.xmankevin.lightspot.data.prefs

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import com.xmankevin.lightspot.data.json.stream.encode
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.FeedRepository
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

internal object ConfigExportMedia {
    /**
     * 导出为 ZIP：`podcasts/` 下为原始音频（不 Base64），[ZIP_CONFIG_ENTRY] 为 JSON（与纯 JSON 导出字段一致，但不含 podcast_audio_b64）。
     */
    suspend fun exportZipToDownloads(
        context: Context,
        config: ExportedConfig,
        imageCacheDataStore: ImageCacheDataStore,
        feedRepository: FeedRepository,
        progressReporter: ConfigExportProgressReporter?,
        outputStream: OutputStream,
    ) {
        val urlList = ConfigExportImages.allImageUrlsFromConfig(config)
        val podCount = ConfigExportImages.countExportablePodcastAudioFiles(context, config.favoritePodcasts)
        val combinedTotal = urlList.size + podCount
        var podDone = 0
        ZipOutputStream(BufferedOutputStream(outputStream, 64 * 1024)).use { zos ->
            val podcastList = config.favoritePodcasts ?: emptyList()
            for (p in podcastList) {
                val path = p.audioFilePath ?: continue
                if (p.status != PodcastStatus.SUCCESS) continue
                val f = File(context.filesDir, path)
                if (!f.isFile || f.length() == 0L) continue
                try {
                    zos.putNextEntry(ZipEntry(path))
                    BufferedInputStream(FileInputStream(f), COPY_BUFFER_SIZE).use { ins ->
                        ins.copyTo(zos, COPY_BUFFER_SIZE)
                    }
                    zos.closeEntry()
                    podDone++
                    mapExportItemProgressToPercent(
                        progressReporter,
                        ConfigExportStage.PACK_AUDIO,
                        podDone,
                        podCount.coerceAtLeast(1),
                        15,
                        25,
                    )
                    yield()
                } catch (e: Exception) {
                    Log.w(TAG_EXPORT, "exportZip: 跳过播客音频 id=${p.id}", e)
                }
            }
            zos.putNextEntry(ZipEntry(ZIP_CONFIG_ENTRY))
            val shield = CloseShieldOutputStream(zos)
            writeExportToStream(
                context = context,
                config = config,
                outputStream = shield,
                imageCacheDataStore = imageCacheDataStore,
                feedRepository = feedRepository,
                progressReporter = progressReporter,
                skipPodcastAudioB64 = true,
            )
            zos.closeEntry()
        }
    }

    /**
     * 导出到 Downloads，返回文件名；失败返回 null。
     * @param onProgress 阶段 + 百分比（0～100）
     */
    suspend fun exportToDownloads(
        context: Context,
        config: ExportedConfig,
        imageCacheDataStore: ImageCacheDataStore,
        feedRepository: FeedRepository,
        onProgress: (suspend (ConfigExportStage, Int) -> Unit)? = null,
    ): String? = withContext(Dispatchers.IO) {
        val progressReporter = ConfigExportProgressReporter(onProgress)
        val dateStr = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val podCount = ConfigExportImages.countExportablePodcastAudioFiles(context, config.favoritePodcasts)
        val useZip = podCount > 0
        val fileName = if (useZip) "SpotLight-$dateStr.zip" else "SpotLight-$dateStr.json"
        val mime = if (useZip) "application/zip" else "application/json"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    val opened = context.contentResolver.openOutputStream(uri)
                    if (opened != null) {
                        opened.use { out ->
                            if (useZip) {
                                exportZipToDownloads(
                                    context,
                                    config,
                                    imageCacheDataStore,
                                    feedRepository,
                                    progressReporter,
                                    out,
                                )
                            } else {
                                writeExportToStream(
                                    context,
                                    config,
                                    out,
                                    imageCacheDataStore,
                                    feedRepository,
                                    progressReporter,
                                )
                            }
                        }
                        return@withContext fileName
                    }
                    Log.w(TAG_EXPORT, "exportToDownloads: openOutputStream null for uri=$uri, fallback to app dir")
                } else {
                    Log.w(TAG_EXPORT, "exportToDownloads: MediaStore.insert returned null, fallback to app dir")
                }
                val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val fallbackFile = File(fallbackDir, fileName)
                FileOutputStream(fallbackFile).use { out ->
                    if (useZip) {
                        exportZipToDownloads(context, config, imageCacheDataStore, feedRepository, progressReporter, out)
                    } else {
                        writeExportToStream(context, config, out, imageCacheDataStore, feedRepository, progressReporter)
                    }
                }
                return@withContext fileName
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    if (useZip) {
                        exportZipToDownloads(context, config, imageCacheDataStore, feedRepository, progressReporter, out)
                    } else {
                        writeExportToStream(context, config, out, imageCacheDataStore, feedRepository, progressReporter)
                    }
                }
                return@withContext fileName
            }
        } catch (e: Exception) {
            Log.e(TAG_EXPORT, "exportToDownloads failed", e)
            return@withContext null
        }
    }

    /**
     * 流式写出导出 JSON。
     * image_cache_data 阶段：先从 [ImageCacheDataStore] 本地文件读取（毫秒级），
     * 未命中的 URL 通过 OkHttp 并发下载（[DOWNLOAD_CONCURRENCY] 路），
     * 下载结果经 [Channel] 串行写入 [JsonStreamWriteEngine]，内存中同时驻留的 Base64 不超过
     * [DOWNLOAD_CONCURRENCY] + [DOWNLOAD_CHANNEL_BUFFER] 条，避免 OOM。
     */
    /**
     * @param skipPodcastAudioB64 为 true 时不写入 [ExportedConfig.podcast_audio_b64]（ZIP 包内已含 `podcasts/` 原始文件时使用）。
     */
    @Suppress("DEPRECATION")
    suspend fun writeExportToStream(
        context: Context,
        config: ExportedConfig,
        outputStream: OutputStream,
        imageCacheDataStore: ImageCacheDataStore,
        feedRepository: FeedRepository,
        progressReporter: ConfigExportProgressReporter? = null,
        skipPodcastAudioB64: Boolean = false,
    ) {
        BufferedOutputStream(outputStream, 64 * 1024).use { buffered ->
            OutputStreamWriter(buffered, Charsets.UTF_8).use { writer ->
                val jsonWriter = JsonStreamWriteEngine(writer)
                jsonWriter.beginObject()
                jsonWriter.name("version").value(config.version.toLong())
                jsonWriter.name("schema_version").value(config.schemaVersion.toLong())
                jsonWriter.name("favorite_links")
                jsonWriter.encode(JsonPreferenceStore.serializerOf<List<String>>(), config.favoriteLinks)
                jsonWriter.name("favorite_articles")
                jsonWriter.encode(JsonPreferenceStore.serializerOf<List<ExportedFavoriteArticle>>(), config.favoriteArticles ?: emptyList())
                jsonWriter.name("rss_sources")
                jsonWriter.encode(JsonPreferenceStore.serializerOf<List<RssSourceEntry>>(), config.rssSources)
                jsonWriter.name("deepseek_api_key").value(config.deepseekApiKey)
                config.showOriginalByLink?.let { map ->
                    jsonWriter.name("show_original_by_link")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, Boolean>>(), map)
                }

                val podcastAudioCount =
                    if (skipPodcastAudioB64) 0 else ConfigExportImages.countExportablePodcastAudioFiles(context, config.favoritePodcasts)

                ConfigExportImport.streamImageCacheDataToJson(
                    config = config,
                    jsonWriter = jsonWriter,
                    writer = writer,
                    imageCacheDataStore = imageCacheDataStore,
                    onStageProgress = progressReporter?.let { reporter ->
                        { stage, percent -> reporter.report(stage, percent) }
                    },
                    downloadMissingUrls = true,
                )
                progressReporter?.report(ConfigExportStage.WRITE_FILE, 72)
                config.favoriteAutoSummaries?.let { map ->
                    jsonWriter.name("favorite_auto_summaries")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedFavoriteAutoSummary>>(), map)
                }
                config.articleInsights?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("article_insights")
                    jsonWriter.beginObject()
                    for ((link, insight) in map) {
                        jsonWriter.name(link)
                        jsonWriter.encode(ArticleInsight.serializer(), insight)
                    }
                    jsonWriter.endObject()
                }
                config.searchHistory?.let { list ->
                    jsonWriter.name("search_history")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<ExportedSearchHistoryEntry>>(), list)
                }
                config.tagToTopic?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("tag_to_topic")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, String>>(), map)
                }
                config.customTopics?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("custom_topics")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<String>>(), list)
                }
                config.hiddenTags?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("hidden_tags")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<String>>(), list)
                }
                config.tagRenameAliases?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("tag_rename_aliases")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, String>>(), map)
                }
                config.llmSettings?.let { llm ->
                    jsonWriter.name("llm_settings")
                    jsonWriter.encode(ExportedLlmSettings.serializer(), llm)
                }
                config.vectorStoreDim?.let { dim ->
                    jsonWriter.name("vector_store_dim").value(dim.toLong())
                }
                config.vectorStoreEntries?.takeIf { it.isNotEmpty() }?.let { entries ->
                    jsonWriter.name("vector_store_entries")
                    jsonWriter.beginObject()
                    for ((link, vecList) in entries) {
                        jsonWriter.name(link)
                        val sanitized = vecList.map { f -> if (f.isFinite()) f else 0f }
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<List<Float>>(), sanitized)
                    }
                    jsonWriter.endObject()
                }
                config.vectorizedLinks?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("vectorized_links")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<String>>(), list)
                }
                config.enhancedLinks?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("enhanced_links")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<String>>(), list)
                }
                config.podcastSettings?.let { ps ->
                    jsonWriter.name("podcast_settings")
                    jsonWriter.encode(ExportedPodcastSettings.serializer(), ps)
                }
                config.modelChoicePodcast?.let { jsonWriter.name("model_choice_podcast").value(it) }
                config.modelChoicePodcastTts?.let { jsonWriter.name("model_choice_podcast_tts").value(it) }
                config.volcEngineApiKey?.takeIf { it.isNotBlank() }?.let { jsonWriter.name("volc_engine_api_key").value(it) }
                config.volcEngineAppId?.takeIf { it.isNotBlank() }?.let { jsonWriter.name("volc_engine_app_id").value(it) }
                config.volcEngineAccessKey?.takeIf { it.isNotBlank() }?.let { jsonWriter.name("volc_engine_access_key").value(it) }
                config.volcEngineInstanceId?.takeIf { it.isNotBlank() }?.let { jsonWriter.name("volc_engine_instance_id").value(it) }
                config.favoritePodcasts?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("favorite_podcasts")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<PodcastEntry>>(), list)
                }
                if (!skipPodcastAudioB64) {
                    val podcastList = config.favoritePodcasts ?: emptyList()
                    var podAudioWritten = 0
                    val podAudioTotal = podcastAudioCount.coerceAtLeast(1)
                    for (p in podcastList) {
                        val path = p.audioFilePath ?: continue
                        if (p.status != PodcastStatus.SUCCESS) continue
                        val f = File(context.filesDir, path)
                        if (!f.isFile || f.length() == 0L) continue
                        if (podAudioWritten == 0) {
                            jsonWriter.name("podcast_audio_b64")
                            jsonWriter.beginObject()
                        }
                        try {
                            jsonWriter.name(p.id)
                            writeJsonObjectStringValueFromBinaryFile(jsonWriter, writer, f)
                            podAudioWritten++
                            mapExportItemProgressToPercent(
                                progressReporter,
                                ConfigExportStage.WRITE_FILE,
                                podAudioWritten,
                                podAudioTotal,
                                72,
                                80,
                            )
                        } catch (e: Exception) {
                            Log.w(TAG_EXPORT, "podcast audio export skip id=${p.id}", e)
                        }
                    }
                    if (podAudioWritten > 0) {
                        jsonWriter.endObject()
                    }
                }
                jsonWriter.name("article_auto_cache_mode").value(
                    config.articleAutoCacheMode ?: ArticleAutoCacheMode.OFF.name
                )
                // 1.4.5.09.Fix 新增导出项（纯加法）
                config.readLater?.let { rl ->
                    jsonWriter.name("read_later")
                    jsonWriter.encode(ExportedReadLater.serializer(), rl)
                }
                config.notInterested?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("not_interested")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, Long>>(), map)
                }
                config.notInterestedEntries?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("not_interested_entries")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedNotInterestedEntry>>(), map)
                }
                config.notInterestedFeedSnapshots?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("not_interested_feed_snapshots")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, FeedItem>>(), map)
                }
                config.notInterestedVectorStoreDim?.let { dim ->
                    jsonWriter.name("not_interested_vector_store_dim").value(dim.toLong())
                }
                config.notInterestedVectorStoreEntries?.takeIf { it.isNotEmpty() }?.let { entries ->
                    jsonWriter.name("not_interested_vector_store_entries")
                    jsonWriter.beginObject()
                    for ((link, vecList) in entries) {
                        jsonWriter.name(link)
                        val sanitized = vecList.map { f -> if (f.isFinite()) f else 0f }
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<List<Float>>(), sanitized)
                    }
                    jsonWriter.endObject()
                }
                config.inboxTriage?.let { triage ->
                    jsonWriter.name("inbox_triage")
                    jsonWriter.encode(ExportedInboxTriage.serializer(), triage)
                }
                config.aiUserProfile?.let { profile ->
                    jsonWriter.name("ai_user_profile")
                    jsonWriter.encode(ExportedAiUserProfile.serializer(), profile)
                }
                config.aiProfileRefreshSettings?.let { settings ->
                    jsonWriter.name("ai_profile_refresh_settings")
                    jsonWriter.encode(ExportedAiProfileRefreshSettings.serializer(), settings)
                }
                config.inferenceTaskHistory?.takeIf { it.isNotEmpty() }?.let { list ->
                    jsonWriter.name("inference_task_history")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<List<InferenceTaskRecord>>(), list)
                }
                config.readLinks?.takeIf { it.isNotEmpty() }?.let { map ->
                    jsonWriter.name("read_links")
                    jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, Long>>(), map)
                }
                if (config.favoriteLinks.isNotEmpty()) {
                    progressReporter?.report(ConfigExportStage.EXPORT_MEDIA, 76)
                    writeFavoriteMediaCachesToJson(
                        feedRepository = feedRepository,
                        favoriteLinks = config.favoriteLinks,
                        jsonWriter = jsonWriter,
                        writer = writer,
                        httpClient = imageHttpClient,
                    )
                } else {
                    config.favoriteArticleBlockCache?.takeIf { it.isNotEmpty() }?.let { map ->
                        jsonWriter.name("favorite_article_block_cache")
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedArticleBlockCacheEntry>>(), map)
                    }
                    config.favoriteSvgSidecarData?.takeIf { it.isNotEmpty() }?.let { map ->
                        jsonWriter.name("favorite_svg_sidecar_data")
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, String>>(), map)
                    }
                    config.svgRasterCacheData?.takeIf { it.isNotEmpty() }?.let { map ->
                        jsonWriter.name("svg_raster_cache_data")
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, String>>(), map)
                    }
                    config.favoriteVideoCoverCache?.takeIf { it.isNotEmpty() }?.let { map ->
                        jsonWriter.name("favorite_video_cover_cache")
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, ExportedVideoCoverCacheEntry>>(), map)
                    }
                    config.videoCoverImageCacheData?.takeIf { it.isNotEmpty() }?.let { map ->
                        jsonWriter.name("video_cover_image_cache_data")
                        jsonWriter.encode(JsonPreferenceStore.serializerOf<Map<String, String>>(), map)
                    }
                }
                progressReporter?.report(ConfigExportStage.WRITE_FILE, 95)
                jsonWriter.endObject()
                jsonWriter.flush()
                progressReporter?.report(ConfigExportStage.FINISH, 100)
            }
        }
    }

}
