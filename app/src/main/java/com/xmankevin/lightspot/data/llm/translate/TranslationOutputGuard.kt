package com.xmankevin.lightspot.data.llm.translate

import org.jsoup.Jsoup

internal object TranslationOutputGuard {
    private val REPETITIVE_PUNCT = Regex("""([。！？!?；;：:\-—,_，、·…])\1{5,}""")
    private val REPETITIVE_SYMBOLS = Regex("""([^\p{L}\p{N}\s])\1{9,}""")
    private val WHITESPACE = Regex("""\s+""")
    private val CODE_FENCE = Regex("""```[\s\S]*?```""")

    fun isAcceptableTranslatedTitle(translatedTitle: String, sourceTitle: String): Boolean {
        val title = normalizeText(translatedTitle)
        if (title.isBlank() || looksLikeGarbage(title)) return false
        val source = normalizeText(sourceTitle)
        if (source.isNotBlank() && title == source) return false
        if (source.isNotBlank() && title.length < 4 && source.length >= 12) return false
        return true
    }

    fun isAcceptablePlainTranslation(translatedBody: String, sourceBody: String): Boolean {
        val body = normalizeText(translatedBody)
        if (body.isBlank() || looksLikeGarbage(body)) return false
        val source = normalizeText(sourceBody)
        if (source.isNotBlank() && body == source) return false
        if (source.length >= 80 && body.length < source.length / 5) return false
        if (body.count { it.isLetterOrDigit() } == 0) return false
        return true
    }

    fun isAcceptableHtmlTranslation(translatedBodyHtml: String, sourceBody: String): Boolean {
        val repaired = TranslatedHtmlRepair.repairTranslatedHtml(translatedBodyHtml)
        if (repaired.isBlank() || looksLikeGarbage(repaired)) return false
        val translatedVisible = visibleTextLength(repaired)
        if (translatedVisible <= 0) return false
        val sourceVisible = visibleTextLength(sourceBody)
        if (sourceVisible >= 80 && translatedVisible < sourceVisible / 5) return false
        return true
    }

    fun sanitizeAndValidatePlainTranslation(translatedBody: String, sourceBody: String): String? {
        val sanitized = TranslationPostProcessor.sanitizePlain(translatedBody)
        return sanitized.takeIf { isAcceptablePlainTranslation(it, sourceBody) }
    }

    fun sanitizeAndValidateHtmlTranslation(translatedBodyHtml: String, sourceBody: String): String? {
        val repaired = TranslatedHtmlRepair.repairTranslatedHtml(TranslationPostProcessor.sanitizePlain(translatedBodyHtml))
        return repaired.takeIf { isAcceptableHtmlTranslation(it, sourceBody) }
    }

    private fun normalizeText(raw: String): String =
        raw
            .replace(CODE_FENCE, " ")
            .replace('\u00A0', ' ')
            .replace(WHITESPACE, " ")
            .trim()

    private fun visibleTextLength(htmlOrText: String): Int =
        runCatching {
            Jsoup.parseBodyFragment(htmlOrText).body().text().replace('\u00A0', ' ').trim().length
        }.getOrDefault(0)

    private fun looksLikeGarbage(text: String): Boolean {
        if (text.isBlank()) return true
        if (text.contains('\uFFFD') || text.contains("□□") || text.contains("�")) return true
        if (REPETITIVE_PUNCT.containsMatchIn(text)) return true
        if (REPETITIVE_SYMBOLS.containsMatchIn(text)) return true
        val trimmed = text.trim()
        val compact = trimmed.filterNot { it.isWhitespace() || it.isLetterOrDigit() || it.isLetter() || it.isDigit() }
        if (trimmed.length >= 12 && compact.length * 2 > trimmed.length) return true
        if (trimmed.length >= 24) {
            val uniqueCount = trimmed.toSet().size
            if (uniqueCount <= 3) return true
        }
        return false
    }
}
