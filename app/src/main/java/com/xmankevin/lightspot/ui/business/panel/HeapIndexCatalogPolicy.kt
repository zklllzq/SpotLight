package com.xmankevin.lightspot.ui.business.panel

import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal data class HeapIndexSections(
    val anomaly: List<HomeHeapIndexEntry>,
    val followed: List<HomeHeapIndexEntry>,
    val others: List<HomeHeapIndexEntry>,
)

internal data class HeapIndexSectionTag(
    val id: String,
    val label: String,
    val count: Int,
)

/** 其他议题按首字拆开的卡片组。顶部筛选仍是一整块「其他议题」。 */
internal data class HeapIndexLetterGroup(
    val id: String,
    val label: String,
    val entries: List<HomeHeapIndexEntry>,
)

internal object HeapIndexCatalogPolicy {
    const val SECTION_FOLLOWED = "followed"
    const val SECTION_OTHERS = "others"
    const val SECTION_MERGE = "merge"
    const val SECTION_IGNORE = "ignore"

    /**
     * 议题目录标题栏「更名」预填来源组名。
     * 合并目录用来源组；更换分组目录用这条资讯当前所在组。分组标签上的更名走另一条入口，不经过这里。
     */
    fun renameDialogInitialTitle(
        items: List<HomeHeapIndexEntry>,
        mergeSourceHeapId: String?,
        moveSourceHeapId: String?,
    ): String {
        val sourceId = mergeSourceHeapId ?: moveSourceHeapId ?: return ""
        return items.firstOrNull { it.heapId == sourceId }?.title.orEmpty()
    }

    /** 中文之间仍用原来的拼音校对，不区分声调。 */
    private val chineseOrder: Collator = Collator.getInstance(Locale.CHINA).apply {
        strength = Collator.PRIMARY
    }

    private val hanToLatin: android.icu.text.Transliterator by lazy {
        android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII; Lower")
    }

    private val catalogOrder: Comparator<String> = Comparator { left, right ->
        compareCatalogTitle(left, right)
    }

    fun sections(items: List<HomeHeapIndexEntry>): HeapIndexSections {
        val anomaly = items.filter { it.isAnomaly }.sortedWith { left, right ->
            chineseOrder.compare(left.title, right.title)
        }
        val followed = items.filter { !it.isAnomaly && it.isFollowed }.inCatalogOrder()
        val others = items.filter { !it.isAnomaly && !it.isFollowed }.inCatalogOrder()
        return HeapIndexSections(anomaly = anomaly, followed = followed, others = others)
    }

    fun <T> sortedByCatalogTitle(items: List<T>, title: (T) -> String): List<T> {
        if (items.size < 2) return items
        return items.sortedWith(compareBy(catalogOrder, title))
    }

    /** 多段标题：先比第一段，相同再比下一段。合并规则用「来源组、目标组」。 */
    fun <T> sortedByCatalogTitles(items: List<T>, titles: (T) -> List<String>): List<T> {
        if (items.size < 2) return items
        return items.sortedWith { left, right ->
            val a = titles(left)
            val b = titles(right)
            val count = maxOf(a.size, b.size)
            for (index in 0 until count) {
                val diff = catalogOrder.compare(a.getOrElse(index) { "" }, b.getOrElse(index) { "" })
                if (diff != 0) return@sortedWith diff
            }
            0
        }
    }

    /** 横滑筛选项是面板里的组标签，不是单条分组标题。 */
    fun sectionTags(
        followedCount: Int,
        othersCount: Int,
        mergeCount: Int,
        ignoreCount: Int,
        /** 更换分组 / 合并只挑目标组，不露出合并规则和已忽略骤增。 */
        includeMaintenance: Boolean = true,
    ): List<HeapIndexSectionTag> {
        val tags = ArrayList<HeapIndexSectionTag>(4)
        if (followedCount > 0) tags += HeapIndexSectionTag(SECTION_FOLLOWED, "已关注", followedCount)
        if (othersCount > 0) tags += HeapIndexSectionTag(SECTION_OTHERS, "其他议题", othersCount)
        if (includeMaintenance && mergeCount > 0) {
            tags += HeapIndexSectionTag(SECTION_MERGE, "合并规则", mergeCount)
        }
        if (includeMaintenance && ignoreCount > 0) {
            tags += HeapIndexSectionTag(SECTION_IGNORE, "已忽略的骤增话题", ignoreCount)
        }
        return tags
    }

