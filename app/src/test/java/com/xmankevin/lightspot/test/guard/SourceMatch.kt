package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.lexer.KotlinLexer
import org.jetbrains.kotlin.lexer.KtTokens
import java.util.concurrent.ConcurrentHashMap

/**
 * 源码断言按 Kotlin 词法单元判定，替代对源码文本的 `contains`：
 * - [hasCode]：只在代码里找；空白 / 换行不影响，字符串字面量里的同名文字不算命中。首尾词法单元按后缀 / 前缀匹配，保留子串语义。
 * - [hasText]：只在字符串字面量内容里找（文案、日志 tag、存储键）。
 * 片段（`substringAfter` / [KotlinAst.functionTail] 截出的窗口）先回到最近显式读过的完整源码定位，按完整源码的词法取区间，切在字符串中间也不会把代码与字符串认反；
 * 全树扫描（`bulk`）只登记不进最近列表，其逐行片段单独分析。
 */
object SourceMatch {

    internal enum class Kind { CODE, STR }

    /** [inLiteral]：位于某个字符串字面量引号之间（含模板）。 */
    internal class Tok(val kind: Kind, val text: String, val start: Int, val end: Int, val inLiteral: Boolean)

    private val registered = ConcurrentHashMap.newKeySet<String>()
    private val lexCache = ConcurrentHashMap<String, List<Tok>>()
    private val fragmentCache = ConcurrentHashMap<String, List<Tok>>()
    private val recent = java.util.concurrent.ConcurrentLinkedDeque<String>()
    private const val RecentLimit = 24

    /** 读源入口（[KotlinAst.codeOnly]、族拼接）登记完整源码，供片段回溯；[bulk] 为全树扫描，不进最近列表。 */
    fun register(fullSource: String, bulk: Boolean = false): String {
        if (fullSource.length <= 64) return fullSource
        registered.add(fullSource)
        if (!bulk) {
            recent.remove(fullSource)
            recent.addFirst(fullSource)
            while (recent.size > RecentLimit) recent.pollLast()
        }
        return fullSource
    }

    internal fun lex(text: String): List<Tok> = lexCache.getOrPut(text) {
        val lexer = KotlinLexer()
        lexer.start(text)
        val out = ArrayList<Tok>()
        var inLiteral = false
        var templateDepth = 0
        while (lexer.tokenType != null) {
            val type = lexer.tokenType
            if (type != KtTokens.WHITE_SPACE && type !in KtTokens.COMMENTS) {
                val kind = if (type == KtTokens.REGULAR_STRING_PART || type == KtTokens.ESCAPE_SEQUENCE) Kind.STR else Kind.CODE
                when {
                    type == KtTokens.OPEN_QUOTE && !inLiteral -> {
                        out += Tok(kind, lexer.tokenText, lexer.tokenStart, lexer.tokenEnd, false)
                        inLiteral = true
                        templateDepth = 0
                    }
                    type == KtTokens.CLOSING_QUOTE && inLiteral && templateDepth == 0 -> {
                        inLiteral = false
                        out += Tok(kind, lexer.tokenText, lexer.tokenStart, lexer.tokenEnd, false)
                    }
                    else -> {
                        if (inLiteral && type == KtTokens.LONG_TEMPLATE_ENTRY_START) templateDepth++
                        if (inLiteral && type == KtTokens.LONG_TEMPLATE_ENTRY_END) templateDepth--
                        out += Tok(kind, lexer.tokenText, lexer.tokenStart, lexer.tokenEnd, inLiteral)
                    }
                }
            }
            lexer.advance()
        }
        out
    }

    /** 尾逗号是纯格式：紧贴 `)` / `]` / `>` 前的逗号，任一侧多出来都可跳过。 */
    private val TrailingCommaClosers = setOf(")", "]", ">")

    private fun List<Tok>.isTrailingComma(i: Int): Boolean =
        this[i].kind == Kind.CODE && this[i].text == "," && getOrNull(i + 1)?.text in TrailingCommaClosers

