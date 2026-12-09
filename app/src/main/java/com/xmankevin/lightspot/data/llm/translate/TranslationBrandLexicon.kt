package com.xmankevin.lightspot.data.llm.translate

/**
 * 译文质量门与软修复共用的专名词表：拉丁停用词、年份 / 品类代号正则、国家 & 公司通行中文名、
 * 常见串台品牌（FAMOUS_BRANDS）、中英品牌对表，以及从原文抽高频拉丁专名的工具与编辑距离。
 * 纯数据 + 纯函数；由 [TranslationChunkQuality] 引用，不维护单篇金句。
 */
internal object TranslationBrandLexicon {

    val LATIN_STOP = setOf(
        "The", "For", "But", "And", "This", "That", "With", "From", "During", "After",
        "When", "Then", "Than", "Each", "Now", "Only", "Must", "Has", "Have", "Had",
        "Was", "Were", "Been", "Being", "Its", "His", "Her", "Their", "Our", "New",
        "Select", "Premium", "Plus", "Annual", "July", "August", "Quarter",
        "Hours", "Still", "Also", "More", "Some", "Made", "Week", "Sent",
        "Pictures", "First", "Track", "Test", "Hard", "Work", "Both", "Fast",
        "Already", "Four", "Overall", "Wins", "Owning", "Spot", "Years", "Last",
        "These", "Came", "Privately", "Entered", "Point", "Managed", "Beat", "German",
        "Cars", "Debut", "Company", "Returned", "Level", "Early", "Days", "Group",
        "Regulations", "Program", "Soon", "Ended", "Class", "Category", "Added",
        "Silverware", "Corporate", "Display", "Cabinet", "Soaring", "Popularity",
        "World", "Championship", "Tempted", "Back", "Fastest", "Credit", "Photography",
        "Sports", "Racing", "Often", "Little", "Complicated", "Which", "Ways",
        "About", "Designing", "Enter", "One", "Approach", "Referred", "Involves",
        "Building", "Entire", "Yourself", "Rules", "Allow", "Mount", "Hybrid",
        "System", "Electrical", "Motor", "Front", "Axle", "Leave", "Out", "Entirely",
    )

    val YEAR_TOKEN = Regex("""\b(?:19|20)\d{2}\b""")

    /**
     * 国家/地区/国籍词的常见中文对应：译成中文即视为「已保留证据」，
     * 禁止把「China 译成中国」当成丢掉高频主语（[hasMissingSourceEvidence] 误伤）。
     */
    val COUNTRY_CJK_EQUIVALENTS = mapOf(
        "china" to listOf("中国", "国产", "中国大陆", "中文"),
        "chinese" to listOf("中国", "国产", "中文", "华人", "华语"),
        "japan" to listOf("日本"),
        "japanese" to listOf("日本", "日语"),
        "america" to listOf("美国", "美区"),
        "american" to listOf("美国", "美式"),
        "americans" to listOf("美国人"),
        "europe" to listOf("欧洲"),
        "european" to listOf("欧洲"),
        "germany" to listOf("德国"),
        "german" to listOf("德国", "德语"),
        "france" to listOf("法国"),
        "french" to listOf("法国", "法语"),
        "britain" to listOf("英国"),
        "british" to listOf("英国", "英式"),
        "korea" to listOf("韩国"),
        "korean" to listOf("韩国", "韩语"),
        "russia" to listOf("俄罗斯"),
        "russian" to listOf("俄罗斯", "俄语"),
        "india" to listOf("印度"),
        "indian" to listOf("印度"),
    )

    /**
     * 公司/品牌的通行中文名：译出即视为保留证据（与 [COUNTRY_CJK_EQUIVALENTS] 同类）。
     * 只收译名通行且唯一的；译名本身常留拉丁的（Xbox / Game Pass）不收。
     */
    val COMPANY_CJK_EQUIVALENTS = mapOf(
        "microsoft" to listOf("微软"),
        "sony" to listOf("索尼"),
        "nintendo" to listOf("任天堂"),
        "apple" to listOf("苹果"),
        "google" to listOf("谷歌"),
        "amazon" to listOf("亚马逊"),
        "netflix" to listOf("奈飞"),
        "disney" to listOf("迪士尼"),
        "nvidia" to listOf("英伟达"),
        "intel" to listOf("英特尔"),
        "samsung" to listOf("三星"),
        "oracle" to listOf("甲骨文"),
    )

    /**
     * 高频拉丁专名是否已在译文中以通行中文名出现：
     * 国家表 + 公司表 + 车企对表（[LATIN_CJK_BRAND_PAIRS]）三路查。
     */
    fun latinProperNounTranslated(token: String, dest: String): Boolean {
        val key = token.lowercase()
        val candidates = COUNTRY_CJK_EQUIVALENTS[key].orEmpty() +
            COMPANY_CJK_EQUIVALENTS[key].orEmpty() +
            listOfNotNull(LATIN_CJK_BRAND_PAIRS.firstOrNull { it.first.equals(token, ignoreCase = true) }?.second)
        return candidates.any { dest.contains(it) }
    }

    /** LMH / GTE-Pro / GT40 / C100 / C8 等品类或底盘代号。 */
    val CODE_TOKEN = Regex(
        """\b(?:LMH|LMDh|GTE(?:-Pro)?|GTP)\b|\b[A-Z]{1,3}\d{1,4}\b""",
        RegexOption.IGNORE_CASE,
    )

    fun frequentLatinEvidence(source: String): List<String> {
        val words = Regex("""\b[A-Z][A-Za-z0-9]{2,}\b""").findAll(source).map { it.value }.toList()
        return words
            .filter { it !in LATIN_STOP && it.length >= 3 }
            .groupingBy { it }.eachCount()
            .filter { it.value >= 2 }
            .keys
            .sortedByDescending { w -> words.count { it.equals(w, ignoreCase = true) } }
    }

