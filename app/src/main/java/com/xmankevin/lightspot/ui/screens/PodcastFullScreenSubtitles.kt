package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayTextKind
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastRoundInfo
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.native.SystemTtsService
import com.xmankevin.lightspot.data.llm.orchestration.dailyPodcastDisplayTitle
internal fun parseScriptToSegments(script: String?): List<String> {
    if (script.isNullOrBlank()) return emptyList()
    val text = script.trim()
    if (text.isEmpty()) return emptyList()
    // 异常脚本（如连续 "！！！！"）直接降载，避免生成数千条超短字幕导致全屏卡顿
    val alnumOrCjkCount = text.count { it.isLetterOrDigit() || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }
    if (alnumOrCjkCount < 8) {
        return listOf(text.take(200))
    }
    // 仅按句末标点拆分；逗号不再作为细切边界。
    val bySentence = text.split("(?<=[。！？!?])".toRegex()).map { it.trim() }.filter { it.isNotBlank() }
    val compacted = compactSubtitleSegments(bySentence)
    return compacted
}

/** 将过碎字幕片段合并，并限制最大段数，避免 LazyColumn 过载导致全屏卡顿。 */
internal fun compactSubtitleSegments(segments: List<String>): List<String> {
    if (segments.isEmpty()) return emptyList()
    val merged = mutableListOf<String>()
    val buf = StringBuilder()
    fun flush() {
        if (buf.isNotBlank()) {
            merged += buf.toString().trim()
            buf.clear()
        }
    }
    for (seg in segments) {
        val s = seg.trim()
        if (s.isEmpty()) continue
        if (buf.isNotEmpty()) buf.append(' ')
        buf.append(s)
        if (buf.length >= SubtitleMinSegmentChars) flush()
    }
    flush()

    if (merged.size <= SubtitleMaxSegments) return merged
    val bucketSize = kotlin.math.ceil(merged.size / SubtitleMaxSegments.toDouble()).toInt().coerceAtLeast(2)
    return merged.chunked(bucketSize).map { chunk -> chunk.joinToString(" ") { it.trim() }.trim() }.filter { it.isNotBlank() }
}

/**
 * 从 speaker / voice id 解析「男」「女」前缀。
 * 双人脚本（仅纯云端火山引擎支持）里常见「主持人」「嘉宾」无 male/female 子串：按轮次交替推断（默认奇偶一致）。
 */
internal val subtitleSpeakerPrefixRegex = Regex("""^(男|女)\s*[：:]\s*""")

/** 去掉文案里自带的「男：/女：」前缀，避免与 UI 统一前缀叠成「女：女：」；高亮段仍按整段对齐。 */
internal fun stripLeadingSpeakerGenderPrefix(text: String): String =
    text.trim().replaceFirst(subtitleSpeakerPrefixRegex, "")

internal fun speakerGenderLabel(speaker: String, style: PodcastStyle, roundIndex: Int): String? {
    val s = speaker.trim()
    if (s.isNotEmpty()) {
        if (s.contains("female", ignoreCase = true) || s.startsWith("zh_female", ignoreCase = true) || s == "f1" || s == "F1") return "女"
        if (s.startsWith("zh_male", ignoreCase = true) || s.contains("male", ignoreCase = true) || s == "m1" || s == "M1") return "男"
    }
    if (style != PodcastStyle.DUAL_DIALOGUE) return null
    val isHost = when {
        s.contains("主持") -> true
        s.contains("嘉宾") -> false
        else -> roundIndex % 2 == 0
    }
    return if (isHost) "女" else "男"
}

/**
 * 按字符数比例估算每段的起始时间（ms）。字幕与音频无逐段时间戳时用此近似。
 */
internal fun segmentStartTimesMs(segments: List<String>, totalDurationMs: Long): List<Long> {
    if (segments.isEmpty() || totalDurationMs <= 0) return emptyList()
    val totalChars = segments.sumOf { it.length }
    if (totalChars <= 0) return List(segments.size) { 0L }
    var acc = 0L
    return segments.map { seg ->
        val start = acc
        acc += (seg.length.toLong() * totalDurationMs / totalChars)
        start
    }
}

