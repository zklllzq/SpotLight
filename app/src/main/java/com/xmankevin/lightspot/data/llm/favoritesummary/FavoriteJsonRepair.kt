package com.xmankevin.lightspot.data.llm.favoritesummary
import android.util.Log
import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
/**
 * 端侧会把后半段字段关到对象外面：`{"摘要":"…"}，"标签":[…]}`。
 * 只解析第一个对象会得到空标签，接着整篇重跑。把这个全角逗号接回对象里。
 */
internal fun repairFavoriteFullwidthFieldSplit(raw: String): String {
    // Android ICU 拒绝未转义的 }，不能用正则。按字符把 `}，"` 接成 `,"`。
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        if (raw[i] == '}') {
            var j = i + 1
            while (j < raw.length && raw[j].isWhitespace()) j++
            if (j < raw.length && raw[j] == '，') {
                var k = j + 1
                while (k < raw.length && raw[k].isWhitespace()) k++
                if (k < raw.length && raw[k] == '"') {
                    out.append(",\"")
                    i = k + 1
                    continue
                }
            }
        }
        out.append(raw[i])
        i++
    }
    return out.toString()
}

/**
 * 摘要未正确闭合时，模型常把下一字段写成转义形态：`。\",\"标签\":[…]`。
 * 严格解析与 salvage 都会把标签尾巴吞进摘要。先把字段边界还原成正常 `","标签":`
 * （含摘要闭合引号 + 逗号 + 下一字段 key，缺闭合引号会把逗号留在摘要里）。
 */
internal fun repairEscapedFavoriteFieldBoundary(raw: String): String {
    val withComma = raw.replace(Regex("""\\",\\"(标签|tags|关键词)\\"\s*:"""), """","$1":""")
    // 句号后直接接 \"标签\":，没有逗号。前面已有逗号的不改，避免把 ","\"标签\" 修成 ","","标签"。
    return withComma.replace(Regex("""(?<!,)\\"(标签|tags|关键词)\\"\s*:"""), """","$1":""")
}

internal fun sanitizeFavoriteJsonCandidate(jsonStr: String): String =
    // 先修字段边界与引号再修结构符：结构符扫描依赖正确的字符串边界，顺序不可颠倒。
    repairJsonStructuralSymbols(
        repairUnescapedQuotesInJsonStrings(
            repairEscapedFavoriteFieldBoundary(jsonStr)
                .replace(Regex(",\\s*]"), "]")
                .replace(Regex(",\\s*\\}"), "}"),
        ),
    )

/**
 * 端侧小模型偶发写乱 JSON 结构符：实测出现过 tags 数组以 `"地缘政治"}]}` 收尾（`}` 与 `]` 顺序颠倒），
 * 也会在 max_new_tokens 处被硬截断而缺尾。两种情况下已生成的 summary 与 tags 内容其实完整可用，
 * 但严格解析会失败并触发整篇重跑一次 prefill+decode（实测单次数十秒），代价远高于就地补全。
 *
 * 按括号栈扫描：遇到与栈顶不匹配的闭合符时，先补齐栈顶应有的闭合符再消费当前符号；扫描结束后
 * 补全所有未闭合层级，并丢弃多余的闭合符。只补结构符，不改动任何已生成的字面量内容。
 * 对结构合法的 JSON 是恒等变换。
 */
