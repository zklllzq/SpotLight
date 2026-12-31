package com.xmankevin.lightspot.util.time
import com.xmankevin.lightspot.data.model.FeedItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 将毫秒时间戳格式化为 RSS 常用日期串，供 [com.xmankevin.lightspot.data.model.FeedItem.pubDate] 使用 */
fun epochMillisToRfc822PubDate(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date(millis))
}

// 卡片/排序热路径。Android ICU 的 SimpleDateFormat / DateTimeFormatter / Pattern
// 都会把 `12:05 +0800` 解成东二区墙钟 → 北京 18:05。只用拆词 + GMT Calendar，禁止再回退 ICU。
private val GMT: TimeZone = TimeZone.getTimeZone("GMT")
private val MONTH_ABBR_TO_CALENDAR: Map<String, Int> = mapOf(
    "jan" to Calendar.JANUARY, "feb" to Calendar.FEBRUARY, "mar" to Calendar.MARCH,
    "apr" to Calendar.APRIL, "may" to Calendar.MAY, "jun" to Calendar.JUNE,
    "jul" to Calendar.JULY, "aug" to Calendar.AUGUST, "sep" to Calendar.SEPTEMBER,
    "oct" to Calendar.OCTOBER, "nov" to Calendar.NOVEMBER, "dec" to Calendar.DECEMBER,
)

/**
 * 同一 pubDate 串在排序、分组、清理、候选筛选里会被反复解析，冷启动时每条要解十几次。
 * 只缓存与本机时区无关的结果；不带时区的 ISO 按本机墙钟解析，时区一变结果就变，每次现算。
 */
private const val PUB_DATE_PARSE_CACHE_MAX = 8_192
private val pubDateParseCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

fun parsePubDateForLabel(s: String): Long {
    if (s.isBlank()) return 0L
    pubDateParseCache[s]?.let { return it }
    val trimmed = stripPubDateNoise(s)
    if (trimmed.isEmpty()) return rememberPubDate(s, 0L)
    if (trimmed.length in 10..13 && trimmed.all { it in '0'..'9' }) {
        val v = trimmed.toLongOrNull() ?: return rememberPubDate(s, 0L)
        val ms = if (trimmed.length <= 10) v * 1000L else v
        return rememberPubDate(s, if (ms > 0L) ms else 0L)
    }
    parseRfc822WallClockAndOffset(trimmed)?.let { return rememberPubDate(s, it) }
    parseIsoLike(trimmed)?.let { ms ->
        return if (isoIsLocalWallClock(trimmed)) ms else rememberPubDate(s, ms)
    }
    return rememberPubDate(s, 0L)
}

private fun rememberPubDate(raw: String, ms: Long): Long {
    if (pubDateParseCache.size >= PUB_DATE_PARSE_CACHE_MAX) pubDateParseCache.clear()
    pubDateParseCache[raw] = ms
    return ms
}

/** 与 [parseIsoLike] 同口径：只有日期，或时分秒（含小数秒）后面什么都没有，即按本机墙钟解析。 */
private fun isoIsLocalWallClock(text: String): Boolean {
    if (text.length == 10) return true
    var i = 19
    if (i < text.length && text[i] == '.') {
        i++
        while (i < text.length && text[i] in '0'..'9') i++
    }
    return i >= text.length
}

private fun stripPubDateNoise(raw: String): String {
    var s = raw.trim()
    val open = s.lastIndexOf('(')
    if (open > 0 && s.endsWith(')')) {
        s = s.substring(0, open).trim()
    }
    val upper = s.uppercase(Locale.US)
    return when {
        upper.endsWith(" UTC") -> s.substring(0, s.length - 4).trimEnd() + " GMT"
        upper.endsWith(" UT") -> s.substring(0, s.length - 3).trimEnd() + " GMT"
        else -> s
    }
}

private fun parseRfc822WallClockAndOffset(text: String): Long? {
    val tokens = splitPubDateTokens(text)
    if (tokens.size < 4) return null
    val offsetMs = offsetTokenToMillis(tokens.last()) ?: return null
    val hms = splitHms(tokens[tokens.size - 2]) ?: return null
    val dateToks = tokens.subList(0, tokens.size - 2)
    if (dateToks.size < 3) return null
    val year = dateToks.last().toIntOrNull() ?: return null
    val month = MONTH_ABBR_TO_CALENDAR[dateToks[dateToks.lastIndex - 1].lowercase(Locale.US)]
        ?: return null
    val day = dateToks[dateToks.lastIndex - 2].toIntOrNull() ?: return null
    val ms = wallClockAsGmtMillis(year, month, day, hms[0], hms[1], hms[2]) - offsetMs
    return if (ms > 0L) ms else null
}