/**
 * 基于全部轮次的音频字节计算每个非空文本轮次的起始时间（ms）。
 * 在比例基准（totalAudioBytes）中包含空文本轮次的字节，
 * 避免过滤空文本后字节总量偏小导致后续段起始时间过早。
 */
internal fun segmentStartTimesMsFromAllRounds(
    allRounds: List<PodcastRoundInfo>,
    preRoundAudioBytes: Long,
    totalDurationMs: Long
): List<Long> {
    val totalAudioBytes = preRoundAudioBytes + allRounds.sumOf { it.audioByteSize }
    if (totalAudioBytes <= 0 || totalDurationMs <= 0) return emptyList()
    val result = mutableListOf<Long>()
    var accBytes = preRoundAudioBytes
    for (round in allRounds) {
        if (round.text.trim().isNotEmpty()) {
            result.add(accBytes * totalDurationMs / totalAudioBytes)
        }
        accBytes += round.audioByteSize
    }
    return result
}

/**
 * 将播放时间 `t`（ms）映射到字幕段索引。`segmentStartMs` 须单调非减。
 *
 * - 使用「小于等于 t 的最大起始时间」对应段，并在多段共享同一 `startMs` 时取**最小段号**
 *   （避免 `indexOfLast { it <= t }` 在均为 0 时落到最后一根）。
 * - 与 `LaunchedEffect(userTappedIndex)` 中的 `[start, end)` 区间语义一致：`upper` 为首个 `> t` 的下标。
 * - `totalMs > 0` 且 `t >= totalMs` 时落在最后一段。
 */
/**
 * 单条「逻辑段」内若含空行分段（\\n\\n），拆成多行列表项；共享同一 [startMs] 与 [sourceSegmentIndex]，
 * 仅首块带说话人前缀，避免整段一个 Text 时多段同时大字高亮。
 */
internal fun formatPodcastSubtitleText(text: String): String =
    DisplayCopyGateway.formatForDisplayUncached(text, DisplayTextKind.Body)

internal data class SubtitleDisplayLine(
    /** 所属逻辑段在整条音频上的起点（与 rounds / segmentStartMs 对齐，用于段边界判断）。 */
    val startMs: Long,
    /** 点击字幕行时 seek 的目标：有 [PodcastRoundInfo.subChunkByteOffsetsFromRoundStart] 时按全局字节映射；否则同段内按字符占比近似。 */
    val seekMs: Long,
    val text: String,
    val sourceSegmentIndex: Int,
    val showSpeakerLabel: Boolean,
)

/**
 * 单人播报的系统 TTS 会按长度切成多段 round；仅首段应带「男/女：」前缀。
 * 双人对话每轮 [SubtitleDisplayLine.showSpeakerLabel] 仍为该轮首句。
 */
internal fun shouldShowPodcastSpeakerLabel(style: PodcastStyle, line: SubtitleDisplayLine): Boolean {
    if (!line.showSpeakerLabel) return false
    return style != PodcastStyle.SINGLE_NARRATE || line.sourceSegmentIndex == 0
}

/**
 * 与 [segmentStartTimesMsFromAllRounds] 非空段顺序一致：每段在整条文件中的起始字节（含 preRound）。
 */
internal fun computeNonEmptyRoundStartGlobalBytes(
    allRounds: List<PodcastRoundInfo>,
    preRoundAudioBytes: Long,
): List<Long> {
    val out = mutableListOf<Long>()
    var acc = preRoundAudioBytes
    for (round in allRounds) {
        if (round.text.trim().isNotEmpty()) {
            out.add(acc)
        }
        acc += round.audioByteSize
    }
    return out
}