internal fun repairJsonStructuralSymbols(jsonStr: String): String {
    val out = StringBuilder(jsonStr.length + 8)
    val expectedClosers = ArrayDeque<Char>()
    var inString = false
    var escape = false
    for (c in jsonStr) {
        if (inString) {
            out.append(c)
            when {
                escape -> escape = false
                c == '\\' -> escape = true
                c == '"' -> inString = false
            }
            continue
        }
        when (c) {
            '"' -> { inString = true; out.append(c) }
            '{' -> { expectedClosers.addLast('}'); out.append(c) }
            '[' -> { expectedClosers.addLast(']'); out.append(c) }
            '}', ']' -> {
                while (expectedClosers.isNotEmpty() && expectedClosers.last() != c) {
                    out.append(expectedClosers.removeLast())
                }
                if (expectedClosers.isNotEmpty()) {
                    expectedClosers.removeLast()
                    out.append(c)
                }
            }
            else -> out.append(c)
        }
    }
    if (inString) out.append('"')
    while (expectedClosers.isNotEmpty()) out.append(expectedClosers.removeLast())
    return out.toString()
}
/**
 * 摘要字段的候选 key。
 *
 * prompt 要求英文 `summary`，但端侧模型在中文语境里会把 key 一并中文化——实测 SM8845P/CPU 上吐出
 * `{"摘要":"…"}`，内容完全正确却因 key 不认识而整条解析失败，进而触发「重置重试 → 强制档重载 → CPU
 * 兜底」，单次实测多花 26 秒，最坏一次 172 秒（含 31.7 秒模型重载）。中英文 key 一律接受。
 */
private val FAVORITE_SUMMARY_KEYS_CN = listOf("摘要", "一句话", "总结")
private val FAVORITE_SUMMARY_KEYS = listOf("summary") + FAVORITE_SUMMARY_KEYS_CN
/** 标签字段的候选 key，理由同 [FAVORITE_SUMMARY_KEYS]。 */
private val FAVORITE_TAGS_KEYS_CN = listOf("标签", "关键词")
private val FAVORITE_TAGS_KEYS = listOf("tags") + FAVORITE_TAGS_KEYS_CN
/** 单个标签的合法长度上限：prompt 要求 2-8 字，留出余量后仍能挡住把整句话当标签的情况。 */
private const val FAVORITE_TAG_MAX_CHARS = 12
/** 裸数组兜底所需的最少项数，避免把 summary 正文里的 `[重要]` 之类误当标签。 */
private const val FAVORITE_SALVAGE_MIN_TAGS = 2
/** 交互 AI 搜索扩词：单次 LLM 墙钟上限。 */
internal const val QUERY_EXPANSION_TIMEOUT_MS = 30_000L
/**
 * OpenCL 等路径下模型常吐空壳 JSON 或拒答（「未收到待分析文章」）。
 * 此类输出再同会话/同档 full reload 收益极低，且二次 ~4s load 会卡返回手势。
 */
/**
 * Hexagon 等端侧偶发只回 prompt 占位（`{摘要描述}` / 格式示例 / 指令原文），不是文章 JSON。
 * 不得当成空壳：空壳会跳过强制档重装，而强制档又不准改走 CPU，两次生成机会都会没掉。
 */
