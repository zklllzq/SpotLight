package com.xmankevin.lightspot.data.llm.translate

/**
 * 云端整篇翻译的 user prompt 模板：纯文本 / HTML / 链接占位三种输入形态，
 * 统一「标题一行 + 正文」输出约定。纯字符串拼接；system prompt 与重试链留在 [TranslationRunner]。
 */

internal fun targetLanguageDisplayName(targetLanguageTag: String): String = when (targetLanguageTag.lowercase()) {
    "zh" -> "简体中文"
    "en" -> "英文"
    else -> "简体中文"
}

internal fun plainTranslateUserPrompt(title: String, bodyPlainText: String, targetLanguageTag: String): String {
    val targetLangName = targetLanguageDisplayName(targetLanguageTag)
    val prompt = """请将以下文章的标题和正文翻译成$targetLangName。保持标题单独一行，正文从下一行开始。不要添加任何解释或前缀，严格按以下格式输出：
标题翻译结果
正文翻译结果（可多段）"""
    val input = "标题：$title\n\n正文：\n${bodyPlainText.take(12000)}"
    return "$prompt\n\n$input"
}

internal fun htmlTranslateUserPrompt(title: String, bodyHtml: String, targetLanguageTag: String): String {
    val targetLangName = targetLanguageDisplayName(targetLanguageTag)
    val prompt = """请将以下文章的标题和正文翻译成$targetLangName。
重要：正文为 HTML 格式。翻译文本内容时，必须原样保留所有 HTML 标签（如 <strong>、<b>、<em>、<i>、<span style="...">、<a href="..."> 等）及其位置、属性，只翻译标签内的文本。
**段落与层级**：输出的顶层块级结构（段落数大致对应的 <p>...</p>、<div>…</div> 或 <h*> 等分段）必须与输入 HTML **一致**。禁止合并多个原文段落为一个 <p>，禁止删减用于分段的闭合标签以致排版变成「一整坨」；若输入有多段 `<p>`，译文应有多段 `<p>`（内容已译，标签结构保留）。
禁止在段落标签 <p> 的开标签之后输出裸的小写 p 或 pp（及紧跟空白），例如不得输出「<p>p 译文」「<p>pp 译文」；<p> 后应直接接译文正文或内联标签。
保持标题单独一行，正文从下一行开始，正文输出为完整 HTML。不要添加任何解释或前缀，严格按以下格式输出：
标题翻译结果
正文 HTML（保留所有标签，仅翻译文本内容）"""
    val input = "标题：$title\n\n正文 HTML：\n${bodyHtml.take(14000)}"
    return "$prompt\n\n$input"
}

internal fun placeholderTranslateUserPrompt(
    title: String,
    bodyWithPlaceholders: String,
    targetLanguageTag: String,
): String {
    val targetLangName = targetLanguageDisplayName(targetLanguageTag)
    val prompt = """请将以下文章的标题和正文翻译成$targetLangName。保持标题单独一行，正文从下一行开始。
翻译全部可见文字（含原文中作为超链接显示的词语）。保留空行分段。不要输出 HTML 标签，不要输出方括号占位符。
不要添加任何解释或前缀，严格按以下格式输出：
标题翻译结果
正文翻译结果（可多段）"""
    val input = "标题：$title\n\n正文：\n${bodyWithPlaceholders.take(12000)}"
    return "$prompt\n\n$input"
}