internal fun buildSubtitleDisplayLines(
    segments: List<String>,
    segmentStartMs: List<Long>,
    totalMs: Long,
    roundsAligned: List<PodcastRoundInfo>?,
    roundStartGlobalBytes: List<Long>,
    totalAudioBytes: Long,
): List<SubtitleDisplayLine> {
    val out = mutableListOf<SubtitleDisplayLine>()
    for (i in segments.indices) {
        val raw = segments[i].trim()
        if (raw.isEmpty()) continue
        val segStart = segmentStartMs.getOrNull(i) ?: 0L
        val segEnd = when {
            i + 1 < segmentStartMs.size -> segmentStartMs[i + 1]
            totalMs > 0L -> totalMs
            else -> segStart
        }
        val segDur = (segEnd - segStart).coerceAtLeast(0L)
        val pieces = raw.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
        val chunks = if (pieces.isEmpty()) listOf(raw) else pieces
        val weights = chunks.map { it.length.coerceAtLeast(1) }
        val totalW = weights.sum().coerceAtLeast(1)
        val seekUpper = if (segEnd > segStart) segEnd - 1 else segStart
        var accW = 0
        val round = roundsAligned?.getOrNull(i)
        val offsets = round?.subChunkByteOffsetsFromRoundStart
        val roundGlobalStart = roundStartGlobalBytes.getOrNull(i)
        val useByteOffsets = offsets != null &&
            offsets.size == chunks.size &&
            roundGlobalStart != null &&
            totalAudioBytes > 0L &&
            totalMs > 0L

        for ((pi, chunk) in chunks.withIndex()) {
            val seekMsRaw = if (useByteOffsets) {
                val gb = (roundGlobalStart + offsets[pi]).coerceIn(0L, (totalAudioBytes - 1).coerceAtLeast(0L))
                gb * totalMs / totalAudioBytes
            } else if (chunks.size <= 1) {
                segStart
            } else {
                val v = segStart + (segDur * accW.toLong()) / totalW.toLong()
                accW += weights[pi]
                v
            }
            val seekMs = if (useByteOffsets) seekMsRaw.coerceIn(0L, totalMs) else seekMsRaw.coerceIn(segStart, seekUpper)
            out.add(
                SubtitleDisplayLine(
                    startMs = segStart,
                    seekMs = seekMs,
                    text = chunk,
                    sourceSegmentIndex = i,
                    showSpeakerLabel = pi == 0,
                )
            )
        }
    }
    return out
}

/**
 * 四.1：把字幕拼成可分享/导出的纯文本，**分段格式与全屏字幕展示一致**（经 [buildSubtitleDisplayLines] 切段、
 * 复用 [stripLeadingSpeakerGenderPrefix]/[speakerGenderLabel] 的说话人前缀规则）。时间轴不影响文本与说话人前缀，
 * 故此处用 0 占位，仅取每段文本与 showSpeakerLabel。
 *
 * @param systemTtsSubtitleGender 单人解说时的系统 TTS 性别兜底标签（"男"/"女"），由调用方在 IO 线程探测后传入；为空时回退 "女"。
 */