private fun parseIsoLike(text: String): Long? {
    if (text.length < 10 || text[4] != '-' || text[7] != '-') return null
    val year = text.substring(0, 4).toIntOrNull() ?: return null
    val month = (text.substring(5, 7).toIntOrNull() ?: return null) - 1
    val day = text.substring(8, 10).toIntOrNull() ?: return null
    if (month !in Calendar.JANUARY..Calendar.DECEMBER) return null
    if (text.length == 10) {
        return localWallMillis(year, month, day, 0, 0, 0)
    }
    val sep = text[10]
    if (sep != 'T' && sep != ' ') return null
    if (text.length < 19 || text[13] != ':' || text[16] != ':') return null
    val hour = text.substring(11, 13).toIntOrNull() ?: return null
    val minute = text.substring(14, 16).toIntOrNull() ?: return null
    val second = text.substring(17, 19).toIntOrNull() ?: return null
    var rest = text.substring(19)
    if (rest.startsWith('.')) {
        var i = 1
        while (i < rest.length && rest[i] in '0'..'9') i++
        rest = rest.substring(i)
    }
    if (rest.isEmpty()) {
        return localWallMillis(year, month, day, hour, minute, second)
    }
    val offsetMs = when {
        rest == "Z" || rest == "z" -> 0L
        rest.startsWith('+') || rest.startsWith('-') -> offsetTokenToMillis(rest) ?: return null
        else -> return null
    }
    val ms = wallClockAsGmtMillis(year, month, day, hour, minute, second) - offsetMs
    return if (ms > 0L) ms else null
}

private fun splitPubDateTokens(text: String): List<String> {
    val out = ArrayList<String>(8)
    val cur = StringBuilder()
    fun flush() {
        if (cur.isNotEmpty()) {
            out.add(cur.toString())
            cur.clear()
        }
    }
    for (ch in text) {
        if (ch == ',' || ch.isWhitespace()) flush() else cur.append(ch)
    }
    flush()
    return out
}

private fun splitHms(text: String): IntArray? {
    val out = IntArray(3)
    var part = 0
    var n = 0
    var saw = false
    for (ch in text) {
        when {
            ch == ':' -> {
                if (!saw || part >= 2) return null
                out[part] = n
                part++
                n = 0
                saw = false
            }
            ch in '0'..'9' -> {
                n = n * 10 + (ch - '0')
                saw = true
            }
            else -> return null
        }
    }
    if (!saw) return null
    out[part] = n
    return out
}

private fun offsetTokenToMillis(raw: String): Long? {
    val upper = raw.uppercase(Locale.US)
    if (upper == "GMT" || upper == "UTC" || upper == "UT" || upper == "Z") return 0L
    if (raw.isEmpty()) return null
    val sign = when (raw[0]) {
        '+' -> 1
        '-' -> -1
        else -> return null
    }
    val digits = buildString {
        for (ch in raw.substring(1)) {
            if (ch in '0'..'9') append(ch)
        }
    }
    if (digits.length != 4 && digits.length != 2) return null
    val hours = digits.substring(0, 2).toInt()
    val minutes = if (digits.length == 4) digits.substring(2, 4).toInt() else 0
    return sign * (hours * 3_600_000L + minutes * 60_000L)
}