    fun distinctiveSourceOrgs(source: String): List<String> {
        val words = Regex("""\b[A-Z][A-Za-z0-9]{2,}\b""").findAll(source).map { it.value }.toList()
        return words
            .filter { it !in LATIN_STOP }
            .groupingBy { it }.eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
    }

    private val SENTENCE_START_MARKS = setOf('.', '!', '?', ':', ';', '"', '“', '‘', '\'', '(', '\n')

    /**
     * 至少有一次出现在句中（前面不是句首标点或段首）的大写拉丁词：句中大写才是专名，
     * 句首的 Asked / Despite 只是首字母大写。
     */
    fun midSentenceProperNouns(source: String): Set<String> {
        val text = source.replace(Regex("""<[^>]+>"""), "\n")
        val out = LinkedHashSet<String>()
        for (m in Regex("""\b[A-Z][A-Za-z0-9]{2,}\b""").findAll(text)) {
            if (m.value in LATIN_STOP) continue
            var i = m.range.first - 1
            while (i >= 0 && text[i] == ' ') i--
            if (i >= 0 && text[i] !in SENTENCE_START_MARKS) out += m.value
        }
        return out
    }

    /** 原文反复出现或段内出现的产品/品牌拉丁专名，用于串台替换。 */
    fun repairTargetProperNoun(source: String): String? {
        val ranked = distinctiveSourceOrgs(source)
        if (ranked.isEmpty()) return null
        return ranked.first()
    }

    data class FamousBrand(
        val destHit: Regex,
        val sourceAllow: List<String>,
        /** 与原文缺失品牌做编辑距离对齐时的拉丁提示（如 Maserati→McLaren）。 */
        val latinHint: String? = sourceAllow.firstOrNull(),
    )

    val FAMOUS_BRANDS = listOf(
        FamousBrand(Regex("奈飞|(?i)\\bNetflix\\b"), listOf("Netflix", "奈飞")),
        FamousBrand(Regex("华纳"), listOf("Warner", "华纳")),
        FamousBrand(Regex("迪士尼|(?i)\\bDisney\\b"), listOf("Disney", "迪士尼")),
        FamousBrand(Regex("(?i)\\bHulu\\b|葫芦"), listOf("Hulu", "葫芦")),
        FamousBrand(Regex("百视达|(?i)\\bBlockbuster\\b"), listOf("Blockbuster", "百视达")),
        FamousBrand(Regex("全家秀"), listOf("全家秀")),
        FamousBrand(Regex("优酷"), listOf("Youku", "优酷")),
        FamousBrand(Regex("爱奇艺"), listOf("iQiyi", "Iqiyi", "爱奇艺")),
        FamousBrand(Regex("腾讯视频"), listOf("Tencent", "腾讯")),
        FamousBrand(Regex("喜加[一戏壹]"), listOf("Steam", "喜加")),
        FamousBrand(Regex("\\bHBO\\b"), listOf("HBO")),
        // 赛车/车企串台（小模型常把 Ford/Genesis/McLaren 换成奥迪/起亚/玛莎拉蒂/吉尼斯等）
        FamousBrand(Regex("奥迪|(?i)\\bAudi\\b"), listOf("Audi", "奥迪"), latinHint = "Audi"),
        FamousBrand(Regex("起亚|(?i)\\bKia\\b"), listOf("Kia", "起亚"), latinHint = "Kia"),
        FamousBrand(Regex("(?i)\\bTesla\\b|特斯拉"), listOf("Tesla", "特斯拉"), latinHint = "Tesla"),
        FamousBrand(Regex("奔驰|(?i)\\bMercedes\\b|梅赛德斯"), listOf("Mercedes", "Benz", "奔驰", "梅赛德斯"), latinHint = "Mercedes"),
        FamousBrand(Regex("玛莎拉[蒂齐]|(?i)\\bMaserati\\b"), listOf("Maserati", "玛莎拉蒂", "玛莎拉齐"), latinHint = "Maserati"),
        FamousBrand(Regex("吉尼斯|捷尼斯|捷尼瓦特|捷尼瓦|捷尼赛思|现代途胜|途胜|(?i)\\bGuinness\\b|(?i)\\bTucson\\b|(?i)\\bHyundai\\b"), listOf("Guinness", "吉尼斯", "捷尼斯", "捷尼瓦特", "捷尼瓦", "捷尼赛思", "现代途胜", "途胜", "Tucson", "Hyundai"), latinHint = "Genesis"),
        FamousBrand(Regex("吉利|(?i)\\bGeely\\b"), listOf("Geely", "吉利"), latinHint = "Genesis"),
    )

    /**
     * 中英品牌成对：译文已用中文名时，残留拉丁专名收成同一中文名。
     * 仅列常见车企/科技品牌，避免无依据地汉化普通英文词。
     */
    val LATIN_CJK_BRAND_PAIRS = listOf(
        "Ford" to "福特",
        "Toyota" to "丰田",
        "Honda" to "本田",
        "Nissan" to "日产",
        "Porsche" to "保时捷",
        "Ferrari" to "法拉利",
        "Peugeot" to "标致",
        "Cadillac" to "凯迪拉克",
        "Genesis" to "捷尼赛思",
        "McLaren" to "迈凯伦",
        "BMW" to "宝马",
        "Audi" to "奥迪",
        "Tesla" to "特斯拉",
        "Mercedes" to "奔驰",
    )

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in a.indices) {
            cur[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                cur[j + 1] = minOf(cur[j] + 1, prev[j + 1] + 1, prev[j] + cost)
            }
            for (j in prev.indices) prev[j] = cur[j]
        }
        return prev[b.length]
    }
}
