package com.xmankevin.lightspot.data.llm.translate

import kotlinx.serialization.Serializable

/**
 * 篇内边译边长的专名对照表。
 * 只收跨段稳定、能用边界替换的项；禁止人名金句、禁止整篇再推理。
 */
@Serializable
data class TranslationGlossaryTerm(
    val source: String,
    val dest: String,
)

object TranslationSessionGlossary {
    const val MAX_TERMS = 40

    private val MultiProper = Regex("""\b[A-Z][a-z]+(?:\s+[A-Z][a-z]+)+\b""")
    private val AllCapsToken = Regex("""\b[A-Z]{2,8}\b""")
    private val LatinToken = Regex("""\b[A-Z][A-Za-z0-9][A-Za-z0-9+\-]{1,24}\b""")
    private val HtmlTag = Regex("""<[^>]+>""")

    private val SkipIdentity = setOf(
        "The", "For", "And", "This", "That", "With", "From", "Have", "Has",
        "House", "White", "New", "United", "State", "States", "Office",
        "Management", "Budget", "Senate",
    )

    fun promptBlock(terms: List<TranslationGlossaryTerm>): String {
        if (terms.isEmpty()) return ""
        val lines = terms.take(MAX_TERMS).joinToString("\n") { "- ${it.source} → ${it.dest}" }
        // 小模型曾把词条输出成 <Eguchi> / <span>Sony</span> 假标签，毁掉整篇 HTML；此处写死禁止。
        return "专名对照（须沿用，勿另译；仅用于统一可见文字译法，禁止把词条写成 HTML 标签）：\n$lines"
    }

    fun harvest(
        source: String,
        dest: String,
        existing: List<TranslationGlossaryTerm>,
    ): List<TranslationGlossaryTerm> {
        if (source.isBlank() || dest.isBlank()) return existing
        val out = existing.toMutableList()
        fun add(src: String, dst: String) {
            val s = src.trim()
            val d = dst.trim()
            if (s.length < 2 || d.isEmpty()) return
            if (out.any { it.source.equals(s, ignoreCase = true) }) return
            if (out.size >= MAX_TERMS) return
            out.add(TranslationGlossaryTerm(s, d))
        }
        if (Regex("""\bSenate\b""").containsMatchIn(source) && dest.contains("参议院")) {
            add("Senate", "参议院")
        }
        val withoutWhiteHouse = source.replace(Regex("""White\s+House""", RegexOption.IGNORE_CASE), " ")
        if (Regex("""\bHouse\b""").containsMatchIn(withoutWhiteHouse) && dest.contains("众议院")) {
            add("House of Representatives", "众议院")
        }
        if (
            (source.contains("Office of Management and Budget", ignoreCase = true) ||
                Regex("""\bOMB\b""").containsMatchIn(source)) &&
            dest.contains("管理和预算办公室")
        ) {
            add("Office of Management and Budget", "管理和预算办公室")
            add("OMB", "管理和预算办公室")
        }
        for (m in MultiProper.findAll(source)) {
            val phrase = m.value
            if (dest.contains(phrase)) add(phrase, phrase)
        }
        for (m in AllCapsToken.findAll(source)) {
            val token = m.value
            if (token in SkipIdentity) continue
            if (dest.contains(token)) add(token, token)
        }
        for (m in LatinToken.findAll(source)) {
            val token = m.value
            if (token in SkipIdentity) continue
            if (token.length < 3) continue
            if (!dest.contains(token)) continue
            // 普通英文词（Despite/Game/Science）单段只出现一次；真专名会在段内反复出现。
            // 收普通词进表会把后续段 prompt 带歪（模型把词条写成假标签）。
            val occurrences = Regex("""\b${Regex.escape(token)}\b""").findAll(source).count()
            if (occurrences < 2) continue
            add(token, token)
        }
        return harvestPersonNameLock(source, dest, out)
    }

    private val CjkHonorificName = Regex("""[一-鿿]{1,4}(?=先生|女士|博士|教授)""")
    private val CjkDotName = Regex("""[一-鿿]{1,3}·[一-鿿]{2,4}""")
    private val LatinSurnameAfterTitle = Regex("""\b(?:Mr|Ms|Mrs|Dr)\.?\s+([A-Z][a-z]{2,})\b""")

    /** 中文名前导虚词（「对于江口先生」贪婪匹配会吃进「对于」）：逐个剥掉，至少保留 2 字名。 */
    private val NameLeadingFunctionChars = "对于和与跟在被是就向把将给从到了"
    private val HonorificStopwords = setOf("先生", "女士", "博士", "教授")

    private fun cleanCjkNameCandidate(raw: String): String {
        var s = raw
        while (s.length > 2 && s.first() in NameLeadingFunctionChars) s = s.drop(1)
        return s.takeUnless { it in HonorificStopwords }.orEmpty()
    }

