package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser

/**
 * 客户端渲染空壳页里「已经随页面带下来的现成文章数据」怎么认、怎么取。
 *
 * 只认两类带标签的来源，禁止猜任意脚本：
 * 1. JSON-LD（`application/ld+json`）里文章 / 帖子类节点的 `articleBody`（帖子类没有时取 `text`）；
 * 2. 状态块：`script[type=application/json]`（含 `__NEXT_DATA__`）与纯 JSON 的 `window.__NUXT__ = {...}`，
 *    按「字段名像正文 + 值是带段落标签的 HTML + 去标签后够长」取最长一份。
 *
 * 取到的只是 HTML 片段，仍交给 [ArticleContentNormalizer] 与 [ArticleContentQualityGate]，
 * 本策略不判质量、不落盘。拿不到返回 null，由调用方交浏览器渲染。
 */
object EmbeddedArticleDataPolicy {

    /** 去标签后至少这么长才算一篇正文，避免把摘要/导语当全文。 */
    const val MinPlainTextChars = 600

    private const val MaxJsonDepth = 40
    private const val MaxVisitedNodes = 200_000
    private const val NuxtAssignment = "window.__NUXT__"

    private val ArticleTypeSuffixes = listOf("Article", "Posting", "Report")

    private val BodyKeys = setOf(
        "articlebody",
        "content",
        "contenthtml",
        "content_html",
        "body",
        "bodyhtml",
        "html",
        "richtext",
        "post_content",
        "text",
    )

    private val BlockTagRegex = Regex("<(p|h[1-6]|li|blockquote|pre|figure)[\\s>]", RegexOption.IGNORE_CASE)

    /** 整页 Document 里按「JSON-LD → 状态块」顺序取现成正文 HTML；不修改 [doc]。 */
    fun extractHtml(doc: Document): String? {
        fromJsonLd(doc)?.let { return it }
        return fromStateBlobs(doc)
    }

    private fun fromJsonLd(doc: Document): String? = declaredBody(doc)?.html

    /** 页面声明的正文：[html] 已分段可直接解析；[plainText] 去标签、解实体，用于比对字数与开头。 */
    class DeclaredBody(val html: String, val plainText: String)

    /**
     * 页面在 JSON-LD 里自己声明的正文（纯文本或带段落标签的 HTML 都收）；取最长一份，不足 [MinPlainTextChars] 返回 null。
     * 论坛帖子页（`DiscussionForumPosting`）声明的是首帖正文。
     */
    fun declaredBody(doc: Document): DeclaredBody? {
        var best: DeclaredBody? = null
        for (script in doc.select("script[type=application/ld+json]")) {
            val root = parseOrNull(script.data()) ?: continue
            for (node in jsonLdNodes(root)) {
                if (!isArticleNode(node)) continue
                val raw = declaredBodyField(node, "articleBody") ?: declaredBodyField(node, "text") ?: continue
                val html = toParagraphHtml(raw)
                val plain = Jsoup.parseBodyFragment(html).text()
                if (plain.length >= MinPlainTextChars && plain.length > (best?.plainText?.length ?: 0)) {
                    best = DeclaredBody(html, plain)
                }
            }
        }
        return best
    }

    private fun declaredBodyField(node: JsonObject, key: String): String? =
        (node[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun jsonLdNodes(root: JsonElement): List<JsonObject> = when (root) {
        is JsonObject -> {
            val graph = root["@graph"] as? JsonArray
            if (graph != null) graph.filterIsInstance<JsonObject>() + root else listOf(root)
        }
        is JsonArray -> root.filterIsInstance<JsonObject>()
        else -> emptyList()
    }

    private fun isArticleNode(node: JsonObject): Boolean {
        val types = when (val t = node["@type"]) {
            is JsonPrimitive -> listOf(t.content)
            is JsonArray -> t.filterIsInstance<JsonPrimitive>().map { it.content }
            else -> emptyList()
        }
        return types.any { type -> ArticleTypeSuffixes.any { type.endsWith(it) } }
    }

    private fun fromStateBlobs(doc: Document): String? {
        var best: String? = null
        var bestLen = 0
        fun consider(root: JsonElement?) {
            root ?: return
            val found = longestBodyHtml(root) ?: return
            val len = plainTextLength(found)
            if (len >= MinPlainTextChars && len > bestLen) {
                best = found
                bestLen = len
            }
        }
        for (script in doc.select("script[type=application/json]")) {
            consider(parseOrNull(script.data()))
        }
        for (script in doc.select("script:not([src])")) {
            val data = script.data()
            val at = data.indexOf(NuxtAssignment)
            if (at < 0) continue
            consider(parseOrNull(nuxtJsonLiteral(data, at)))
        }
        return best
    }

    /** `window.__NUXT__=` 之后若是纯 JSON 对象字面量才取；函数包装形式（IIFE）直接放弃。 */
    private fun nuxtJsonLiteral(script: String, assignmentAt: Int): String? {
        val eq = script.indexOf('=', assignmentAt + NuxtAssignment.length)
        if (eq < 0) return null
        val start = script.indexOf('{', eq)
        if (start < 0 || script.substring(eq + 1, start).isNotBlank()) return null
        val end = script.lastIndexOf('}')
        if (end <= start) return null
        return script.substring(start, end + 1)
    }

    private fun longestBodyHtml(root: JsonElement): String? {
        var best: String? = null
        var bestLen = 0
        var visited = 0
        fun walk(element: JsonElement, depth: Int) {
            if (depth > MaxJsonDepth || visited++ > MaxVisitedNodes) return
            when (element) {
                is JsonObject -> element.forEach { (key, value) ->
                    if (value is JsonPrimitive && value.isString && key.lowercase() in BodyKeys) {
                        val text = value.content
                        if (BlockTagRegex.containsMatchIn(text)) {
                            val len = plainTextLength(text)
                            if (len > bestLen) {
                                best = text
                                bestLen = len
                            }
                        }
                    } else {
                        walk(value, depth + 1)
                    }
                }
                is JsonArray -> element.forEach { walk(it, depth + 1) }
                else -> Unit
            }
        }
        walk(root, 0)
        return best
    }

    /**
     * JSON-LD 的 articleBody 多为纯文本：按空行/换行拆段，已带段落标签的原样保留。
     * 纯文本里常见站点已转好的实体（`&amp;` / `&#8217;`），先解再转义，避免显示成字面量。
     */
    private fun toParagraphHtml(raw: String): String {
        if (BlockTagRegex.containsMatchIn(raw)) return raw
        return raw.split(Regex("\\r?\\n+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(separator = "") { "<p>${escapeHtml(Parser.unescapeEntities(it, false))}</p>" }
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun plainTextLength(html: String): Int = Jsoup.parseBodyFragment(html).text().length

    private fun parseOrNull(text: String?): JsonElement? {
        val body = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { LightSpotJsonEngine.shared.parseToJsonElement(body) }.getOrNull()
    }
}