internal fun buildPodcastSubtitleShareText(
    entry: PodcastEntry,
    systemTtsSubtitleGender: String?,
): String {
    val rounds = entry.rounds
    val (segments, roundsForDisplay) = if (!rounds.isNullOrEmpty()) {
        val nonEmpty = rounds.filter { it.text.trim().isNotEmpty() }
        val segs = nonEmpty.map { it.text.trim() }
        if (segs.isEmpty()) {
            val fb = parseScriptToSegments(entry.script)
            (if (fb.isEmpty() && !entry.script.isNullOrBlank()) listOf(entry.script.trim()) else fb) to null
        } else {
            segs to nonEmpty
        }
    } else {
        val parsed = parseScriptToSegments(entry.script)
        (if (parsed.isEmpty() && !entry.script.isNullOrBlank()) listOf(entry.script.trim()) else parsed) to null
    }
    val lines = buildSubtitleDisplayLines(
        segments = segments,
        segmentStartMs = List(segments.size) { 0L },
        totalMs = 0L,
        roundsAligned = roundsForDisplay,
        roundStartGlobalBytes = emptyList(),
        totalAudioBytes = 0L,
    )
    val sb = StringBuilder()
    for (line in lines) {
        val bodyText = stripLeadingSpeakerGenderPrefix(line.text)
        val srcIdx = line.sourceSegmentIndex
        val fromRound = roundsForDisplay?.getOrNull(srcIdx)?.let { round ->
            speakerGenderLabel(round.speaker.orEmpty(), entry.style, srcIdx)
        }
        val singleNarrateFallback =
            if (entry.style == PodcastStyle.SINGLE_NARRATE) systemTtsSubtitleGender ?: "女" else null
        val speakerLabel = when {
            entry.style == PodcastStyle.SINGLE_NARRATE -> fromRound ?: singleNarrateFallback ?: "女"
            else -> fromRound ?: singleNarrateFallback
        }
        val displayText = when {
            speakerLabel != null && shouldShowPodcastSpeakerLabel(entry.style, line) ->
                "$speakerLabel：${formatPodcastSubtitleText(bodyText)}"
            else -> formatPodcastSubtitleText(bodyText)
        }
        if (displayText.isBlank()) continue
        if (sb.isNotEmpty()) sb.append("\n\n")
        sb.append(displayText)
    }
    return sb.toString().trim()
}

/** 由 [FileProvider] 生成可对外分享的 `content://`，与 `file_paths.xml` 的 `files-path` / `cache-path` 对应。 */
internal fun podcastShareUri(context: Context, file: File): Uri {
    val authority = "${context.packageName}.fileprovider"
    return FileProvider.getUriForFile(context, authority, file)
}

internal fun podcastShareDisplayTitle(entry: PodcastEntry): String = when (entry.type) {
    PodcastType.DAILY -> dailyPodcastDisplayTitle(entry.dailyDate)
    else -> entry.title
}

/** 播客卡片标题（与 [com.xmankevin.lightspot.ui.components] 卡片头部一致），用于分享文件命名。 */
internal fun podcastCardTitle(entry: PodcastEntry): String = when (entry.type) {
    PodcastType.ARTICLE -> entry.articleTitle?.takeIf { it.isNotBlank() } ?: entry.title
    PodcastType.DAILY -> dailyPodcastDisplayTitle(entry.dailyDate)
    PodcastType.TOPIC -> entry.topicQuery?.let { "关于「$it」的话题播客" } ?: entry.title
}

/** 把标题清洗为合法且不过长的文件名：保留中文，仅替换文件系统保留字符，限制长度。 */
internal fun sanitizePodcastShareFileName(title: String): String {
    val cleaned = title
        .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.', '_')
    val safe = cleaned.ifBlank { "podcast" }
    return if (safe.length > 80) safe.substring(0, 80).trim() else safe
}

/**
 * 四.1：导出字幕为 txt 并经系统分享面板分享；同时塞入 EXTRA_TEXT，兼容纯文本接收方。
 * 单人解说在 IO 线程探测系统默认音色性别，避免主线程卡顿。
 */
internal fun sharePodcastSubtitleText(context: Context, entry: PodcastEntry, scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) {
        val gender = if (entry.style == PodcastStyle.SINGLE_NARRATE) {
            runCatching { SystemTtsService.inferSubtitleGenderLabelFromSystemDefaultVoice(context) }.getOrNull()
        } else {
            null
        }
        val body = buildPodcastSubtitleShareText(entry, gender)
        if (body.isBlank()) {
            withContext(Dispatchers.Main) {
                showDisplayToast(context, "暂无可分享的字幕文本", Toast.LENGTH_SHORT)
            }
            return@launch
        }
        val header = podcastShareDisplayTitle(entry)
        val full = if (header.isNotBlank()) "$header\n\n$body" else body
        val safeName = sanitizePodcastShareFileName(podcastCardTitle(entry))
        val file = runCatching {
            File(context.cacheDir, "$safeName.txt").apply { writeText(full) }
        }.getOrNull()
        withContext(Dispatchers.Main) {
            if (file == null) {
                showDisplayToast(context, "字幕导出失败", Toast.LENGTH_SHORT)
                return@withContext
            }
            val uri = runCatching { podcastShareUri(context, file) }.getOrNull()
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                if (uri != null) {
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                putExtra(Intent.EXTRA_TEXT, full)
                putExtra(Intent.EXTRA_TITLE, "$safeName.txt")
            }
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "分享字幕文本"))
            }.onFailure {
                showDisplayToast(context, "无法打开分享面板", Toast.LENGTH_SHORT)
            }
        }
    }
}

