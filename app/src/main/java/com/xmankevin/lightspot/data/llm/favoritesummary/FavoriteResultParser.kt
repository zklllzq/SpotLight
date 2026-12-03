package com.xmankevin.lightspot.data.llm.favoritesummary

import android.util.Log
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.insight.favorite.filterFavoriteTagsExcludingHidden
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.llm.extractJsonObjectFromRaw
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

/**
 * 收藏「一句话 + 标签」/「仅标签」LLM 原文的解析层：严格 JSON → 原文捞回（salvage）→ 失败计量。
 * 端侧走 [parseFavoriteOneLineResult] / [parseFavoriteTagsOnlyResult]（含 merge / sanitize / salvage 兜底），
 * 云端走 [parseCloudFavoriteOneLine] / [parseCloudFavoriteTagsOnly]（仅剥围栏 + 输出守卫）。
 * 不触碰引擎与重试链；重试链留在 [FavoriteSummaryRunner]。
 */

internal fun parseFavoriteTagsOnlyResult(raw: String, hiddenTags: Set<String> = emptySet()): Result<List<String>> {
    val prepared = repairFavoriteFullwidthFieldSplit(raw)
    val jsonStr = mergeAdjacentFavoriteJsonObjects(prepared)
        ?: extractJsonObjectFromRaw(prepared)
        ?: run {
            if (BuildConfig.DEBUG) Log.w(TAG, "parseFavoriteTagsOnlyResult: no JSON object found, raw=${raw.take(500)}")
            return salvageFavoriteTagsOnlyResult(raw, hiddenTags, "no_json_object")
                ?: failFavoriteTagsOnlyParse("端侧解析失败", "no_json_object", raw)
        }
    val sanitized = sanitizeFavoriteJsonCandidate(jsonStr)
    return try {
        val obj = parseJsonObjectOrNull(sanitized) ?: throw IllegalArgumentException("not a JSON object")
        val tags = filterFavoriteTagsExcludingHidden(extractFavoriteTagsFromJson(obj), hiddenTags)
        if (tags.isEmpty()) {
            return salvageFavoriteTagsOnlyResult(raw, hiddenTags, "tags_empty")
                ?: failFavoriteTagsOnlyParse("tags empty", "tags_empty", raw)
        }
        FavoriteParseMetrics.record(
            FavoriteParseMetrics.Task.TAGS_ONLY,
            FavoriteParseMetrics.Outcome.STRICT,
            FavoriteParseMetrics.keyStyleOf(obj),
            "tags=${tags.size}",
        )
        Result.success(tags)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) Log.w(TAG, "parseFavoriteTagsOnlyResult: parse error, jsonStr=${jsonStr.take(300)}", e)
        salvageFavoriteTagsOnlyResult(raw, hiddenTags, "json_syntax")
            ?: failFavoriteTagsOnlyParse("端侧解析失败", "json_syntax", raw)
    }
}

/** 「仅标签」的兜底：只认带 key 的数组，避免把正文碎片当标签（此路径没有摘要可作位置锚点）。 */
internal fun salvageFavoriteTagsOnlyResult(
    raw: String,
    hiddenTags: Set<String>,
    cause: String,
): Result<List<String>>? {
    val tags = salvageFavoriteTagsOnlyFromRaw(raw)
    if (tags.isEmpty()) return null
    val kept = filterFavoriteTagsExcludingHidden(tags, hiddenTags)
    if (kept.isEmpty()) return null
    FavoriteParseMetrics.record(
        FavoriteParseMetrics.Task.TAGS_ONLY,
        FavoriteParseMetrics.Outcome.SALVAGE,
        FavoriteParseMetrics.keyStyleOfRaw(raw),
        "cause=$cause tags=${kept.size}",
        raw = raw,
    )
    return Result.success(kept)
}

internal fun failFavoriteTagsOnlyParse(message: String, cause: String, raw: String): Result<List<String>> {
    FavoriteParseMetrics.record(
        FavoriteParseMetrics.Task.TAGS_ONLY,
        FavoriteParseMetrics.Outcome.FAIL,
        FavoriteParseMetrics.keyStyleOfRaw(raw),
        "cause=$cause",
        raw = raw,
    )
    return Result.failure(RuntimeException(message))
}

