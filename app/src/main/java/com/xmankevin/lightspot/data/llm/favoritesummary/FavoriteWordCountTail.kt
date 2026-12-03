package com.xmankevin.lightspot.data.llm.favoritesummary

/** 去掉收藏一句话末尾的字数标注。不改中间正文。 */
internal fun stripFavoriteWordCountTail(summary: String): String {
    val pattern = Regex(
        """\s*[（(]\s*(?:字数|word\s*count)\s*[:：]\s*\d+\s*[）)]\s*$""",
        RegexOption.IGNORE_CASE,
    )
    return summary.replace(pattern, "").trimEnd()
}
