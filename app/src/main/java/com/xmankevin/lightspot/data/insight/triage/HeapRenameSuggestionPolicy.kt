package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 更换分组名称弹窗的推荐词。
 *
 * 选词只用已经在内存里的组名和标题，纯函数、不读盘、不跑模型。
 * 只在「更换分组名称」弹窗画出首帧之后调用，不进冷启动、不进列表组合，也不在点按钮的那一帧里算。
 *
 * 单篇：分流命中词（别的组名对得上这篇、当前组名去掉品牌后的剩余、标题里的品牌词）
 * 加上标题里按词边界切开的词和短句，更像分组名的靠前，留 [Limit] 个。
 * 整组：汇总组内各篇的分流命中词和这些词，同一篇里的同一个词只计一次，被更多篇命中的靠前，同样留 [Limit] 个。
 * 不按字数从词中间切开，英文只留空格断开的整词。
 * 和已有可更换分组压缩名相同的，标成已有分组，文案用那一组的原名，点下去保存才能并进去。
 */
data class HeapRenameSuggestion(
    val text: String,
    val existingGroup: Boolean,
)

object HeapRenameSuggestionPolicy {
    const val Limit = 10

    fun forArticle(
        articleTitle: String,
        currentHeapTitle: String,
        existingGroupTitles: List<String>,
        blockedTitles: List<String> = emptyList(),
    ): List<HeapRenameSuggestion> {
        val existing = indexExisting(existingGroupTitles)
        val blocked = blockedKeys(currentHeapTitle, blockedTitles)
        val acc = LinkedHashMap<String, Acc>()
        val order = intArrayOf(0)
        val cache = InboxTriageHeapFitCache()
        for (hit in triageHits(articleTitle, currentHeapTitle, existingGroupTitles, blocked, cache)) {
            val key = compactInboxTriageHeapLabel(hit)
            val score = if (key in existing) 3_000 + hit.length else 2_000 + hit.length
            add(acc, hit, score, existing, blocked, order)
        }
        for (phrase in titlePhrases(articleTitle, currentHeapTitle, existingGroupTitles)) {
            val key = compactInboxTriageHeapLabel(phrase)
            val score = if (key in existing) 2_500 + phrase.length else 1_500 + phrase.length
            add(acc, phrase, score, existing, blocked, order)
        }
        return ranked(acc.values, byCount = false)
    }

    fun forGroup(
        memberTitles: List<String>,
        currentHeapTitle: String,
        existingGroupTitles: List<String>,
        blockedTitles: List<String> = emptyList(),
    ): List<HeapRenameSuggestion> {
        if (memberTitles.isEmpty()) return emptyList()
        val existing = indexExisting(existingGroupTitles)
        val blocked = blockedKeys(currentHeapTitle, blockedTitles)
        val acc = LinkedHashMap<String, Acc>()
        val order = intArrayOf(0)
        val cache = InboxTriageHeapFitCache()
        for (title in memberTitles) {
            val seen = HashSet<String>()
            for (hit in triageHits(title, currentHeapTitle, existingGroupTitles, blocked, cache)) {
                val key = compactInboxTriageHeapLabel(hit)
                if (key.isEmpty() || !seen.add(key)) continue
                add(acc, hit, hit.length, existing, blocked, order, priority = TriageHitPriority)
            }
            for (phrase in titlePhrases(title, currentHeapTitle, existingGroupTitles)) {
                val key = compactInboxTriageHeapLabel(phrase)
                if (key.isEmpty() || !seen.add(key)) continue
                add(acc, phrase, phrase.length, existing, blocked, order, priority = 0)
            }
        }
        return ranked(acc.values, byCount = true)
    }

    /** 点「更换分组」时用。标题已在手上就传入，避免再把组里的资讯扫一遍。 */
    fun forVisibleArticle(
        heaps: List<HomeTopicVisibleHeap>,
        heapId: String,
        link: String,
        articleTitle: String? = null,
    ): List<HeapRenameSuggestion> {
        val heap = heaps.firstOrNull { it.heapId == heapId }
        val title = articleTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: heap?.articles?.firstOrNull { it.item.link == link }?.item?.title
            ?: return emptyList()
        return forArticle(
            articleTitle = title,
            currentHeapTitle = heap?.title.orEmpty(),
            existingGroupTitles = movableTitles(heaps),
            blockedTitles = blockedTitles(heaps),
        )
    }

    /** 点整组「更名」时用。异常组和未分类没有可保存的新名字，不给推荐词。 */
    fun forVisibleGroup(
        heaps: List<HomeTopicVisibleHeap>,
        heapId: String,
    ): List<HeapRenameSuggestion> {
        val heap = heaps.firstOrNull { it.heapId == heapId } ?: return emptyList()
        if (heap.isAnomaly || heap.isUncategorized) return emptyList()
        return forGroup(
            memberTitles = heap.articles.map { it.item.title },
            currentHeapTitle = heap.title,
            existingGroupTitles = movableTitles(heaps),
            blockedTitles = blockedTitles(heaps),
        )
    }