/**
 * 四.1：分享已合并的播客音频文件（`filesDir/podcasts/` 下的 m4a/mp3）。
 * 源文件以 `${'$'}{entry.id}.ext` 落盘，分享时复制到 cacheDir 并以「播客卡片标题」命名，使接收方看到的文件名与卡片一致。
 */
internal fun sharePodcastAudioFile(context: Context, entry: PodcastEntry, scope: CoroutineScope) {
    val rel = entry.audioFilePath
    if (rel.isNullOrBlank()) {
        showDisplayToast(context, "暂无可分享的音频", Toast.LENGTH_SHORT)
        return
    }
    val source = File(context.filesDir, rel)
    if (!source.exists()) {
        showDisplayToast(context, "音频文件不存在", Toast.LENGTH_SHORT)
        return
    }
    val ext = rel.substringAfterLast('.', "m4a")
    val mime = when {
        rel.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
        rel.endsWith(".m4a", ignoreCase = true) || rel.endsWith(".aac", ignoreCase = true) -> "audio/mp4"
        rel.endsWith(".wav", ignoreCase = true) -> "audio/wav"
        rel.endsWith(".ogg", ignoreCase = true) -> "audio/ogg"
        else -> "audio/*"
    }
    scope.launch(Dispatchers.IO) {
        val safeName = sanitizePodcastShareFileName(podcastCardTitle(entry))
        val shareFile = runCatching {
            File(context.cacheDir, "$safeName.$ext").also { dest ->
                source.copyTo(dest, overwrite = true)
            }
        }.getOrNull()
        withContext(Dispatchers.Main) {
            if (shareFile == null) {
                showDisplayToast(context, "音频分享失败", Toast.LENGTH_SHORT)
                return@withContext
            }
            val uri = runCatching { podcastShareUri(context, shareFile) }.getOrNull()
            if (uri == null) {
                showDisplayToast(context, "音频分享失败", Toast.LENGTH_SHORT)
                return@withContext
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, "$safeName.$ext")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "分享音频"))
            }.onFailure {
                showDisplayToast(context, "无法打开分享面板", Toast.LENGTH_SHORT)
            }
        }
    }
}

internal fun indexOfSegmentForTimeMs(
    t: Long,
    segmentStartMs: List<Long>,
    totalMs: Long,
): Int {
    if (segmentStartMs.isEmpty()) return -1
    if (totalMs > 0L) {
        if (t < 0L) return -1
        if (t >= totalMs) return segmentStartMs.lastIndex
    }
    val upper = segmentStartMs.indexOfFirst { it > t }.let { idx -> if (idx == -1) segmentStartMs.size else idx }
    if (upper <= 0) return -1
    val valid = (0 until upper).filter { segmentStartMs[it] <= t }
    if (valid.isEmpty()) return -1
    val maxStart = valid.maxOf { segmentStartMs[it] }
    return valid.first { segmentStartMs[it] == maxStart }
}

@Composable
/**
 * 字幕行点击走 Initial，不依赖 [androidx.compose.foundation.clickable]。
 * 列表正在跟手滚动时，滚动会吃掉 clickable 的按下；这里在按下阶段就能判定轻点。
 * 位移超过触控余量则交给列表滚动，不跳转。
 */