    /** 其他议题按 A–Z、数字、符号拆组。没有条目的档不出现。组内顺序沿用目录排序。 */
    fun letterGroups(entries: List<HomeHeapIndexEntry>): List<HeapIndexLetterGroup> {
        if (entries.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<Int, MutableList<HomeHeapIndexEntry>>()
        for (entry in entries) {
            val rank = titleHead(entry.title).bucket
            buckets.getOrPut(rank) { ArrayList() }.add(entry)
        }
        return buckets.entries
            .sortedBy { it.key }
            .map { (rank, grouped) ->
                HeapIndexLetterGroup(
                    id = letterBucketId(rank),
                    label = letterBucketLabel(rank),
                    entries = grouped,
                )
            }
    }

    fun letterHeaderKey(bucketId: String): String = "header_heap_index_letter_$bucketId"

    fun letterSpacerKey(bucketId: String): String = "spacer_heap_index_letter_$bucketId"

    private fun letterBucketId(rank: Int): String = when (rank) {
        in 0..25 -> ('A' + rank).toString()
        BUCKET_DIGIT -> "digit"
        else -> "symbol"
    }

    private fun letterBucketLabel(rank: Int): String = when (rank) {
        in 0..25 -> ('A' + rank).toString()
        BUCKET_DIGIT -> "数字"
        else -> "符号"
    }

    private fun List<HomeHeapIndexEntry>.inCatalogOrder(): List<HomeHeapIndexEntry> =
        sortedByCatalogTitle(this) { it.title }

    /**
     * A–Z，然后数字，然后符号。
     * 中文按首字拼音归进同一个字母；同一字母里中文在英文前面。
     * 同一字母里的中文仍走 [chineseOrder]。
     */
    private fun compareCatalogTitle(left: String, right: String): Int {
        if (left == right) return 0
        val headLeft = titleHead(left)
        val headRight = titleHead(right)
        if (headLeft.bucket != headRight.bucket) return headLeft.bucket - headRight.bucket
        if (headLeft.script != headRight.script) return headLeft.script - headRight.script
        if (headLeft.script == SCRIPT_CHINESE) {
            val diff = chineseOrder.compare(left, right)
            if (diff != 0) return diff
        } else {
            val diff = left.compareTo(right, ignoreCase = true)
            if (diff != 0) return diff
        }
        return left.compareTo(right)
    }

    private fun titleHead(title: String): TitleHead {
        val character = title.trim().firstOrNull { !it.isWhitespace() }
            ?: return TitleHead(BUCKET_SYMBOL, SCRIPT_OTHER)
        if (isCjk(character)) {
            val letter = pinyinInitial(character)
            return if (letter == null) TitleHead(BUCKET_SYMBOL, SCRIPT_OTHER)
            else TitleHead(letter - 'a', SCRIPT_CHINESE)
        }
        val latin = latinLetter(character)
        if (latin != null) return TitleHead(latin - 'a', SCRIPT_LATIN)
        if (character in '0'..'9') return TitleHead(BUCKET_DIGIT, SCRIPT_OTHER)
        return TitleHead(BUCKET_SYMBOL, SCRIPT_OTHER)
    }

    private fun pinyinInitial(character: Char): Char? {
        val latin = hanToLatin.transliterate(character.toString())
        val letter = latin.firstOrNull { it in 'a'..'z' || it in 'A'..'Z' } ?: return null
        return letter.lowercaseChar()
    }

    private fun latinLetter(character: Char): Char? {
        if (character in 'A'..'Z' || character in 'a'..'z') return character.lowercaseChar()
        if (!character.isLetter()) return null
        val folded = Normalizer.normalize(character.toString(), Normalizer.Form.NFD)
        val base = folded.firstOrNull { it in 'A'..'Z' || it in 'a'..'z' } ?: return null
        return base.lowercaseChar()
    }

    private fun isCjk(character: Char): Boolean {
        val code = character.code
        return code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF
    }

    private data class TitleHead(val bucket: Int, val script: Int)
}

private const val SCRIPT_CHINESE = 0
private const val SCRIPT_LATIN = 1
private const val SCRIPT_OTHER = 2
private const val BUCKET_DIGIT = 26
private const val BUCKET_SYMBOL = 27