private fun wallClockAsGmtMillis(
    year: Int,
    month0: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int,
): Long {
    val cal = Calendar.getInstance(GMT, Locale.US)
    cal.set(year, month0, day, hour, minute, second)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun localWallMillis(
    year: Int,
    month0: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int,
): Long {
    val cal = Calendar.getInstance()
    cal.set(year, month0, day, hour, minute, second)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis.takeIf { it > 0L } ?: 0L
}

/** 早于该时间戳的解析结果视为异常（如误解析到 1970 年），回退到 [anchorNowMs]，避免 36氪 等源被 24h 窗口整批排除。 */
private const val PUB_DATE_PARSE_SANITY_MIN_MS = 946684800000L // 2000-01-01 UTC 附近

/**
 * 预向量化、AI 分流候选等场景：解析失败时回退到 [anchorNowMs]（默认实时「现在」），避免因格式不支持而排除条目（如部分 36氪、RSSHub 等非常规 pubDate）。
 * 解析成功但落在异常远古时间（早于 2000-01-01）时同样回退，避免错误纪元导致条目被误判为超出 24h。
 * AI 分流等传入固定 [anchorNowMs] 时须与窗口判断的「当前时刻」一致，避免回退时间与 [nowMs] 不一致导致误排除。
 */
fun parsePubDateForLabelWithFallback(s: String, anchorNowMs: Long = System.currentTimeMillis()): Long {
    val t = parsePubDateForLabel(s)
    if (t <= 0L) return anchorNowMs
    if (t < PUB_DATE_PARSE_SANITY_MIN_MS) return anchorNowMs
    return t
}

/** 卡片展示用：如 "今天 09:30"、"昨天 14:00"、"2天前 10:00"、"2025-01-28" */
fun formatPubDateDisplay(pubDate: String): String = formatPubDateDisplay(pubDate, System.currentTimeMillis())

internal fun formatPubDateDisplay(pubDate: String, nowMs: Long): String {
    val time = parsePubDateForLabel(pubDate)
    if (time <= 0) return pubDate.take(19).replace("T", " ")
    val cal = Calendar.getInstance().apply { timeInMillis = time }
    val label = getDateLabelFromEpoch(time, nowMs)
    val timeStr = String.format(
        Locale.US,
        "%02d:%02d",
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE),
    )
    return when {
        label in listOf("今天", "昨天") -> "$label $timeStr"
        label.endsWith("天前") -> "$label $timeStr"
        else -> label
    }
}

fun getDateLabel(pubDate: String): String {
    val time = parsePubDateForLabel(pubDate)
    if (time <= 0) return ""
    return getDateLabelFromEpoch(time)
}

/** 根据时间戳（ms）返回与 [getDateLabel] 一致的日期组标签：今天、昨天、N天前、yyyy-MM-dd */
fun getDateLabelFromEpoch(epochMs: Long): String = getDateLabelFromEpoch(epochMs, System.currentTimeMillis())

/** 跨年（含今年之后）一律显示日期，不显示「昨天 / N 天前」。 */
internal fun getDateLabelFromEpoch(epochMs: Long, nowMs: Long): String {
    if (epochMs <= 0L) return ""
    val bounds = dayLabelBounds(nowMs)
    if (epochMs >= bounds.yearStartMs && epochMs < bounds.dayStartsMs[0]) {
        for (i in 1 until bounds.dayStartsMs.size) {
            if (epochMs >= bounds.dayStartsMs[i]) {
                return when (i) {
                    1 -> "今天"
                    2 -> "昨天"
                    else -> "${i - 1} 天前"
                }
            }
        }
    }
    val fmt = ymdDateFormat.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    fmt.timeZone = bounds.zone
    return fmt.format(Date(epochMs))
}

/** [dayStartsMs]：0 = 明天 0 点，1 = 今天 0 点，2 = 昨天 0 点 … 7 = 6 天前 0 点。 */
private data class DayLabelBounds(val zone: TimeZone, val yearStartMs: Long, val dayStartsMs: LongArray)

@Volatile
private var cachedDayLabelBounds: DayLabelBounds? = null

private fun dayLabelBounds(nowMs: Long): DayLabelBounds {
    val zone = TimeZone.getDefault()
    cachedDayLabelBounds?.let { b ->
        if (b.zone.id == zone.id && nowMs >= b.dayStartsMs[1] && nowMs < b.dayStartsMs[0]) return b
    }
    val cal = Calendar.getInstance(zone)
    cal.timeInMillis = nowMs
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val todayStart = cal.timeInMillis
    val starts = LongArray(8)
    cal.add(Calendar.DAY_OF_YEAR, 1)
    starts[0] = cal.timeInMillis
    cal.timeInMillis = todayStart
    starts[1] = todayStart
    for (i in 2..7) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
        starts[i] = cal.timeInMillis
    }
    cal.timeInMillis = todayStart
    cal.set(Calendar.DAY_OF_YEAR, 1)
    return DayLabelBounds(zone, cal.timeInMillis, starts).also { cachedDayLabelBounds = it }
}

