package com.xmankevin.lightspot.data.llm.translate

/**
 * 机构 / 议院译名表：仅当原文出现该英文机构时，把译文里已知的错形或截断形收回规范形。
 *
 * 收：Senate / House / OMB 这类跨篇稳定机构名。
 * 不收：人名、标题金句、搭配（开会、赠款）——那些不是机构译名，加一条就打地鼠。
 */
object TranslationInstitutionGlossary {

    private data class Entry(
        val sourceHit: (String) -> Boolean,
        val replacements: List<Pair<String, String>>,
        val skipIfDestContains: List<String> = emptyList(),
    )

    private val ENTRIES: List<Entry> = listOf(
        Entry(
            sourceHit = { Regex("""\bSenate\b""").containsMatchIn(it) },
            replacements = listOf("上议院" to "参议院", "上院" to "参议院"),
        ),
        Entry(
            sourceHit = { mentionsUsHouse(it) },
            replacements = listOf("下议院" to "众议院", "下院" to "众议院"),
        ),
        Entry(
            sourceHit = { mentionsOmb(it) },
            replacements = listOf(
                "管理与预算办公室" to "管理和预算办公室",
                "管理办公室" to "管理和预算办公室",
            ),
            skipIfDestContains = listOf("管理和预算"),
        ),
    )

    fun repair(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        var s = dest
        for (entry in ENTRIES) {
            if (!entry.sourceHit(source)) continue
            if (entry.skipIfDestContains.any { s.contains(it) }) continue
            for ((wrong, canonical) in entry.replacements) {
                s = s.replace(wrong, canonical)
            }
        }
        return s
    }

    private fun mentionsUsHouse(source: String): Boolean {
        val withoutWhiteHouse = source.replace(Regex("""White\s+House""", RegexOption.IGNORE_CASE), " ")
        return Regex("""\bHouse\b""").containsMatchIn(withoutWhiteHouse)
    }

    private fun mentionsOmb(source: String): Boolean {
        if (source.contains("Office of Management and Budget", ignoreCase = true)) return true
        return Regex("""\bOMB\b""").containsMatchIn(source)
    }
}
