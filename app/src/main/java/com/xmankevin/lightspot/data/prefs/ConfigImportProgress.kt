package com.xmankevin.lightspot.data.prefs

import android.util.Log
import kotlinx.coroutines.yield

/** 个人配置导入阶段（弹窗文案与前台通知共用）。 */
enum class ConfigImportStage(val label: String) {
    DECOMPRESS("解压配置包"),
    PARSE("解析配置"),
    APPLY("写入本地数据"),
    CONVERT("转换数据库"),
    FINISH("完成导入"),
}

/** 进度 UI / 通知更新节流间隔。 */
internal const val CONFIG_IMPORT_PROGRESS_THROTTLE_MS = 200L

/**
 * 流式导入进度：按阶段 + 百分比上报；解析/落盘阶段用渐近曲线避免长时间停在固定百分比。
 */
internal class ConfigImportProgressReporter(
    private val onProgress: (suspend (ConfigImportStage, Int) -> Unit)?,
) {
    private var lastReported = 0
    private var lastStage = ConfigImportStage.PARSE
    private var lastEmitMs = 0L
    private var parseStepCount = 0
    private var applyStepCount = 0
    private var lastLoggedStage = ConfigImportStage.PARSE
    private var lastLoggedPercent = -1

    suspend fun report(stage: ConfigImportStage, percent: Int) {
        val p = maxOf(percent.coerceIn(0, 100), lastReported)
        val stageChanged = stage != lastStage
        val advanced = p > lastReported
        if (!advanced && !stageChanged) return

        val now = System.currentTimeMillis()
        val percentJump = p - lastReported >= 2
        val shouldEmit = stageChanged ||
            p >= 80 ||
            percentJump ||
            now - lastEmitMs >= CONFIG_IMPORT_PROGRESS_THROTTLE_MS

        if (advanced) lastReported = p
        if (stageChanged) lastStage = stage

        if (!shouldEmit) return

        lastEmitMs = now
        onProgress?.invoke(stage, p)
        logProgressIfNeeded(stage, p)
    }

    private fun logProgressIfNeeded(stage: ConfigImportStage, percent: Int) {
        val loggable = runCatching { Log.isLoggable(TAG_EXPORT, Log.DEBUG) }.getOrDefault(false)
        if (!loggable) return
        val stageChanged = stage != lastLoggedStage
        val percentJump = percent - lastLoggedPercent >= 5
        if (!stageChanged && !percentJump && percent < 80) return
        Log.d(TAG_EXPORT, "import progress: ${stage.name} $percent%")
        lastLoggedStage = stage
        lastLoggedPercent = percent
    }

    suspend fun tickParsing() {
        if (onProgress == null) return
        parseStepCount++
        val target = 15 + (55.0 * (1.0 - 1.0 / (1.0 + parseStepCount / 40.0))).toInt()
        report(ConfigImportStage.PARSE, target.coerceAtMost(70))
    }

    suspend fun coStep() {
        tickParsing()
        yield()
    }

    suspend fun tickApply() {
        if (onProgress == null) return
        applyStepCount++
        val target = 71 + (18.0 * (1.0 - 1.0 / (1.0 + applyStepCount / 20.0))).toInt()
        report(ConfigImportStage.APPLY, target.coerceAtMost(89))
        yield()
    }

    companion object {
        /** 升级引擎 0–100 → 导入弹窗转换段 90–99；100% 仅在清理完成后由 FINISH 上报。 */
        fun convertPercent(enginePercent: Int): Int =
            90 + (enginePercent.coerceIn(0, 100) * 9 / 100)
    }
}