internal fun parseFavoriteOneLineResult(raw: String, hiddenTags: Set<String> = emptySet()): Result<Pair<String, List<String>>> {
    val prepared = repairEscapedFavoriteFieldBoundary(repairFavoriteFullwidthFieldSplit(raw))
    val jsonStr = mergeAdjacentFavoriteJsonObjects(prepared)
        ?: extractJsonObjectFromRaw(prepared)
        ?: run {
            if (BuildConfig.DEBUG) Log.w(TAG, "parseFavoriteOneLineResult: no JSON object found, raw=${raw.take(500)}")
            return salvageFavoriteOneLineResult(raw, hiddenTags, "no_json_object")
                ?: failFavoriteParse("端侧解析失败", "no_json_object", raw)
        }
    val sanitized = sanitizeFavoriteJsonCandidate(jsonStr)
    return try {
        val obj = parseJsonObjectOrNull(sanitized) ?: throw IllegalArgumentException("not a JSON object")
        val summary = extractFavoriteSummaryFromJson(obj)
            ?: return salvageFavoriteOneLineResult(raw, hiddenTags, "missing_summary")
                ?: failFavoriteParse("端侧返回格式异常：缺少 summary", "missing_summary", raw)
        val tags = filterFavoriteTagsExcludingHidden(extractFavoriteTagsFromJson(obj), hiddenTags)
        if (tags.isEmpty()) {
            salvageFavoriteOneLineResult(prepared, hiddenTags, "tags_empty")?.let { return it }
        }
        FavoriteParseMetrics.record(
            FavoriteParseMetrics.Task.ONE_LINE,
            FavoriteParseMetrics.Outcome.STRICT,
            FavoriteParseMetrics.keyStyleOf(obj),
            "tags=${tags.size}",
        )
        Result.success(stripFavoriteWordCountTail(summary) to tags)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) Log.w(TAG, "parseFavoriteOneLineResult: parse error, jsonStr=${jsonStr.take(300)}", e)
        salvageFavoriteOneLineResult(raw, hiddenTags, "json_syntax")
            ?: failFavoriteParse("端侧解析失败", "json_syntax", raw)
    }
}

/**
 * 结构化解析失败后的兜底：内容完好但 JSON 语法坏掉时，直接从原文捞回摘要与标签，
 * 避免为一个纯格式问题付出整条重试链的代价（实测 26 秒起，最坏 172 秒）。
 * 捞不到可信内容时返回 null，由调用方按原有失败路径处理。
 */
internal fun salvageFavoriteOneLineResult(
    raw: String,
    hiddenTags: Set<String>,
    cause: String,
): Result<Pair<String, List<String>>>? {
    val (summary, tags) = salvageFavoriteResultFromRaw(raw) ?: return null
    val kept = filterFavoriteTagsExcludingHidden(tags, hiddenTags)
    FavoriteParseMetrics.record(
        FavoriteParseMetrics.Task.ONE_LINE,
        FavoriteParseMetrics.Outcome.SALVAGE,
        FavoriteParseMetrics.keyStyleOfRaw(raw),
        "cause=$cause tags=${kept.size}",
        raw = raw,
    )
    return Result.success(stripFavoriteWordCountTail(summary) to kept)
}

internal fun failFavoriteParse(message: String, cause: String, raw: String): Result<Pair<String, List<String>>> {
    FavoriteParseMetrics.record(
        FavoriteParseMetrics.Task.ONE_LINE,
        FavoriteParseMetrics.Outcome.FAIL,
        FavoriteParseMetrics.keyStyleOfRaw(raw),
        "cause=$cause",
        raw = raw,
    )
    return Result.failure(RuntimeException(message))
}

internal fun parseCloudFavoriteOneLine(
    raw: String,
    title: String,
    hiddenTags: Set<String>,
): Result<Pair<String, List<String>>> {
    val jsonStr = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val obj = parseJsonObjectOrNull(jsonStr)
        ?: return Result.failure(RuntimeException("收藏摘要 JSON 解析失败"))
    val summary = extractFavoriteSummaryFromJson(obj)
        ?: return Result.failure(RuntimeException("Missing or empty summary"))
    val tags = filterFavoriteTagsExcludingHidden(extractFavoriteTagsFromJson(obj), hiddenTags)
    return ContentOutputGuard.validateFavoriteSummaryResult(summary, tags, title)
}

internal fun parseCloudFavoriteTagsOnly(raw: String, hiddenTags: Set<String>): Result<List<String>> {
    val jsonStr = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val obj = parseJsonObjectOrNull(jsonStr)
        ?: return Result.failure(RuntimeException("收藏标签 JSON 解析失败"))
    val tags = filterFavoriteTagsExcludingHidden(extractFavoriteTagsFromJson(obj), hiddenTags)
    return ContentOutputGuard.validateFavoriteTagsOnly(tags)
}