internal fun isFavoriteInstructionEchoRaw(raw: String): Boolean {
    val t = raw.trim()
    if (t.isEmpty()) return false
    if (t.contains("摘要描述") || t.contains("简短标签短语")) return true
    if (t.contains("{摘要，标签}")) return true
    if (t.contains("提取核心事实") && (t.contains("按重要性排序") || t.contains("已为您生成符合要求"))) {
        return true
    }
    // 模型把提示词里的写法要求、隐藏标签说明、示例标签或格式样例原样吐出。
    if (t.contains("体现正文信息增量") || t.contains("在关注主题中隐藏")) return true
    if (t.contains("提取标题、摘要、标签") || t.contains("最终输出为 JSON") || t.contains("一个清晰、结构化的总结")) {
        return true
    }
    if (Regex("""关键词[12](?!\d)""").containsMatchIn(t)) return true
    if (Regex("""标签[12](?!\d)""").containsMatchIn(t)) return true
    if (Regex("""["'](?:摘要|summary)["']\s*:\s*["'][.…]+["']""", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
        return true
    }
    return false
}

/** 上一次是占位回声时，重装仍用原提示，并补一句禁止再抄示例。 */
internal fun favoriteRetryPromptAfterEcho(userPrompt: String, previousRaw: String): String {
    if (!isFavoriteInstructionEchoRaw(previousRaw)) return userPrompt
    return userPrompt +
        "\n上一次输出是格式示例或提示词原文，作废。这一次摘要必须写成正文的中文总结，标签必须是正文里的具体主题，禁止省略号、方括号说明和格式示例。"
}

internal fun isFavoriteEmptyShellOrRefusalRaw(raw: String): Boolean {
    val t = raw.trim()
    if (t.isEmpty()) return true
    if (t.contains("未收到待分析") || t.contains("未收到有效输入") || t.contains("缺少具体的正文")) {
        return true
    }
    if (Regex("\"错误\"\\s*:").containsMatchIn(t) || Regex("\"error\"\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
        return true
    }
    // {"摘要":"","标签":[]} 或其英文等价
    val emptySummary = Regex("\"(?:摘要|summary)\"\\s*:\\s*\"\\s*\"", RegexOption.IGNORE_CASE)
    val emptyTags = Regex("\"(?:标签|tags)\"\\s*:\\s*\\[\\s*\\]", RegexOption.IGNORE_CASE)
    return emptySummary.containsMatchIn(t) && emptyTags.containsMatchIn(t)
}
private fun peekStructuredJsonObject(raw: String): JsonObject? {
    val json = mergeAdjacentFavoriteJsonObjects(raw) ?: extractTopLevelJsonObjects(raw).firstOrNull() ?: return null
    return parseJsonObjectOrNull(sanitizeFavoriteJsonCandidate(json))
}
private fun jsonStringField(obj: JsonObject, key: String): String =
    obj[key].asStringOrNull()?.trim().orEmpty()
/** 速览：拒答 / 空 narrative+quickConclusion / 极短无法解析。 */
internal fun isInsightEmptyShellOrRefusalRaw(raw: String): Boolean {
    if (isFavoriteEmptyShellOrRefusalRaw(raw)) return true
    val obj = peekStructuredJsonObject(raw) ?: return raw.trim().length < 24
    return jsonStringField(obj, "narrativeBody").isBlank() && jsonStringField(obj, "quickConclusion").isBlank()
}
/** 画像：拒答 / readerSummary 为空 / 极短无法解析。 */
internal fun isProfileEmptyShellOrRefusalRaw(raw: String): Boolean {
    if (isFavoriteEmptyShellOrRefusalRaw(raw)) return true
    val obj = peekStructuredJsonObject(raw) ?: return raw.trim().length < 24
    return jsonStringField(obj, "readerSummary").isBlank()
}

internal fun profileRawHasUsableReaderSummary(raw: String): Boolean =
    !isProfileEmptyShellOrRefusalRaw(raw) && jsonStringField(peekStructuredJsonObject(raw) ?: return false, "readerSummary").isNotBlank()

internal fun extractFavoriteSummaryFromJson(obj: JsonObject): String? {
    for (key in FAVORITE_SUMMARY_KEYS) {
        val text = obj[key].asStringOrNull()?.trim()
        if (!text.isNullOrBlank()) return text
    }
    return null
}

internal fun extractFavoriteTagsFromJson(obj: JsonObject): List<String> {
    for (key in FAVORITE_TAGS_KEYS) {
        val arr = obj[key].asArrayOrNull() ?: continue
        // 端侧模型会重复吐同一标签（实测「稀土资源」连出两次），既占满 10 个名额又把输出推向截断边界。
        // 先全量收集去重再截断，保证 10 个名额都是有效标签。
        val tags = buildList {
            for (el in arr) {
                if (el !is JsonPrimitive) continue
                val t = el.asStringOrNull()?.trim() ?: continue
                if (t.isNotBlank()) add(t)
            }
        }.distinct().take(10)
        if (tags.isNotEmpty()) return tags
    }
    return emptyList()
}

/**
 * 结构化解析彻底失败时，从原始输出里捞回摘要与标签。
 *
 * 触发场景是模型把标签数组写成了「没有 key 的裸字符串」——实测原文：
 * `{"摘要":"…市场突破。","['具身智能','机器人','里工实业']}"}`，
 * 数组既丢了 `"标签":` 前缀又整体被引号包住，任何括号级修复都救不回来，但内容本身完好。
 *
 * 兜底刻意保守：宁可返回 null 走重试，也不能把残缺输出凑成「看起来成功」的结果推给用户——
 * 那比失败更糟，用户会看到缺胳膊少腿的摘要却毫不知情。故要求摘要非空，且标签须整组通过
 * [looksLikeFavoriteTag] 校验。
 */
/**
 * salvage 解出的摘要若仍含下一字段残片（`","标签":[…]`），在字段边界截断。
 * 宁可截干净，也不能把 JSON 尾巴当用户可见摘要。
 */
internal fun clipSalvagedFavoriteSummary(summary: String): String {
    var s = summary
    val cutMarkers = listOf(
        "\",\"标签\"",
        "\",\"tags\"",
        "\",\"关键词\"",
        ",\"标签\":",
        ",\"tags\":",
        ",\"关键词\":",
        "。\\\"标签\\\"",
        "\\\"标签\\\":",
    )
    for (m in cutMarkers) {
        val i = s.indexOf(m)
        if (i >= 0) s = s.substring(0, i)
    }
    return s.trim()
}

internal fun salvageFavoriteResultFromRaw(raw: String): Pair<String, List<String>>? {
    // 先还原 。\",\"标签\": 一类边界，再捞字段，避免摘要吞进标签段。
    val source = repairEscapedFavoriteFieldBoundary(raw)
    val summary = FAVORITE_SUMMARY_KEYS.firstNotNullOfOrNull { key ->
        Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(source)?.groupValues?.get(1)
    }?.replace("\\\"", "\"")
        ?.let { clipSalvagedFavoriteSummary(it) }
        ?.takeIf { it.isNotBlank() }
        ?: return null

    // 端侧常写成 \"标签\":[...]（摘要未闭合）；\\? 兼容 key 两侧可选反斜杠。
    val keyedTags = FAVORITE_TAGS_KEYS.firstNotNullOfOrNull { key ->
        // \"标签\" 形态：反斜杠在两侧引号之前。正则 \\? = 可选反斜杠（勿写成 \?）。
        Regex("""\\?"$key\\?"\s*:\s*\[([^\[\]]*)]""").find(source)?.groupValues?.get(1)
    }?.let { parseQuotedItems(it) }
    if (!keyedTags.isNullOrEmpty()) return summary to keyedTags.take(10)

    // 无 key 的裸数组：只取摘要之后的部分，避免摘要正文里的方括号被误读成标签
    val afterSummary = source.substringAfter(summary, "")
    val bareItems = Regex("""\[([^\[\]]*)]""").find(afterSummary)
        ?.groupValues?.get(1)
        ?.let { parseQuotedItems(it) }
        .orEmpty()
    if (bareItems.size >= FAVORITE_SALVAGE_MIN_TAGS && bareItems.all { looksLikeFavoriteTag(it) }) {
        return summary to bareItems.take(10)
    }
    return summary to emptyList()
}

/**
 * 从可能含 markdown / thinking 的原文里抽出所有顶层 JSON 对象（支持 `}{` 拼接）。
 */
internal fun extractTopLevelJsonObjects(raw: String): List<String> {
    var s = raw.trim()
    s = s.replace(Regex("<think>[\\s\\S]*?</think>"), "").trim()
    s = s.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trim()
    val out = ArrayList<String>()
    var i = 0
    while (i < s.length) {
        val start = s.indexOf('{', i)
        if (start < 0) break
        var depth = 0
        var arrayDepth = 0
        var inString = false
        var escape = false
        var quote = '"'
        var end = -1
        for (p in start..s.lastIndex) {
            val c = s[p]
            if (escape) { escape = false; continue }
            if (c == '\\' && inString) { escape = true; continue }
            if (!inString) {
                when (c) {
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0 && arrayDepth <= 0) {
                            end = p
                            break
                        }
                    }
                    '[' -> arrayDepth++
                    ']' -> arrayDepth--
                    '"', '\'' -> { inString = true; quote = c }
                }
            } else if (c == quote) {
                inString = false
            }
        }
        if (end < 0) {
            val last = s.lastIndexOf('}')
            if (last > start) out.add(s.substring(start, last + 1))
            break
        }
        out.add(s.substring(start, end + 1))
        i = end + 1
    }
    return out
}

