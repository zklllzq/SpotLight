package com.xmankevin.lightspot.data.prefs

import android.content.Context
import com.xmankevin.lightspot.data.prefs.core.ConfigImportResult
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope

internal object ConfigExportImportGraph {
    @Volatile
    var runtime: ConfigExportImportRuntime? = null

    fun require(): ConfigExportImportRuntime =
        checkNotNull(runtime) { "ConfigExportImportGraph 尚未装配" }
}

/**
 * 个人配置导入/导出运行时：三组按领域的 store 只在 Graph 装配一次。
 * 调用方订本口，禁止再按店枚举总容器字段。
 * [appScope] 由 core/graph 装配，供导入/导出任务在设置子页销毁后继续跑。
 */
class ConfigExportImportRuntime internal constructor(
    val appScope: CoroutineScope,
    internal val content: ConfigImportContentStores,
    internal val ai: ConfigImportAiStores,
    internal val podcast: ConfigImportPodcastStores,
    internal val usageDuration: com.xmankevin.lightspot.data.usage.AppUsageDurationRuntime? = null,
) {
    internal fun streamDependencies(
        context: Context,
        onProgress: (suspend (ConfigImportStage, Int) -> Unit)?,
    ) = ConfigImportStreamDependencies(
        context = context,
        content = content,
        ai = ai,
        podcast = podcast,
        usageDuration = usageDuration,
        onProgress = onProgress,
    )

    suspend fun importFromStream(
        context: Context,
        input: InputStream,
        onProgress: (suspend (ConfigImportStage, Int) -> Unit)? = null,
    ): ConfigImportResult = ConfigExportImport.importFromStream(
        context = context,
        input = input,
        runtime = this,
        onProgress = onProgress,
    )

    suspend fun readFromDataStores(): ExportedConfig =
        ConfigExportImport.readFromDataStores(this)

    suspend fun exportToDownloads(
        context: Context,
        config: ExportedConfig,
        onProgress: (suspend (ConfigExportStage, Int) -> Unit)? = null,
    ): String? = ConfigExportImport.exportToDownloads(
        context,
        config,
        content.imageCacheDataStore,
        content.feedRepository,
        onProgress = onProgress,
    )

    suspend fun backfillCoverImages() =
        ConfigExportImport.backfillCoverImagesForFavorites(
            content.feedRepository,
            content.imageCacheDataStore,
            content.favoritesDataStore,
        )
}