    /**
     * 只在词边界上切。词典是品牌、已有分组、当前组名剩余，以及标题里常见的实词。
     * 词和词之间剩下的一整段，够短才当作一个短句留下。不按字数滑窗，避免半个词拼半个词。
     * 英文只留空格或标点断开的整词，不从单词中间截。
     */
    private fun titlePhrases(
        title: String,
        currentHeapTitle: String,
        existingGroupTitles: List<String>,
    ): List<String> {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return emptyList()
        val dict = LinkedHashMap<String, Boolean>()
        fun put(raw: String, emit: Boolean) {
            val text = raw.trim()
            if (text.isEmpty()) return
            val previous = dict[text]
            if (previous == null || (emit && !previous)) dict[text] = emit
        }
        inboxTriageBrandTokensInText(trimmed).forEach { put(it, true) }
        existingGroupTitles.forEach { name ->
            if (name.isNotBlank() && trimmed.contains(name, ignoreCase = true)) put(name, true)
        }
        val heap = currentHeapTitle.trim()
        if (heap.isNotEmpty() && trimmed.contains(heap)) put(heap, true)
        val remainder = inboxTriageDistinctiveHeapRemainder(heap)
        if (remainder.length >= 2 && trimmed.contains(remainder)) put(remainder, true)
        HeadlineWords.forEach { if (trimmed.contains(it)) put(it, true) }
        SplitOnlyWords.forEach { if (trimmed.contains(it)) put(it, false) }
        val words = dict.entries.sortedByDescending { it.key.length }
        val out = LinkedHashSet<String>()
        for (run in titleRuns(trimmed)) {
            if (!run.any(::isSuggestionCjk)) {
                if (phraseOk(run)) out.add(run)
                continue
            }
            var index = 0
            while (index < run.length && out.size < PhraseCapPerTitle) {
                val match = words.firstOrNull { (word, _) ->
                    index + word.length <= run.length &&
                        run.regionMatches(index, word, 0, word.length, ignoreCase = true)
                }
                if (match != null) {
                    if (match.value && phraseOk(match.key)) {
                        out.add(run.substring(index, index + match.key.length))
                    }
                    index += match.key.length
                    continue
                }
                var end = index + 1
                while (end < run.length && words.none { (word, _) ->
                    end + word.length <= run.length &&
                        run.regionMatches(end, word, 0, word.length, ignoreCase = true)
                }) {
                    end += 1
                }
                val gap = run.substring(index, end)
                // 词典没切开的空隙只留很短的一段。再长通常是两个词粘在一起，不再硬切。
                if (gap.length in 2..4 && phraseOk(gap)) out.add(gap)
                index = end
            }
        }
        return out.toList()
    }

    /** 和骤增话题的切词一样按中英断开，但长标题整段保留再切，不因超过 12 字整段丢掉。 */
    private fun titleRuns(title: String): List<String> {
        val out = ArrayList<String>()
        val buffer = StringBuilder()
        var kind = 0
        fun flush() {
            if (buffer.isEmpty()) return
            val token = buffer.toString()
            buffer.clear()
            val latin = kind == 2
            kind = 0
            if (token.length < 2) return
            if (latin && token.length < 4) return
            out.add(token)
        }
        for (ch in title) {
            val next = when {
                isSuggestionCjk(ch) -> 1
                ch.isLetter() -> 2
                else -> 0
            }
            if (next == 0) {
                flush()
                continue
            }
            if (kind != 0 && next != kind) flush()
            kind = next
            buffer.append(ch)
        }
        flush()
        return out
    }

