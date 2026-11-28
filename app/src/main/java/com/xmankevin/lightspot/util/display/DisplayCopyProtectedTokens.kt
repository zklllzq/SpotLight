package com.xmankevin.lightspot.util.display

/**
 * 展示文案格式化中的「受保护 token」词表与匹配：专有名词（Xbox360 / PS5 等）、化学式表、
 * 元素符号解析出的化学式。命中的 token 内部不插空格、不拆数字。
 * 只做纯字符串区间匹配，由 [DisplayCopyFormatter] 调用；禁止 UI / data 直接引用。
 */
internal object DisplayCopyProtectedTokens {

    private val PROPER_NOUNS = listOf(
        "Xbox360", "Switch2", "PS5", "PS4", "PS3", "PS2", "PSV", "PSP",
    ).sortedByDescending { it.length }

    private val MOLECULE_TABLE = listOf(
        "H2SO4", "Al2O3", "NaOH", "SiO2", "TiO2", "P2O5",
        "H2O2", "CO2", "SO2", "SO3", "NO2", "N2O", "H2O",
        "CH4", "NH3", "ZnO", "CaO", "HCl", "O2", "O3", "N2", "H2",
    ).sortedByDescending { it.length }

    private val MOLECULE_STARTS = MOLECULE_TABLE.map { it[0] }.toSet()

    private val TWO_LETTER_ELEMENTS = setOf(
        "He", "Li", "Be", "Ne", "Na", "Mg", "Al", "Si", "Cl", "Ar",
        "Ca", "Sc", "Ti", "Cr", "Mn", "Fe", "Co", "Ni", "Cu", "Zn",
        "Ga", "Ge", "As", "Se", "Br", "Kr", "Rb", "Sr", "Zr", "Nb",
        "Mo", "Tc", "Ru", "Rh", "Pd", "Ag", "Cd", "In", "Sn", "Sb",
        "Te", "Xe", "Cs", "Ba", "La", "Ce", "Pr", "Nd", "Pm", "Sm",
        "Eu", "Gd", "Tb", "Dy", "Ho", "Er", "Tm", "Yb", "Lu",
        "Hf", "Ta", "Re", "Os", "Ir", "Pt", "Au", "Hg", "Tl", "Pb",
        "Bi", "Po", "At", "Rn", "Fr", "Ra", "Ac", "Th", "Pa",
        "Np", "Pu", "Am", "Cm", "Bk", "Cf",
    )

    private val TWO_LETTER_PACKED: Set<Int> =
        TWO_LETTER_ELEMENTS.map { it[0].code shl 16 or it[1].code }.toSet()

    private val ONE_LETTER_ELEMENTS = setOf(
        'H', 'B', 'C', 'N', 'O', 'F', 'P', 'S', 'K', 'V', 'Y', 'I', 'W', 'U',
    )

    private fun isAsciiLetter(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z'

    private fun isAsciiDigit(ch: Char): Boolean = ch in '0'..'9'

    private fun isTokenBoundaryBefore(text: String, start: Int): Boolean {
        if (start <= 0) return true
        return !isAsciiLetter(text[start - 1])
    }

    fun isTokenBoundaryAfter(text: String, end: Int): Boolean {
        if (end >= text.length) return true
        return !isAsciiLetter(text[end])
    }

    fun regionStartsWith(
        text: String,
        start: Int,
        prefix: String,
        ignoreCase: Boolean = false,
    ): Boolean =
        start + prefix.length <= text.length &&
            text.regionMatches(start, prefix, 0, prefix.length, ignoreCase)

    private fun matchProperNounEnd(text: String, start: Int): Int {
        if (start >= text.length) return -1
        val first = text[start]
        if (first != 'P' && first != 'S' && first != 'X') return -1
        if (!isTokenBoundaryBefore(text, start)) return -1
        for (noun in PROPER_NOUNS) {
            if (regionStartsWith(text, start, noun) &&
                isTokenBoundaryAfter(text, start + noun.length)
            ) {
                return start + noun.length
            }
        }
        return -1
    }

    private fun matchElementLen(text: String, start: Int): Int {
        if (start >= text.length) return 0
        if (start + 1 < text.length) {
            val packed = text[start].code shl 16 or text[start + 1].code
            if (packed in TWO_LETTER_PACKED) return 2
        }
        if (text[start] in ONE_LETTER_ELEMENTS) return 1
        return 0
    }

    private fun matchMoleculeEnd(text: String, start: Int): Int {
        if (start >= text.length) return -1
        if (text[start] !in MOLECULE_STARTS) return -1
        if (!isTokenBoundaryBefore(text, start)) return -1
        for (mol in MOLECULE_TABLE) {
            if (regionStartsWith(text, start, mol) &&
                isTokenBoundaryAfter(text, start + mol.length)
            ) {
                return start + mol.length
            }
        }
        return -1
    }

    private fun matchParsedChemistryEnd(text: String, start: Int): Int {
        if (!isTokenBoundaryBefore(text, start)) return -1
        var i = start
        var hasTwoLetter = false
        var consumed = false
        while (i < text.length) {
            val el = matchElementLen(text, i)
            if (el == 0) break
            if (el == 2) hasTwoLetter = true
            i += el
            consumed = true
            while (i < text.length && isAsciiDigit(text[i])) i++
        }
        if (!consumed || !hasTwoLetter) return -1
        if (!isTokenBoundaryAfter(text, i)) return -1
        return i
    }

    /** 返回从 [start] 起受保护 token 的结束下标（不含）；未命中返回 -1。 */
    fun matchProtectedTokenEnd(text: String, start: Int): Int {
        val noun = matchProperNounEnd(text, start)
        if (noun > start) return noun
        val mol = matchMoleculeEnd(text, start)
        if (mol > start) return mol
        val chem = matchParsedChemistryEnd(text, start)
        if (chem > start) return chem
        return -1
    }
}
