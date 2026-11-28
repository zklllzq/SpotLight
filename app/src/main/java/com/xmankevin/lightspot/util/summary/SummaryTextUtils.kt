package com.xmankevin.lightspot.util.summary
/**
 * 去除大模型输出中的 Markdown 格式符号（如 **粗体**、*斜体*），避免在摘要卡片中直接显示。
 */
fun sanitizeSummaryMarkdown(text: String): String {
    if (text.isBlank()) return text
    return text
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")  // **粗体**
        .replace(Regex("\\*(.+?)\\*"), "$1")        // *斜体*
        .replace(Regex("__(.+?)__"), "$1")          // __粗体__
        .replace(Regex("_(.+?)_"), "$1")            // _斜体_
        .replace(Regex("`([^`]+)`"), "$1")          // `代码`
        .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "") // # 标题
        .replace("**", "")
        .replace("*", "")
        .replace("__", "")
        .trim()
}

/** 去掉行首序号（如 1. 2. 一、二、），避免在摘要卡片中显示。 */
fun stripLeadingOrdinal(line: String): String {
    if (line.isBlank()) return line
    return line
        .replaceFirst(Regex("^\\d+[.．]\\s*"), "")
        .replaceFirst(Regex("^[一二三四五六七八九十]+[.．、]\\s*"), "")
        .trim()
}