/** 将已按时间倒序排列的列表按日期组标签分组，用于播客等列表的日期组展示。 */
fun <T> groupByDateLabel(items: List<T>, timestamp: (T) -> Long): List<Pair<String, List<T>>> {
    if (items.isEmpty()) return emptyList()
    val result = mutableListOf<Pair<String, MutableList<T>>>()
    var currentLabel = getDateLabelFromEpoch(timestamp(items.first()))
    var currentList = mutableListOf<T>()
    for (item in items) {
        val label = getDateLabelFromEpoch(timestamp(item))
        if (label != currentLabel) {
            if (currentList.isNotEmpty()) result.add(currentLabel to currentList)
            currentLabel = label
            currentList = mutableListOf(item)
        } else {
            currentList.add(item)
        }
    }
    if (currentList.isNotEmpty()) result.add(currentLabel to currentList)
    return result
}

/**
 * 将时间戳格式化为「10:00」「昨天 10:00」「2 天前 10:00」等，用于摘要卡片「更新于」展示。
 * 当天只返回 HH:mm；非当天返回「昨天 HH:mm」「N 天前 HH:mm」（数字与「天前」之间有空格）或「yyyy-MM-dd HH:mm」。
 */
fun formatGeneratedAtDisplay(generatedAt: Long): String {
    if (generatedAt <= 0L) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = generatedAt }
    val today = Calendar.getInstance()
    val todayDay = today.get(Calendar.DAY_OF_YEAR) + today.get(Calendar.YEAR) * 1000
    val itemDay = cal.get(Calendar.DAY_OF_YEAR) + cal.get(Calendar.YEAR) * 1000
    val diff = todayDay - itemDay
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(generatedAt))
    return when {
        diff == 0 -> timeStr
        diff == 1 -> "昨天 $timeStr"
        diff in 2..6 -> "${diff} 天前 $timeStr"
        else -> "${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)} $timeStr"
    }
}

/**
 * 摘要卡片专用：根据生成时间与当前时间差显示「今天 HH:mm」「昨天 HH:mm」「N天前 HH:mm」（N 为实际天数差，如 2天前、3天前）。
 * 用于首页三个摘要卡片右下角「更新于」文案。
 */
fun formatSummaryGeneratedAtDisplay(generatedAt: Long): String {
    if (generatedAt <= 0L) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = generatedAt }
    val now = Calendar.getInstance()
    val nowDay = now.get(Calendar.DAY_OF_YEAR) + now.get(Calendar.YEAR) * 1000
    val itemDay = cal.get(Calendar.DAY_OF_YEAR) + cal.get(Calendar.YEAR) * 1000
    val diff = (nowDay - itemDay).coerceAtLeast(0)
    val dayLabel = when (diff) {
        0 -> "今天"
        1 -> "昨天"
        else -> "${diff} 天前"  // diff 为实际相隔天数，数字与「天前」之间有空格
    }
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(generatedAt))
    return "$dayLabel $timeStr"
}

/**
 * 将摘要 dateLabel + generatedAt 锚点解析为资讯来源日的 Calendar（与每日播客 dailyDate 语义一致）。
 */
private fun summaryContentCalendar(dateLabel: String?, generatedAt: Long): Calendar? {
    val contentCal = Calendar.getInstance().apply { timeInMillis = generatedAt }
    val label = dateLabel?.trim().orEmpty().replace(Regex("^截止至[：:]?\\s*"), "").trim()
    when {
        label.isEmpty() || label == "今天" -> Unit
        label == "昨天" -> contentCal.add(Calendar.DAY_OF_YEAR, -1)
        label.endsWith("天前") -> {
            val days = label.removeSuffix("天前").trim().toIntOrNull() ?: return null
            contentCal.add(Calendar.DAY_OF_YEAR, -days)
        }
        else -> {
            val dateOnly = label.substringBefore(" ").take(10)
            if (dateOnly.length == 10 && dateOnly[4] == '-' && dateOnly[7] == '-') {
                try {
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateOnly)?.time?.let {
                        contentCal.timeInMillis = it
                    } ?: return null
                } catch (_: Exception) {
                    return null
                }
            } else {
                return null
            }
        }
    }
    return contentCal
}

/**
 * 摘要/简报对应的资讯来源日 yyyy-MM-dd（供每日播客同款「资讯来源 yyyy年M月d日」展示）。
 */
/**
 * 摘要卡片「来源日期 / 截止至」展示文案：优先使用 [dateLabel]；否则由 [generatedAt] 推导与 [getDateLabel] 一致的标签。
 */
