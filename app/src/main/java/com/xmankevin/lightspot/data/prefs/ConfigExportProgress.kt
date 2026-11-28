package com.xmankevin.lightspot.data.prefs

import android.util.Log

/** 个人配置导出阶段（弹窗文案与前台通知共用）。 */
enum class ConfigExportStage(val label: String) {
    PREPARE("读取本地数据"),
    PACK_AUDIO("打包播客音频"),
    EXPORT_IMAGES("导出图片缓存"),
    WRITE_FILE("写入配置文件"),
    EXPORT_MEDIA("导出文章媒体"),
    FINISH("完成导出"),
}

/** 与导入共用节流间隔。 */
internal const val CONFIG_EXPORT_PROGRESS_THROTTLE_MS = CONFIG_IMPORT_PROGRESS_THROTTLE_MS

internal class ConfigExportProgressReporter(
    private val onProgress: (suspend (ConfigExportStage, Int) -> Unit)?,
) {
    private var lastReported = 0
    private var lastStage = ConfigExportStage.PREPARE
    private var lastEmitMs = 0L
    private var lastLoggedStage = ConfigExportStage.PREPARE
    private var lastLoggedPercent = -1

    suspend fun report(stage: ConfigExportStage, percent: Int) {
        val p = maxOf(percent.coerceIn(0, 100), lastReported)
        val stageChanged = stage != lastStage
        val advanced = p > lastReported
        if (!advanced && !stageChanged) return

        val now = System.currentTimeMillis()
        val percentJump = p - lastReported >= 2
        val shouldEmit = stageChanged ||
            p >= 80 ||
            percentJump ||
            now - lastEmitMs >= CONFIG_EXPORT_PROGRESS_THROTTLE_MS

        if (advanced) lastReported = p
        if (stageChanged) lastStage = stage

        if (!shouldEmit) return

        lastEmitMs = now
        onProgress?.invoke(stage, p)
        logProgressIfNeeded(stage, p)
    }

    private fun logProgressIfNeeded(stage: ConfigExportStage, percent: Int) {
        val loggable = runCatching { Log.isLoggable(TAG_EXPORT, Log.DEBUG) }.getOrDefault(false)
        if (!loggable) return
        val stageChanged = stage != lastLoggedStage
        val percentJump = percent - lastLoggedPercent >= 5
        if (!stageChanged && !percentJump && percent < 80) return
        Log.d(TAG_EXPORT, "export progress: ${stage.name} $percent%")
        lastLoggedStage = stage
        lastLoggedPercent = percent
    }
}

internal suspend fun mapExportItemProgressToPercent(
    reporter: ConfigExportProgressReporter?,
    stage: ConfigExportStage,
    itemDone: Int,
    itemTotal: Int,
    percentStart: Int,
    percentEnd: Int,
) {
    if (reporter == null || itemTotal <= 0) return
    val span = percentEnd - percentStart
    val p = percentStart + (span * itemDone / itemTotal)
    reporter.report(stage, p)
}
