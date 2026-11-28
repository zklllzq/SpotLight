package com.xmankevin.lightspot.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Android 16+ Live Updates（Promoted Ongoing）：状态栏 chip / 锁屏与通知栏置顶封装。
 * 仅在 Builder 上声明提升特征；是否真正提升由系统 `canPostPromotedNotifications` 与 OEM 决定。
 */
internal object InferenceLiveUpdateNotification {

    /** Live Update 视觉刷新下限：避免锁屏 SystemUI 跟着每条 phase 重绘，和 OpenCL 推理抢 GPU/CPU。 */
    const val VisualMinIntervalMs = 1000L

    /** ColorOS 偶发要再 startForeground 才稳进度条；不得每次 notify 都打。 */
    const val StartForegroundRefreshMs = 3000L

    private val ProgressInText = Regex("""(\d+)\s*/\s*(\d+)""")

    /** 与 [com.xmankevin.lightspot.ui.theme.LightSpotTheme] primary 一致；禁止 setColorized。 */
    const val ThemePrimaryLight = 0xFF165DFF.toInt()
    const val ThemePrimaryDark = 0xFF337EFF.toInt()

    data class ResolvedProgress(
        val indeterminate: Boolean,
        val max: Int,
        val value: Int,
    )

    data class LiveUpdateCopy(
        val title: String,
        val text: String,
        val chip: String,
    )

    fun parseProgress(message: String): Pair<Int, Int>? {
        val match = ProgressInText.find(message) ?: return null
        val value = match.groupValues[1].toIntOrNull() ?: return null
        val max = match.groupValues[2].toIntOrNull() ?: return null
        if (max <= 0) return null
        return value.coerceIn(0, max) to max
    }

    /**
     * 有总量时一律走确定进度（调用方误传 indeterminate 也不丢条）。
     * 无数字时才 indeterminate。
     */
    fun resolveProgress(
        indeterminateProgress: Boolean,
        progressMax: Int,
        progressValue: Int,
        message: String,
    ): ResolvedProgress {
        if (progressMax > 0) {
            return ResolvedProgress(
                indeterminate = false,
                max = progressMax,
                value = progressValue.coerceIn(0, progressMax),
            )
        }
        val parsed = parseProgress(message)
        if (parsed != null) {
            return ResolvedProgress(indeterminate = false, max = parsed.second, value = parsed.first)
        }
        return ResolvedProgress(indeterminate = true, max = 0, value = 0)
    }

    /** 状态栏 chip 与推理任务卡片同一套阶段描述，不另编短词。 */
    fun chipTextFor(phase: String?): String = phase?.trim().orEmpty()

    fun composeCopy(
        fallbackMessage: String,
        taskType: String?,
        phase: String?,
        backendLabel: String,
        subjectTitle: String?,
        progress: ResolvedProgress,
    ): LiveUpdateCopy {
        val type = taskType?.trim().orEmpty()
        val title = when {
            type.isNotEmpty() -> type
            fallbackMessage.contains("预向量") || fallbackMessage.contains("向量化") -> "预向量化"
            else -> "推理任务"
        }
        val backendShort = shortBackendLabel(backendLabel)
        val titleWithBackend = if (backendShort.isNotEmpty()) "$title · $backendShort" else title
        val phaseText = phase?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackMessage.trim().takeIf { it.isNotEmpty() && it != title }
        val progressText = if (!progress.indeterminate && progress.max > 0) {
            "${progress.value}/${progress.max}"
        } else {
            null
        }
        val subject = subjectTitle?.trim()?.takeIf { it.isNotEmpty() && it != title }?.let {
            if (it.length > 24) it.take(23) + "…" else it
        }
        val baseParts = listOfNotNull(phaseText, subject)
            .distinct()
            .filter { it != title && it != titleWithBackend }
        val alreadyHasProgress = baseParts.any { part ->
            ProgressInText.containsMatchIn(part) ||
                (progressText != null && part.contains(progressText))
        }
        val parts = if (alreadyHasProgress) {
            baseParts
        } else {
            baseParts + listOfNotNull(progressText)
        }
        val text = parts.joinToString(" · ").ifBlank { fallbackMessage.ifBlank { title } }
        val chip = chipTextFor(phaseText).ifBlank { chipTextFor(fallbackMessage) }.ifBlank { title }
        return LiveUpdateCopy(title = titleWithBackend, text = text, chip = chip)
    }