fun getSummaryDateDisplayLabel(dateLabel: String?, generatedAt: Long?): String {
    val trimmed = dateLabel?.trim().orEmpty().replace(Regex("^截止至[：:]?\\s*"), "").trim()
    if (trimmed.isNotEmpty() && trimmed != "今天") return trimmed
    if (generatedAt != null && generatedAt > 0L) {
        getDateLabelFromEpoch(generatedAt).takeIf { it.isNotBlank() }?.let { return it }
    }
    resolveSummaryContentDateYmd(dateLabel, generatedAt)?.let { ymd ->
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(ymd)?.time?.let { ms ->
                getDateLabelFromEpoch(ms).takeIf { it.isNotBlank() }?.let { return it }
            }
        } catch (_: Exception) {
        }
        return ymd
    }
    return trimmed.ifBlank { "今天" }
}

fun resolveSummaryContentDateYmd(dateLabel: String?, generatedAt: Long?): String? {
    if (generatedAt == null || generatedAt <= 0L) {
        val trimmed = dateLabel?.trim().orEmpty().replace(Regex("^截止至[：:]?\\s*"), "").trim()
        if (trimmed.isEmpty()) return null
        val dateOnly = trimmed.substringBefore(" ").take(10)
        return dateOnly.takeIf { it.length == 10 && it[4] == '-' && it[7] == '-' }
    }
    val contentCal = summaryContentCalendar(dateLabel, generatedAt) ?: return null
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(contentCal.time)
}

private val ymdDateFormat: ThreadLocal<SimpleDateFormat> =
    ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

/** 今日 yyyy-MM-dd（与每日播客日期选择同源）。 */
fun todayDateYmd(): String = ymdDateFormat.get()!!.format(Date())

/** 近七天 yyyy-MM-dd（含今天），从今天到 6 天前。 */
fun last7DaysDatesYmd(): List<String> {
    val cal = Calendar.getInstance(Locale.getDefault())
    val fmt = ymdDateFormat.get()!!
    return (0..6).map { offset ->
        cal.time = Date()
        cal.add(Calendar.DAY_OF_YEAR, -offset)
        fmt.format(cal.time)
    }
}

fun parseYmdToEpochMs(ymd: String): Long? {
    val trimmed = ymd.trim()
    if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(trimmed)) return null
    return runCatching { ymdDateFormat.get()!!.parse(trimmed)?.time }.getOrNull()?.takeIf { it > 0L }
}

/** 日期选择器展示文案（今天 / 昨天 / N 天前）。 */
fun formatDailyDatePickerLabel(ymd: String): String {
    val ms = parseYmdToEpochMs(ymd) ?: return ymd
    return getDateLabelFromEpoch(ms).ifBlank { ymd }
}

/** 将摘要缓存中的 dateLabel（相对标签或 yyyy-MM-dd）规范为 yyyy-MM-dd。 */
fun normalizeDailySummaryDateYmd(dateLabel: String?, generatedAt: Long?): String? =
    resolveSummaryContentDateYmd(dateLabel, generatedAt)
        ?: dateLabel?.trim()?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}$""").matches(it) }

private val dailySummaryYmdPattern = Regex("""^\d{4}-\d{2}-\d{2}$""")

/**
 * 将每日简报缓存 [dateLabel] 迁移为 yyyy-MM-dd（已是 ymd 则规范化 trim；相对标签需 [generatedAt] 锚点）。
 * 无法解析时返回 null。
 */
fun migrateDailySummaryDateLabelToYmd(dateLabel: String?, generatedAt: Long?): String? {
    val raw = dateLabel?.trim().orEmpty().replace(Regex("^截止至[：:]?\\s*"), "").trim()
    when {
        raw.isEmpty() -> Unit
        dailySummaryYmdPattern.matches(raw) -> return raw
        else -> {
            val embedded = raw.substringBefore(" ").take(10)
            if (dailySummaryYmdPattern.matches(embedded)) return embedded
        }
    }
    return normalizeDailySummaryDateYmd(dateLabel, generatedAt)
}

fun groupFeedByDate(items: List<FeedItem>): List<Pair<String, List<FeedItem>>> {
    if (items.isEmpty()) return emptyList()
    val result = mutableListOf<Pair<String, MutableList<FeedItem>>>()
    var currentLabel = getDateLabel(items.first().pubDate)
    var currentList = mutableListOf<FeedItem>()
    for (item in items) {
        val label = getDateLabel(item.pubDate)
        if (label != currentLabel) {
            if (currentList.isNotEmpty()) result.add(currentLabel to currentList)
            currentLabel = label
            currentList = mutableListOf(item)
        } else {
            currentList.add(item)
        }
    }
    if (currentList.isNotEmpty()) result.add(currentLabel to currentList)
    return result
}
