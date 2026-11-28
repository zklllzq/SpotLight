package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.util.time.resolveSummaryContentDateYmd
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val YMD_PATTERN = Regex("""^\d{4}-\d{2}-\d{2}$""")

/** yyyy-MM-dd → yyyy年M月d日 */
fun formatAbsoluteChineseCalendarDateFromYmd(ymd: String?): String? {
    val trimmed = ymd?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(trimmed)
    }.getOrNull() ?: return null
    val cal = Calendar.getInstance().apply { time = parsed }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    return "${year}年${month}月${day}日"
}

/** 本地 epoch → `yyyy年M月d日 HH:mm`（展示层再经 DisplayCopy 加年月日空格）。 */
fun formatAbsoluteChineseCalendarDateTimeFromEpochMs(epochMs: Long): String? {
    if (epochMs <= 0L) return null
    val ymd = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochMs))
    val datePart = formatAbsoluteChineseCalendarDateFromYmd(ymd) ?: return null
    val timePart = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
    return "$datePart $timePart"
}

/**
 * 每日播客推理任务副标题：`资讯来源 yyyy年M月d日`（基于 [dailyDateYmd] 对应资讯日，非相对「今天/昨天」）。
 */
fun formatDailyPodcastSourceSubtitle(dailyDateYmd: String?): String? {
    val datePart = formatAbsoluteChineseCalendarDateFromYmd(dailyDateYmd) ?: return null
    return "资讯来源 $datePart"
}

/** 播客卡片/全屏标题：`每日播客 · 资讯来源 yyyy年M月d日`（与推理任务列表副标题同源）。 */
fun dailyPodcastDisplayTitle(dailyDateYmd: String?): String {
    val sourceSubtitle = formatDailyPodcastSourceSubtitle(dailyDateYmd)
    return if (sourceSubtitle != null) "每日播客 · $sourceSubtitle" else "每日播客"
}

/** 每日播客入库时统一 [PodcastEntry.title]（新建、重试、生成编排入口均可调用）。 */
fun PodcastEntry.withDailyPodcastStoredTitle(): PodcastEntry =
    if (type == PodcastType.DAILY) copy(title = dailyPodcastDisplayTitle(dailyDate)) else this

/** 每日简报摘要卡底栏：资讯来源 yyyy年M月d日（与每日播客标题日期同源）。 */
fun dailySummarySourceDateSubtitle(dateLabel: String?, generatedAt: Long?): String? {
    val ymd = resolveSummaryContentDateYmd(dateLabel, generatedAt) ?: return null
    return formatDailyPodcastSourceSubtitle(ymd)
}

/** 7 天档案 / 收藏摘要底栏：截止至 yyyy年M月d日（绝对日历日，与每日简报日期格式一致）。 */
fun summaryCutoffDateSubtitle(dateLabel: String?, generatedAt: Long?): String? {
    val stripped = dateLabel
        ?.replace(Regex("^截止至[：:]?\\s*"), "")
        ?.trim()
        ?.takeIf { it.isNotBlank() && it != "收藏" }
    val ymd = resolveSummaryContentDateYmd(stripped, generatedAt)
        ?: generatedAt?.takeIf { it > 0L }?.let {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(it))
        }
        ?: return null
    val datePart = formatAbsoluteChineseCalendarDateFromYmd(ymd) ?: return null
    return "截止至 $datePart"
}

/** 播客任务入队/历史记录用关联标题（每日播客为资讯来源日期，避免副标题重复「每日播客」）。 */
fun inferenceArticleTitleForPodcast(entry: PodcastEntry): String? = when (entry.type) {
    PodcastType.DAILY -> formatDailyPodcastSourceSubtitle(entry.dailyDate)
        ?: entry.dailyDate?.takeIf { it.isNotBlank() }
        ?: entry.title.takeIf { it.isNotBlank() }
    PodcastType.ARTICLE -> entry.articleTitle?.takeIf { it.isNotBlank() }
        ?: entry.title.takeIf { it.isNotBlank() }
    PodcastType.TOPIC -> entry.topicQuery?.takeIf { it.isNotBlank() }
        ?: entry.title.takeIf { it.isNotBlank() }
}

/**
 * 推理任务列表卡片副标题。
 * @param displayTitle 文章类任务经翻译/原标题偏好解析后的展示标题
 * @param podcastDailyDate 播客 entry 的 dailyDate（yyyy-MM-dd），用于旧历史「每日播客」文案回退
 */
fun inferenceTaskListCardSubtitle(
    taskType: String,
    articleTitle: String?,
    displayTitle: String? = null,
    podcastDailyDate: String? = null,
): String {
    when {
        taskType == "AI 搜索" && !articleTitle.isNullOrBlank() -> return "搜索词：$articleTitle"
        taskType == "每日播客" -> {
            formatDailyPodcastSourceSubtitle(podcastDailyDate)?.let { return it }
            articleTitle?.trim()?.takeIf { it.startsWith("资讯来源") }?.let { return it }
            articleTitle?.trim()?.takeIf { YMD_PATTERN.matches(it) }?.let { ymd ->
                formatDailyPodcastSourceSubtitle(ymd)?.let { return it }
            }
            if (!articleTitle.isNullOrBlank() && articleTitle != "每日播客") return articleTitle
            return ""
        }
    }
    return displayTitle?.takeIf { it.isNotBlank() }
        ?: articleTitle?.takeIf { it.isNotBlank() }
        ?: ""
}
