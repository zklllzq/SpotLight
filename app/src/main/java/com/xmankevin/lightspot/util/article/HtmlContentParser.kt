package com.xmankevin.lightspot.util.article
import org.jsoup.Jsoup

/** 内容块：文本或图片 */
sealed class ContentBlock {
    data class Text(val value: String) : ContentBlock()
    data class Image(val url: String) : ContentBlock()
}

/**
 * 解析 HTML 内容，按顺序提取文本与图片，使插图出现在关联内容处。
 * 过滤 script、style、code 等不应显示的内容。
 */
fun parseHtmlContent(html: String): List<ContentBlock> {
    if (html.isBlank()) return emptyList()
    val cleaned = cleanHtml(html)
    val blocks = mutableListOf<ContentBlock>()
    val imgRegex = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    var lastEnd = 0
    imgRegex.findAll(cleaned).forEach { match ->
        val url = match.groupValues.getOrNull(1)?.takeIf { it.startsWith("http") } ?: return@forEach
        val before = cleaned.substring(lastEnd, match.range.first)
        val text = extractCleanText(before)
        if (text.isNotEmpty()) {
            splitIntoParagraphs(text).forEach { para ->
                if (para.isNotBlank() && !looksLikeCode(para)) blocks.add(ContentBlock.Text(para.trim()))
            }
        }
        blocks.add(ContentBlock.Image(url))
        lastEnd = match.range.last + 1
    }
    val after = cleaned.substring(lastEnd)
    val afterText = extractCleanText(after)
    if (afterText.isNotEmpty()) {
        splitIntoParagraphs(afterText).forEach { para ->
            if (para.isNotBlank() && !looksLikeCode(para)) blocks.add(ContentBlock.Text(para.trim()))
        }
    }
    if (blocks.isEmpty()) {
        val plain = extractCleanText(cleaned)
        if (plain.isNotEmpty()) {
            splitIntoParagraphs(plain).forEach { para ->
                if (para.isNotBlank()) blocks.add(ContentBlock.Text(para.trim()))
            }
        }
    }
    return blocks
}

/** 移除 script、style、pre、code 等标签，避免显示代码 */
private fun cleanHtml(html: String): String {
    val doc = Jsoup.parse(html)
    doc.select("script, style, pre, code, noscript, svg, iframe, figure, figcaption").remove()
    // 移除常见包裹图片的元数据容器
    doc.select("div.image-caption, div.caption, span.caption, div[class*=caption], div[class*=credit]").remove()
    var body = doc.body().html()
    // 移除类似 JSON/XML 的块
    body = Regex("""<[a-z]+[^>]*>\s*\{[^}]*\}\s*</[a-z]+>""", RegexOption.IGNORE_CASE).replace(body, "")
    // 移除内联样式/属性的残留
    body = Regex("""\s*(class|id|style|data-[a-z-]+)\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE).replace(body, "")
    return body
}

/** 提取纯文本，保留段落结构，过滤代码 */
private fun extractCleanText(html: String): String {
    val doc = Jsoup.parse(html)
    val paragraphs = doc.select("p, div, h1, h2, h3, li").takeIf { it.isNotEmpty() }?.map { it.text().trim() }?.filter { it.isNotEmpty() }
        ?: listOf(doc.text().trim())
    var text = paragraphs.joinToString("\n\n") { it.replace(Regex("\\s+"), " ") }
    if (text.isBlank()) text = doc.text().replace(Regex("\\s+"), " ").trim()
    return text.lines()
        .map { it.trim() }
        .filterNot { line ->
            line.isBlank() ||
            line.length > 150 && line.count { it in "{}[]();," } > 5 ||
            line.startsWith("{") || line.startsWith("[") || line.startsWith("<") ||
            line.startsWith("function") || line.startsWith("var ") ||
            line.startsWith("const ") || line.startsWith("import ") ||
            line.contains("<?xml") || line.contains("<!DOCTYPE") ||
            line.contains("data:image") || (line.contains("src=") && line.contains("img")) ||
            line.contains("base64,") || (line.contains("style=") && line.contains("px")) ||
            line.contains("class=") || line.contains("id=\"") || line.contains("data-") ||
            Regex("""\d+px\s*[;}]""").containsMatchIn(line) ||
            Regex("""width\s*[:=]\s*\d+|height\s*[:=]\s*\d+""", RegexOption.IGNORE_CASE).containsMatchIn(line) && line.length < 80 ||
            looksLikeCode(line)
        }
        .joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

/** 判断是否像代码/属性等不应显示的内容 */
private fun looksLikeCode(s: String): Boolean {
    val t = s.trim()
    if (t.length < 3) return false
    if (t.matches(Regex("""^[\s\w\-_=.%;:(){}[\]"'/,]*$""")) && t.count { it == '=' } >= 2 && t.length < 120) return true
    if (Regex("""\b(class|id|style|src|href|data-)\s*[:=]""", RegexOption.IGNORE_CASE).containsMatchIn(t)) return true
    return false
}

/** 按段落拆分：双换行、句号后换行 */
private fun splitIntoParagraphs(text: String): List<String> {
    return text
        .split(Regex("(\n\\s*){2,}|(?<=[。！？.!?])\\s*\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}