/**
 * 端侧 OpenCL 常把摘要与标签拆成两个对象：`{"摘要":"…"}{"标签":[…]}`。
 * 只取第一个对象会得到空标签并走整条重试链；合并后再解析。
 */
internal fun mergeAdjacentFavoriteJsonObjects(raw: String): String? {
    val objects = extractTopLevelJsonObjects(raw)
    if (objects.size < 2) return null
    val merged = LinkedHashMap<String, JsonElement>()
    var parsed = 0
    for (piece in objects) {
        val obj = parseJsonObjectOrNull(sanitizeFavoriteJsonCandidate(piece)) ?: continue
        parsed++
        merged.putAll(obj)
    }
    if (parsed < 2 || merged.isEmpty()) return null
    return JsonObject(merged).toString()
}

/**
 * 「仅标签」路径的兜底打捞。
 *
 * 与 [salvageFavoriteResultFromRaw] 的关键差异：此路径没有摘要可当位置锚点，一旦允许无 key 的
 * 裸数组，正文里任何方括号片段都可能被当成标签。故只接受带 key 的数组，宁可返回空走原有重试。
 */
internal fun salvageFavoriteTagsOnlyFromRaw(raw: String): List<String> {
    val body = FAVORITE_TAGS_KEYS.firstNotNullOfOrNull { key ->
        Regex("""\\?"$key\\?"\s*:\s*\[([^\[\]]*)]""").find(raw)?.groupValues?.get(1)
    } ?: return emptyList()
    return parseQuotedItems(body).take(10)
}