    private fun isSuggestionCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }

    private fun phraseOk(text: String): Boolean {
        if (text.length !in 2..8) return false
        if (inboxTriageIsGenericHeapWord(text)) return false
        if (text.first() in PhraseEdgeStop || text.last() in PhraseEdgeStop) return false
        return true
    }

    private fun triageHits(
        articleTitle: String,
        currentHeapTitle: String,
        existingGroupTitles: List<String>,
        blocked: Set<String>,
        cache: InboxTriageHeapFitCache,
    ): List<String> {
        val title = articleTitle.trim()
        if (title.isEmpty()) return emptyList()
        val out = ArrayList<String>(4)
        if (existingGroupTitles.isNotEmpty()) {
            val item = probe(title)
            for (group in existingGroupTitles) {
                val name = group.trim()
                if (name.isEmpty()) continue
                val key = compactInboxTriageHeapLabel(name)
                if (key.isEmpty() || key in blocked) continue
                if (!inboxTriageItemFitsHeapTitle(item, name, cache)) continue
                out.add(name)
            }
        }
        val slice = remainderSlice(currentHeapTitle, title, cache)
        if (slice != null) out.add(slice)
        out.addAll(inboxTriageBrandTokensInText(title))
        return out
    }

    private fun ranked(values: Collection<Acc>, byCount: Boolean): List<HeapRenameSuggestion> {
        if (byCount) {
            for (item in values) {
                item.score = item.count * 10_000 + item.priority + item.text.length
            }
        }
        return values.sortedWith(rankOrder).take(Limit).map { HeapRenameSuggestion(it.text, it.existing) }
    }

    private val rankOrder =
        compareByDescending<Acc> { it.score }
            .thenByDescending { it.text.length }
            .thenBy { it.order }

    private fun add(
        acc: LinkedHashMap<String, Acc>,
        rawText: String,
        score: Int,
        existing: Map<String, String>,
        blocked: Set<String>,
        order: IntArray,
        priority: Int = 0,
    ) {
        val raw = rawText.trim()
        if (raw.isEmpty()) return
        val key = compactInboxTriageHeapLabel(raw)
        if (key.isEmpty() || key in blocked) return
        val official = existing[key]
        val display = official ?: raw
        if (display.length !in 2..InboxTriageHeapUserPolicy.UserHeapTitleMaxChars) return
        if (display == UNCATEGORIZED_HEAP_TITLE) return
        if (inboxTriageIsGenericHeapWord(display)) return
        val prev = acc[key]
        if (prev == null) {
            acc[key] = Acc(
                text = display,
                score = score,
                count = 1,
                priority = priority,
                existing = official != null,
                order = order[0]++,
            )
        } else {
            prev.count += 1
            if (score > prev.score) prev.score = score
            if (priority > prev.priority) prev.priority = priority
            if (official != null) {
                prev.existing = true
                prev.text = display
            }
        }
    }

    private fun remainderSlice(
        heapTitle: String,
        articleTitle: String,
        cache: InboxTriageHeapFitCache,
    ): String? {
        val remainder = cache.remainder(heapTitle)
        if (remainder.length < 2) return null
        if (inboxTriageIsGenericHeapWord(remainder)) return null
        if (remainder == cache.compact(heapTitle)) return null
        return sliceIgnoringCase(articleTitle, remainder)
    }

    private fun sliceIgnoringCase(haystack: String, needle: String): String? {
        val index = haystack.indexOf(needle, ignoreCase = true)
        if (index < 0) return null
        return haystack.substring(index, index + needle.length)
    }

    private fun indexExisting(titles: List<String>): Map<String, String> {
        if (titles.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>(titles.size)
        for (title in titles) {
            val name = title.trim()
            if (name.length !in 2..InboxTriageHeapUserPolicy.UserHeapTitleMaxChars) continue
            if (name == UNCATEGORIZED_HEAP_TITLE) continue
            if (inboxTriageIsGenericHeapWord(name)) continue
            val key = compactInboxTriageHeapLabel(name)
            if (key.isEmpty() || key in out) continue
            out[key] = name
        }
        return out
    }

    private fun blockedKeys(currentHeapTitle: String, blockedTitles: List<String>): Set<String> {
        val keys = HashSet<String>(blockedTitles.size + 2)
        fun put(raw: String) {
            val key = compactInboxTriageHeapLabel(raw.trim())
            if (key.isNotEmpty()) keys.add(key)
        }
        put(currentHeapTitle)
        put(UNCATEGORIZED_HEAP_TITLE)
        blockedTitles.forEach(::put)
        return keys
    }

    private fun movableTitles(heaps: List<HomeTopicVisibleHeap>): List<String> =
        heaps.mapNotNull { heap ->
            if (heap.isAnomaly || heap.isUncategorized || heap.heapId == UNCATEGORIZED_HEAP_ID) null
            else heap.title.trim().takeIf { it.isNotEmpty() }
        }

    private fun blockedTitles(heaps: List<HomeTopicVisibleHeap>): List<String> =
        heaps.mapNotNull { heap ->
            if (heap.isAnomaly || heap.isUncategorized) heap.title.trim().takeIf { it.isNotEmpty() } else null
        }

    private fun probe(title: String) = FeedItem(
        title = title,
        link = ProbeLink,
        description = "",
        pubDate = "",
        source = "",
    )

    private class Acc(
        var text: String,
        var score: Int,
        var count: Int,
        var priority: Int,
        var existing: Boolean,
        val order: Int,
    )

    private const val TriageHitPriority = 500

    private const val ProbeLink = "rename-suggest"
    private const val PhraseCapPerTitle = 24

    private val HeadlineWords = listOf(
        "发布会", "三折叠", "开售", "发售", "上市", "售价", "公布", "新品", "首发",
        "亮相", "推出", "召回", "涨价", "降价", "芯片", "电池", "汽车", "手机",
        "电脑", "系统", "更新", "版本", "折叠",
    )

    /** 只用来断开，不作为推荐词。 */
    private val SplitOnlyWords = listOf(
        "今日", "今天", "昨日", "昨天", "今年", "近日", "日前", "正式", "已经", "即将",
        "宣布", "发布", "消息", "新闻", "报道", "快讯", "最新",
        "的", "了", "与", "和", "及", "将", "被", "为", "对", "并", "或", "把", "从", "而",
    )

    private val PhraseEdgeStop = setOf(
        '的', '了', '在', '是', '与', '和', '及', '将', '被', '为', '对', '等',
        '中', '后', '前', '并', '或', '也', '就', '都', '还', '把', '从', '而',
        '个', '上', '下', '到', '去', '来', '这', '那',
    )
}