    /** 片段的词法单元：能在完整源码里定位就按完整源码切区间，否则单独分析。 */
    internal fun tokensOf(fragment: String): List<Tok> = fragmentCache.getOrPut(fragment) { locateTokens(fragment) }

    private fun locateTokens(fragment: String): List<Tok> {
        if (fragment in registered) return lex(fragment)
        val full = recent.firstOrNull { it.length > fragment.length && it.contains(fragment) }
            ?: return lex(fragment)
        val from = full.indexOf(fragment)
        val to = from + fragment.length
        return lex(full).filter { it.end > from && it.start < to }.map { tok ->
            val s = maxOf(tok.start, from)
            val e = minOf(tok.end, to)
            if (s == tok.start && e == tok.end) tok else Tok(tok.kind, full.substring(s, e), s, e, tok.inLiteral)
        }
    }

    private val tokenIndex = java.util.Collections.synchronizedMap(java.util.IdentityHashMap<List<Tok>, Map<String, List<Int>>>())

    private fun indexOf(tokens: List<Tok>): Map<String, List<Int>> =
        tokenIndex.getOrPut(tokens) { tokens.indices.groupBy { tokens[it].text } }

    internal fun matches(haystack: List<Tok>, needle: List<Tok>): Boolean {
        if (needle.isEmpty()) return true
        if (needle.size == 1) {
            val n = needle[0]
            return haystack.any { it.kind == n.kind && it.text.contains(n.text) }
        }
        val first = needle[0]
        val candidates: Iterable<Int> = if (needle.size >= 3 && !needle.isTrailingComma(1)) {
            indexOf(haystack)[needle[1].text].orEmpty().flatMap { listOf(it - 1, it - 2) }.filter { it >= 0 }.distinct().sorted()
        } else {
            haystack.indices
        }
        for (i in candidates) {
            val h0 = haystack[i]
            if (h0.kind != first.kind || !h0.text.endsWith(first.text)) continue
            if (restMatches(haystack, i + 1, needle, 1)) return true
        }
        return false
    }

    /** 从 haystack[h] / needle[n] 起逐个比对；中间单元须全等，末单元按前缀，任一侧的尾逗号可跳过。 */
    private fun restMatches(haystack: List<Tok>, h: Int, needle: List<Tok>, n: Int): Boolean {
        var hi = h
        var ni = n
        val last = needle.size - 1
        while (ni <= last) {
            if (hi >= haystack.size) return false
            val ht = haystack[hi]
            val nt = needle[ni]
            val same = ht.kind == nt.kind && if (ni == last) ht.text.startsWith(nt.text) else ht.text == nt.text
            when {
                same -> { hi++; ni++ }
                haystack.isTrailingComma(hi) -> hi++
                needle.isTrailingComma(ni) -> ni++
                else -> return false
            }
        }
        return true
    }

    /** 各字符串字面量内容（模板按原文），字面量之间以 `\u0000` 分隔。 */
    internal fun literalText(tokens: List<Tok>): String {
        val sb = StringBuilder()
        var prevIn = false
        var prevEnd = -1
        for (t in tokens) {
            if (!t.inLiteral) {
                prevIn = false
                continue
            }
            if (!prevIn) sb.append('\u0000')
            else if (t.start > prevEnd && t.kind == Kind.CODE) sb.append(' ')
            sb.append(t.text)
            prevIn = true
            prevEnd = t.end
        }
        return sb.toString()
    }
}

/** 代码里出现该写法（按词法单元，空白无关；字符串字面量内容不算）。 */
fun String.hasCode(snippet: String): Boolean =
    SourceMatch.matches(SourceMatch.tokensOf(this), SourceMatch.lex(snippet))


/** 字符串字面量内容里出现该文字（文案、tag、存储键）。 */
fun String.hasText(text: String): Boolean =
    SourceMatch.literalText(SourceMatch.tokensOf(this)).contains(text)