/** 从数组内容里取出引号包裹的项；端侧单双引号混用，且常写成 \"项\"。 */
private fun parseQuotedItems(arrayBody: String): List<String> =
    Regex("""\\?["']([^"'\\]+)\\?["']""")
        .findAll(arrayBody)
        .map { it.groupValues[1].trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

/** 标签特征校验：短、且不含句读或 JSON 结构符，用于裸数组兜底时排除正文片段。 */
internal fun looksLikeFavoriteTag(candidate: String): Boolean {
    if (candidate.isBlank() || candidate.length > FAVORITE_TAG_MAX_CHARS) return false
    return !com.xmankevin.lightspot.data.insight.favorite.FavoriteTagCharset.containsIllegal(candidate)
}

/**
 * 收藏类结构化解析的结果埋点。
 *
 * 用途是回答两个问题：把 prompt 的 key 改成中文后，模型格式跑偏率是否真的下降；以及兜底打捞
 * 到底替我们挡下了多少次重试链。计数落在 [InferenceDiskLog]——logcat 每进程有配额，
 * 而这类事件恰好集中在推理高峰期，最容易被丢。
 *
 * 「一句话+标签」与「仅标签」分开计数：两者 prompt、输出长度、失败模式都不同，混在一起会把
 * 各自的跑偏率互相稀释，失去判断依据。
 */
internal object FavoriteParseMetrics {
    private const val TAG = "LightSpot/FavoriteParse"

    /** salvage / fail 时随日志落盘的原文长度：够看清模型写坏成什么样，又不至于把日志刷爆。 */
    private const val RAW_SNIPPET_MAX = 300

    enum class Outcome { STRICT, SALVAGE, FAIL }

    enum class Task(val label: String) {
        ONE_LINE("oneline"),
        TAGS_ONLY("tags_only"),
    }

    private class Counters {
        val strict = java.util.concurrent.atomic.AtomicInteger()
        val salvage = java.util.concurrent.atomic.AtomicInteger()
        val fail = java.util.concurrent.atomic.AtomicInteger()
    }

    private val counters = Task.entries.associateWith { Counters() }

    /**
     * @param keyStyle 命中的 key 语言，用于判断 prompt 改动是否被模型接受：cn / en / none
     * @param raw 模型原始输出；仅在非 strict 时截断落盘，用于事后归类格式跑偏模式
     */
    fun record(
        task: Task,
        outcome: Outcome,
        keyStyle: String,
        detail: String = "",
        raw: String? = null,
    ) {
        val c = counters.getValue(task)
        when (outcome) {
            Outcome.STRICT -> c.strict
            Outcome.SALVAGE -> c.salvage
            Outcome.FAIL -> c.fail
        }.incrementAndGet()
        val s = c.strict.get()
        val v = c.salvage.get()
        val f = c.fail.get()
        val total = s + v + f
        val strictRate = if (total > 0) s * 100.0 / total else 0.0
        val snippet = if (outcome != Outcome.STRICT && !raw.isNullOrBlank()) {
            " rawLen=${raw.length} rawSnippet=${raw.take(RAW_SNIPPET_MAX).replace('\n', ' ')}"
        } else {
            ""
        }
        val line = "favorite_parse task=${task.label} result=${outcome.name.lowercase()} keyStyle=$keyStyle " +
            "strict=$s salvage=$v fail=$f strictRate=${String.format(java.util.Locale.US, "%.1f", strictRate)}%" +
            (if (detail.isNotBlank()) " $detail" else "") + snippet
        val level = if (outcome == Outcome.STRICT) Log.INFO else Log.WARN
        if (level == Log.INFO) Log.i(TAG, line) else Log.w(TAG, line)
        InferenceDiskLog.mirror(level, TAG, line)
    }

    /** 判断模型实际用了哪种 key，用于观察 prompt 改动的接受度。 */
    fun keyStyleOf(obj: JsonObject): String = when {
        FAVORITE_SUMMARY_KEYS_CN.any { it in obj } || FAVORITE_TAGS_KEYS_CN.any { it in obj } -> "cn"
        "summary" in obj || "tags" in obj -> "en"
        else -> "none"
    }

    /** 原文里没有可解析对象时的 key 风格判断，用于 salvage / fail 路径。 */
    fun keyStyleOfRaw(raw: String): String = when {
        FAVORITE_SUMMARY_KEYS_CN.any { raw.contains("\"$it\"") } ||
            FAVORITE_TAGS_KEYS_CN.any { raw.contains("\"$it\"") } -> "cn"
        raw.contains("\"summary\"") || raw.contains("\"tags\"") -> "en"
        else -> "none"
    }

    internal fun resetForTest() {
        counters.values.forEach {
            it.strict.set(0)
            it.salvage.set(0)
            it.fail.set(0)
        }
    }
}

/**
 * 端侧结构化输出偶尔会在中文 summary 内沿用自然写法 `"关键词"`，严格 JSON 会因此解析失败。
 * 仅在字符串内部、且引号后面不是 JSON 结构分隔符时转义，不改变字段、数组或正常 JSON。
 */
internal fun repairUnescapedQuotesInJsonStrings(jsonStr: String): String {
    val out = StringBuilder(jsonStr.length + 8)
    val containers = ArrayDeque<Char>()
    var inString = false
    var stringIsObjectKey = false
    var escape = false
    var previousNonWhitespace: Char? = null
    for (i in jsonStr.indices) {
        val c = jsonStr[i]
        if (!inString) {
            out.append(c)
            when (c) {
                '{', '[' -> containers.addLast(c)
                '}', ']' -> if (containers.isNotEmpty()) containers.removeLast()
                '"' -> {
                    stringIsObjectKey = containers.lastOrNull() == '{' &&
                        (previousNonWhitespace == null || previousNonWhitespace == '{' || previousNonWhitespace == ',')
                    inString = true
                }
            }
            if (!c.isWhitespace()) previousNonWhitespace = c
            continue
        }
        if (escape) {
            out.append(c)
            escape = false
            continue
        }
        if (c == '\\') {
            out.append(c)
            escape = true
            continue
        }
        if (c == '"') {
            val nextStructural = jsonStr
                .asSequence()
                .drop(i + 1)
                .firstOrNull { !it.isWhitespace() }
                ?.let { next ->
                    if (stringIsObjectKey) {
                        next == ':'
                    } else {
                        next == ',' || next == '}' || next == ']'
                    }
                }
                ?: true
            if (nextStructural) {
                out.append(c)
                inString = false
                previousNonWhitespace = c
            } else {
                out.append("\\\"")
            }
            continue
        }
        out.append(c)
    }
    return out.toString()
}

/**
 * 比较两个模型路径是否等价。
 * 先做字符串直比，再尝试 canonical 路径比较，避免同一模型因软链/别名路径不一致而被误判为「需重载」。
 */
internal fun areModelPathsEquivalent(currentPath: String?, targetPath: String?): Boolean {
    if (currentPath.isNullOrBlank() || targetPath.isNullOrBlank()) return false
    if (currentPath == targetPath) return true
    return runCatching {
        java.io.File(currentPath).canonicalFile.absolutePath ==
            java.io.File(targetPath).canonicalFile.absolutePath
    }.getOrDefault(false)
}

internal data class TopicClassificationQualityResult(
    val accepted: Boolean,
    val reason: String,
)

internal fun normalizeTopicClassificationLines(raw: String, inputTags: List<String>): List<String> =
    raw.lines()
        .map { line ->
            var s = line.trim()
            s = s.replace(Regex("^[-–—•*]+\\s*"), "").trim()
            s = s.replace(Regex("^[\\d.]+[).、]?\\s*"), "").trim()
            for (sep in listOf("：", ": ", " - ", " → ")) {
                val idx = s.indexOf(sep)
                if (idx > 0) {
                    val before = s.substring(0, idx).trim()
                    val after = s.substring(idx + sep.length).trim()
                    if (after.isNotBlank() && inputTags.any { it.equals(before, ignoreCase = true) }) {
                        s = after
                        break
                    }
                }
            }
            s.trim()
        }
        .dropWhile { it.isBlank() }
        .dropLastWhile { it.isBlank() }

internal fun evaluateTopicClassificationQuality(batchSize: Int, topics: List<String>): TopicClassificationQualityResult {
    if (batchSize <= 0) return TopicClassificationQualityResult(true, "empty_batch")
    if (topics.size < batchSize) return TopicClassificationQualityResult(false, "insufficient_lines")
    val sampled = topics.take(batchSize)
    val suspiciousCount = sampled.count { topic ->
        val t = topic.trim()
        t.isBlank() ||
            (t.length >= 12 && t.toSet().size <= 2) ||
            t.contains(Regex("[！!？?]{3,}")) ||
            (t.count { it.isLetterOrDigit() } == 0 && t.length >= 10)
    }
    if (suspiciousCount > (batchSize / 3).coerceAtLeast(1)) {
        return TopicClassificationQualityResult(false, "too_many_suspicious_lines")
    }
    val otherCount = sampled.count { it.trim() == "其他" }
    if (batchSize >= 6 && otherCount * 100 / batchSize >= 90) {
        return TopicClassificationQualityResult(false, "too_many_others")
    }
    val maxSame = sampled.groupingBy { it.trim() }.eachCount().values.maxOrNull() ?: 0
    if (batchSize >= 8 && maxSame * 100 / batchSize >= 90) {
        return TopicClassificationQualityResult(false, "dominant_single_topic")
    }
    return TopicClassificationQualityResult(true, "ok")
}
