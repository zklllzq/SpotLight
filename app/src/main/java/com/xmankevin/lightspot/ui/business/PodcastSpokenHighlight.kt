package com.xmankevin.lightspot.ui.business

/**
 * 当前高亮段里，已经播完的字数。
 * 没有逐字时间时返回 null，调用方保持整段高亮，禁止按字数估算。
 */
fun podcastSpokenCharCount(charEndTimesMs: List<Long>?, positionInLineMs: Long): Int? {
    if (charEndTimesMs.isNullOrEmpty()) return null
    val spoken = charEndTimesMs.indexOfFirst { it > positionInLineMs }
    return if (spoken < 0) charEndTimesMs.size else spoken
}