    /** 后端短标签，对齐推理任务列表卡片（端云协同须先于「云端」判定）。 */
    fun shortBackendLabel(backendLabel: String): String {
        val b = backendLabel.trim()
        if (b.isEmpty()) return ""
        return when {
            b.contains("云端+端侧") || b.contains("端侧+云端") -> "端云协同"
            b.contains("OpenCL") || b.contains("opencl") -> "OpenCL"
            b.contains("CPU") || b.contains("cpu") -> "CPU"
            b.contains("云端") || b.contains("Cloud") || b.contains("cloud") -> "云端"
            b.contains("端侧") -> "端侧"
            else -> b.take(8)
        }
    }

    fun applyPromotedOngoing(
        builder: NotificationCompat.Builder,
        chipText: String,
    ): NotificationCompat.Builder {
        return builder
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chipText)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
    }

    @Volatile
    private var cachedAppIcon: Bitmap? = null

    fun applicationIconBitmap(context: Context): Bitmap? {
        cachedAppIcon?.let { return it }
        return try {
            val drawable = context.packageManager.getApplicationIcon(context.applicationInfo)
            val bitmap = renderDrawableToBitmap(drawable)
            cachedAppIcon = bitmap
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    fun renderDrawableToBitmap(drawable: Drawable, sizePx: Int = 192): Bitmap {
        if (drawable is BitmapDrawable) {
            val src = drawable.bitmap
            if (src != null && src.width > 0 && src.height > 0) return src
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }

    fun applyAppIdentity(
        builder: NotificationCompat.Builder,
        context: Context,
    ): NotificationCompat.Builder {
        val appIcon = applicationIconBitmap(context)
        if (appIcon != null) {
            builder.setSmallIcon(IconCompat.createWithBitmap(appIcon))
            builder.setLargeIcon(appIcon)
        }
        builder.setColor(themePrimaryColor(context))
        return builder
    }

    fun decorate(
        builder: NotificationCompat.Builder,
        context: Context,
        message: String,
        indeterminateProgress: Boolean,
        progressMax: Int,
        progressValue: Int,
        backendLabel: String,
        taskType: String? = null,
        subjectTitle: String? = null,
        phase: String? = null,
    ): NotificationCompat.Builder {
        val progress = resolveProgress(
            indeterminateProgress = indeterminateProgress,
            progressMax = progressMax,
            progressValue = progressValue,
            message = message,
        )
        val copy = composeCopy(
            fallbackMessage = message,
            taskType = taskType,
            phase = phase,
            backendLabel = backendLabel,
            subjectTitle = subjectTitle,
            progress = progress,
        )
        applyAppIdentity(builder, context)
        applyPromotedOngoing(builder, copy.chip)
        builder.setContentTitle(copy.title)
        builder.setContentText(copy.text)
        return builder
    }

    fun themePrimaryColor(context: Context): Int {
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return themePrimaryArgb(night)
    }

    fun themePrimaryArgb(night: Boolean): Int =
        if (night) {
            ThemePrimaryDark
        } else {
            ThemePrimaryLight
        }

    /** 距上次过账不足 [minIntervalMs] 则推迟；从未过账立即发。 */
    fun nextCoalesceDelayMs(nowElapsed: Long, lastPostedElapsed: Long, minIntervalMs: Long): Long {
        if (lastPostedElapsed <= 0L) return 0L
        val elapsed = nowElapsed - lastPostedElapsed
        return if (elapsed >= minIntervalMs) 0L else (minIntervalMs - elapsed).coerceAtLeast(0L)
    }

    fun shouldRefreshStartForeground(nowElapsed: Long, lastFgElapsed: Long, refreshMs: Long): Boolean =
        lastFgElapsed <= 0L || nowElapsed - lastFgElapsed >= refreshMs
}