internal fun Modifier.podcastSubtitleLineTap(
    onDown: () -> Unit = {},
    onTap: () -> Unit,
): Modifier = pointerInput(onDown, onTap) {
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
        onDown()
        val pointerId = down.id
        val origin = down.position
        var moved = false
        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val change = event.changes.find { it.id == pointerId } ?: break
            if (!moved && (change.position - origin).getDistance() > viewConfiguration.touchSlop) {
                moved = true
            }
            if (!change.pressed) {
                if (!moved) onTap()
                break
            }
        }
    }
}

internal fun subtitleTapLineEndMs(
    userTappedIndex: Int,
    subtitleLines: List<SubtitleDisplayLine>,
    totalMs: Long,
): Long {
    val tapped = subtitleLines.getOrNull(userTappedIndex) ?: return totalMs + 1L
    val seek = tapped.seekMs
    return subtitleLines.drop(userTappedIndex + 1).firstOrNull { it.seekMs > seek }?.seekMs
        ?: (totalMs + 1L)
}

internal fun shouldClearPodcastSubtitleTapAnchor(
    userTappedIndex: Int,
    currentSegmentIndex: Int,
    isPlaying: Boolean,
    displayCurrentMs: Long,
    subtitleLines: List<SubtitleDisplayLine>,
    totalMs: Long,
    seekLanded: Boolean = true,
): Boolean {
    if (userTappedIndex < 0) return false
    val tapped = subtitleLines.getOrNull(userTappedIndex) ?: return false
    if (!seekLanded) return false
    val segStart = tapped.startMs
    val nextSegStart =
        subtitleLines.firstOrNull { it.startMs > segStart }?.startMs ?: (totalMs + 1L)
    val insideLogical = displayCurrentMs in segStart until nextSegStart
    if (!isPlaying) return !insideLogical
    if (displayCurrentMs < tapped.seekMs) return false
    val lineEnd = subtitleTapLineEndMs(userTappedIndex, subtitleLines, totalMs)
    val insideLine = displayCurrentMs in tapped.seekMs until lineEnd
    if (insideLine && currentSegmentIndex == userTappedIndex) return false
    return !insideLine
}

@androidx.compose.runtime.Composable
internal fun PodcastSubtitleTapAnchorEffect(
    userTappedIndex: Int,
    onUserTappedIndex: (Int) -> Unit,
    seekLanded: Boolean,
    onSeekLanded: (Boolean) -> Unit,
    currentSegmentIndex: Int,
    isPlaying: Boolean,
    displayCurrentMs: Long,
    subtitleLines: List<SubtitleDisplayLine>,
    totalMs: Long,
) {
    LaunchedEffect(displayCurrentMs, userTappedIndex, currentSegmentIndex, isPlaying, subtitleLines, totalMs, seekLanded) {
        if (userTappedIndex < 0) return@LaunchedEffect
        val tapped = subtitleLines.getOrNull(userTappedIndex) ?: return@LaunchedEffect
        val lineEnd = subtitleTapLineEndMs(userTappedIndex, subtitleLines, totalMs)
        if (displayCurrentMs in tapped.seekMs until lineEnd) onSeekLanded(true)
        if (shouldClearPodcastSubtitleTapAnchor(
                userTappedIndex = userTappedIndex,
                currentSegmentIndex = currentSegmentIndex,
                isPlaying = isPlaying,
                displayCurrentMs = displayCurrentMs,
                subtitleLines = subtitleLines,
                totalMs = totalMs,
                seekLanded = seekLanded,
            )
        ) {
            onUserTappedIndex(-1)
        }
    }
}

/**
 * 播客全屏 LazyListState 的进程级缓存：按 entry.id 复用，跨横竖屏 remount 保留字幕/正文滚动位置，
 * 避免旋转后回顶。PodcastFullScreenSlideLayer 在横竖屏有 4 个调用点，分属不同 composition 子树，
 * rememberLazyListState 的 SaveableStateRegistry 不共享，故用进程级 holder。
 */
internal val podcastFullScreenListStateMemory = mutableMapOf<String, LazyListState>()
