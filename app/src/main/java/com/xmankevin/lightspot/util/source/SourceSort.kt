package com.xmankevin.lightspot.util.source
import java.text.Collator
import java.util.Locale

private val chineseCollator by lazy {
    Collator.getInstance(Locale.CHINESE).apply { strength = Collator.PRIMARY }
}

/**
 * 来源名称排序：数字(0-9) → 字母(大写>小写>中文拼音) → 其他符号。
 * 数字按首位、次位依次比较；字母按首字母、次字母依次比较，中文按拼音转字母序，同字母时大写高于小写高于中文。
 * 首页资讯来源筛选与 RSS 源设置均通过此方法统一排序。
 */
fun sortSourceNames(names: List<String>): List<String> {
    if (names.size <= 1) return names
    return sortBySourceName(names) { it }
}

/**
 * 按来源名称规则对任意列表排序，[key] 指定用于比较的字符串。
 * 与 [sortSourceNames] 同规则，供首页筛选器与 RSS 设置页统一调用。
 */
fun <T> sortBySourceName(items: List<T>, key: (T) -> String): List<T> =
    items.sortedWith(compareBy(sourceNameComparator()) { key(it) })

/** 与 [sortSourceNames] 同规则的字符串比较器，用于对任意按名称排序的列表。 */
fun sourceNameComparator(): Comparator<String> = Comparator { a, b -> sourceNameCompare(a, b, chineseCollator) }

private fun sourceNameCompare(a: String, b: String, chineseCollator: Collator): Int {
    val na = a.length
    val nb = b.length
    var i = 0
    while (i < na && i < nb) {
        val ca = a[i]
        val cb = b[i]
        val catA = charCategory(ca)
        val catB = charCategory(cb)
        if (catA != catB) return catA - catB
        when (catA) {
            CAT_DIGIT -> {
                val diff = ca.code - cb.code
                if (diff != 0) return diff
            }
            CAT_UPPER -> {
                val diff = ca.code - cb.code
                if (diff != 0) return diff
            }
            CAT_LOWER -> {
                val diff = ca.code - cb.code
                if (diff != 0) return diff
            }
            CAT_CJK_OTHER -> {
                val diff = chineseCollator.compare(a.substring(i), b.substring(i))
                if (diff != 0) return diff
                return na - nb
            }
            else -> {
                val diff = ca.code - cb.code
                if (diff != 0) return diff
            }
        }
        i++
    }
    return na - nb
}

private const val CAT_DIGIT = 0
private const val CAT_UPPER = 1
private const val CAT_LOWER = 2
private const val CAT_CJK_OTHER = 3
private const val CAT_OTHER = 4

private fun charCategory(c: Char): Int = when {
    c in '0'..'9' -> CAT_DIGIT
    c in 'A'..'Z' -> CAT_UPPER
    c in 'a'..'z' -> CAT_LOWER
    c.isLetter() && (c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF) -> CAT_CJK_OTHER
    else -> CAT_OTHER
}