    /**
     * 人名首次出现即锁定：源段里的拉丁人名在译文中消失、且译文里能唯一确定一个中文名
     * （「X先生/女士」或「X·Y」结构）时，记为 拉丁名 → 中文名；后续段 prompt 强制沿用。
     * 候选不唯一时宁可不锁，禁止猜错译名污染全篇。
     */
    private fun harvestPersonNameLock(
        source: String,
        dest: String,
        existing: List<TranslationGlossaryTerm>,
    ): List<TranslationGlossaryTerm> {
        if (source.isBlank() || dest.isBlank()) return existing
        val candidates = buildList {
            CjkHonorificName.findAll(dest).forEach { add(cleanCjkNameCandidate(it.value)) }
            CjkDotName.findAll(dest).forEach { add(cleanCjkNameCandidate(it.value)) }
        }.filter { it.isNotEmpty() }.distinct()
        if (candidates.size != 1) return existing
        val cjkName = candidates.single()
        val out = existing.toMutableList()
        fun lock(key: String) {
            val k = key.trim()
            if (k.length < 3) return
            if (out.any { it.source.equals(k, ignoreCase = true) }) return
            if (out.size >= MAX_TERMS) return
            out.add(TranslationGlossaryTerm(k, cjkName))
        }
        // 先锁 Mr./Ms. 后的姓氏（Eguchi）；全名（Tatsuo Eguchi）仅当其姓氏已被头衔确认时才锁，
        // 避免把 Game Science 这类机构名锁成人名。
        val surnames = LatinSurnameAfterTitle.findAll(source)
            .map { it.groupValues[1] }
            .filter { !dest.contains(it) }
            .toList()
        surnames.forEach { lock(it) }
        if (surnames.isNotEmpty()) {
            MultiProper.findAll(source)
                .map { it.value }
                .filter { !dest.contains(it) }
                .filter { phrase -> phrase.split(" ").lastOrNull() in surnames }
                .forEach { lock(it) }
        }
        return out
    }

    private val SourceSpeakerPrefix = Regex(
        """^<p>\s*(?:<strong>)?\s*([A-Z][A-Za-z]+(?:\s+[A-Z][A-Za-z]+){0,2})\s*[:：]""",
    )
    private val DestSpeakerPrefix = Regex(
        """^((?:<[^>]+>\s*)*)([一-鿿][一-鿿 ]{0,6}?)\s*[:：]""",
    )

    /**
     * 问答段说话人译名统一：原文段首「Tatsuo Eguchi:」且词表已锁定其译法时，
     * 译文段首的中文名必须等于锁定译法（防止同一人每段换一个中文名）。
     * 仅替换段首说话人前缀，不动正文其它位置。
     */
    fun repairSpeakerName(source: String, dest: String, terms: List<TranslationGlossaryTerm>): String {
        if (dest.isBlank() || terms.isEmpty()) return dest
        val locked = terms.filter { it.source != it.dest }
        if (locked.isEmpty()) return dest
        val srcSpeaker = SourceSpeakerPrefix.find(source)?.groupValues?.get(1) ?: return dest
        val term = locked.firstOrNull { t ->
            srcSpeaker.equals(t.source, ignoreCase = true) ||
                srcSpeaker.split(" ").lastOrNull().equals(t.source, ignoreCase = true)
        } ?: return dest
        val m = DestSpeakerPrefix.find(dest) ?: return dest
        val currentName = m.groupValues[2].trim()
        if (currentName == term.dest) return dest
        return dest.replaceRange(m.groups[2]!!.range, term.dest)
    }

    fun applyToDest(dest: String, terms: List<TranslationGlossaryTerm>): String {
        if (dest.isBlank() || terms.isEmpty()) return dest
        val ordered = terms
            .filter { it.source.isNotBlank() && it.dest.isNotBlank() && it.source != it.dest }
            .filter { !it.source.equals("House", ignoreCase = true) }
            .sortedByDescending { it.source.length }
        if (ordered.isEmpty()) return dest
        val parts = dest.split(HtmlTag)
        val tags = HtmlTag.findAll(dest).map { it.value }.toList()
        val rebuilt = StringBuilder()
        for (i in parts.indices) {
            var text = parts[i]
            for (term in ordered) {
                text = replaceOutsideWord(text, term.source, term.dest)
            }
            rebuilt.append(text)
            if (i < tags.size) rebuilt.append(tags[i])
        }
        return rebuilt.toString()
    }

    private fun replaceOutsideWord(text: String, source: String, dest: String): String {
        if (source.isEmpty() || text.isEmpty() || !text.contains(source)) return text
        val latin = source.first().isLetter() && source.all { it.isLetterOrDigit() || it == '-' || it == ' ' }
        if (!latin) return text.replace(source, dest)
        val escaped = Regex.escape(source)
        val pattern = if (source.contains(' ')) {
            Regex(escaped)
        } else {
            Regex("""(?<![A-Za-z0-9])$escaped(?![A-Za-z0-9])""")
        }
        return pattern.replace(text, dest)
    }
}
