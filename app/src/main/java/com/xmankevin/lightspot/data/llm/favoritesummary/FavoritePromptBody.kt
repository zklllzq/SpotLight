package com.xmankevin.lightspot.data.llm.favoritesummary

/** 收藏 / 速览正文进 prompt 前的清洗：去换行、Markdown 链接、URL、责编 / 来源 / 下载 App 尾巴。 */
internal fun sanitizeFavoriteInput(raw: String): String {
    var s = raw.replace("\n", " ")
    s = s.replace(Regex("""\[[^\]]*]\([^)]*\)"""), " ")
    s = s.replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("""(责任编辑[:：]?\S+|来源[:：]?\S+|下载[^。！？\n]{0,30}App)""", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("""\s+"""), " ").trim()
    return s
}

/** 端侧 AI 收藏 / AI 速览正文进 prompt 的统一上限：清洗后 >800 字取 800，否则最多 1500。 */
internal fun capFavoriteStylePromptBody(raw: String): String {
    val input = sanitizeFavoriteInput(raw)
    return if (input.length > 800) input.take(800) else input.take(1500)
}
