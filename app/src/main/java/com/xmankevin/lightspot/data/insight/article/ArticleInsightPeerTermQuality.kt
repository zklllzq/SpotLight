package com.xmankevin.lightspot.data.insight.article
/**
 * AI 速览「同类信息 / 变化比较」用的词质量：过滤泛词与过宽关注词，避免把无关资讯当作比较对象。
 */
private val CN_GENERIC_TERMS: Set<String> = setOf(
    // 地域/泛主体（作「重合线索」时极易误连）
    "中国", "美国", "英国", "法国", "德国", "日本", "韩国", "印度", "欧盟", "全球", "国内", "海外", "亚洲", "欧洲",
    // 行业泛称
    "科技", "互联网", "金融", "汽车", "能源", "医疗", "教育", "房地产", "消费", "制造业", "半导体", "人工智能",
    "市场", "行业", "企业", "公司", "集团", "机构", "政府", "部门", "官员", "专家", "人士", "记者", "媒体",
    "数据", "报告", "研究", "分析", "预测", "显示", "表明", "指出", "表示", "认为", "预计", "可能", "可以",
    "已经", "正在", "进行", "通过", "关于", "对于", "目前", "今年", "去年", "今日", "昨日", "近日", "未来",
    "增长", "下降", "上涨", "下跌", "调整", "变化", "影响", "风险", "机会", "挑战", "发展", "政策", "措施",
    "新闻", "消息", "报道", "快讯", "综述", "评论", "观察", "聚焦", "关注", "热点", "话题", "事件", "时间",
    "发布", "宣布", "透露", "回应", "证实", "否认", "澄清", "更新", "修订", "版本", "内容", "标题", "摘要",
    "投资", "融资", "上市", "股价", "业绩", "营收", "利润", "季度", "年度", "用户", "产品", "服务", "业务",
    "芯片", "手机", "汽车", "平台", "应用", "系统", "技术", "创新", "合作", "协议", "签署", "达成", "完成",
)

/** 过短的英文泛词（标题/摘要 token 易撞车） */
private val EN_GENERIC_TERMS: Set<String> = setOf(
    "the", "and", "for", "new", "inc", "llc", "ltd", "ceo", "cfo", "cto", "api", "ai", "it", "us", "uk", "eu",
    "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
)

/**
 * 用户关注词中过「宽」、易在多领域资讯中同时命中者；仅用此类命中**不能**单独支撑「与本文可比较」。
 */
private val BROAD_FOLLOW_TERMS_FOR_PEER: Set<String> = buildSet {
    addAll(
        listOf(
            "科技", "互联网", "金融", "汽车", "能源", "医疗", "消费", "人工智能", "半导体", "芯片", "AI", "5G",
            "美国", "中国", "欧盟", "日本", "韩国", "全球", "市场", "投资", "股市", "宏观", "政策", "数据",
            "公司", "企业", "行业", "媒体", "新闻", "报道",
        )
    )
    addAll(CN_GENERIC_TERMS.filter { it.length == 2 })
}

/** URL/标记/域名碎片：从 RSS 摘要里抽词时易与另一篇的链接重合，不能写进「补充『xxx』」比较句。 */
private val ASCII_URL_MARKUP_NOISE: Set<String> = setOf(
    "http", "https", "www", "com", "org", "net", "edu", "gov", "mil", "int",
    "cn", "io", "co", "tv", "me", "app", "html", "htm", "php", "asp", "jsp",
    "png", "jpg", "jpeg", "gif", "webp", "svg", "css", "js", "json", "xml",
)

/**
 * 中文句式碎片（非实体名）：两文都含时会被当成「重合线索」，填进模板会变成「补充『的说法』」等垃圾句。
 */
private val CN_DISCOURSE_OR_GRAMMAR_FRAGMENTS: Set<String> = setOf(
    "的说法", "报道称", "表示称", "透露称", "指出称", "并称", "强调称",
    "据了解", "消息称", "注意到", "注意到称", "有分析称", "有观点称",
)

/**
 * 门户/科技资讯站**导语模板**碎片：多篇文章同句式，易被抽成「重合词」把星空/臭氧/汽车硬连在一起。
 */
private val CN_NEWS_SITE_BOILERPLATE_FRAGMENTS: Set<String> = setOf(
    "日消息", "日讯", "日讯息", "快讯", "现场", "图源", "配图", "文图",
    "约合", "现汇率", "汇率约", "现汇率约", "现汇率约合", "约合人民币", "美元约",
    "以上", "如下", "据悉", "值得一提的是",
    "数字版发售", "正式发售", "正式上市", "开启预售",
)

/**
 * 作「补充『…』」内词时，单独出现易跨品类误连（车 vs 笔记本都写 OLED）。
 */
private val SHORT_TECH_DISPLAY_MARKERS: Set<String> = setOf(
    "OLED", "HDR", "LCD", "IPS", "SSD", "GPU", "CPU", "fps", "FPS", "K30", "4K30",
)

internal fun isLowSpecificityInsightTerm(term: String): Boolean {
    val t = term.trim()
    if (t.length < 2) return true
    if (t in CN_GENERIC_TERMS) return true
    if (t in CN_DISCOURSE_OR_GRAMMAR_FRAGMENTS) return true
    if (t in CN_NEWS_SITE_BOILERPLATE_FRAGMENTS) return true
    if (t.lowercase() in ASCII_URL_MARKUP_NOISE) return true
    if (t.all { it in '0'..'9' } || t.all { it == '.' || it == '%' || it in '0'..'9' }) return true
    val lower = t.lowercase()
    if (t.length <= 3 && lower in EN_GENERIC_TERMS) return true
    // 纯 ASCII 字母且很短：多为通用缩写（勿把 2～3 个汉字实体名误判为泛词）
    if (t.length <= 3 && t.all { it.isLetter() } && t.all { it.code < 128 }) return true
    return false
}

/**
 * 不能用于「相较…补充『signal』」类展示的词（在 [isLowSpecificityInsightTerm] 之外再挡一层 URL/句式噪音）。
 */
internal fun isUnusableInsightComparisonSignal(term: String): Boolean {
    val t = term.trim()
    if (t.isBlank()) return true
    if (isLowSpecificityInsightTerm(t)) return true
    if (t.lowercase() in ASCII_URL_MARKUP_NOISE) return true
    if (t in CN_DISCOURSE_OR_GRAMMAR_FRAGMENTS) return true
    if (t in CN_NEWS_SITE_BOILERPLATE_FRAGMENTS) return true
    if (t in SHORT_TECH_DISPLAY_MARKERS) return true
    // 仍像 URL 路径片段：全小写字母数字连字符且偏短
    if (t.length <= 12 && t.matches(Regex("""[a-z][a-z0-9+._-]{1,20}"""))) {
        if (t.startsWith("http") || t.endsWith("html") || t in listOf("src", "href", "null", "undefined")) return true
    }
    return false
}

/**
 * 模型输出的「相较…补充『inner』」整句是否应丢弃（与 [isUnusableInsightComparisonSignal] 对齐并含导语碎片）。
 */
internal fun isChangeSummaryQuotedFragmentGarbage(inner: String): Boolean {
    val t = inner.trim()
    if (t.isBlank()) return true
    if (isUnusableInsightComparisonSignal(t)) return true
    if (t in CN_NEWS_SITE_BOILERPLATE_FRAGMENTS) return true
    if (t in SHORT_TECH_DISPLAY_MARKERS) return true
    return false
}

internal fun isBroadFollowTermForPeerMatching(term: String): Boolean {
    val t = term.trim()
    if (t.isBlank()) return true
    if (t in BROAD_FOLLOW_TERMS_FOR_PEER) return true
    if (t.length <= 2) return true
    if (t.length <= 3 && t.equals("AI", ignoreCase = true)) return true
    return false
}

/**
 * 是否足以把两条资讯当作「可写进 changeSummary 的同类比较」候选（非近重复标题时）。
 *
 * 策略偏保守：宁可不出 peer，也不要跨品类/仅导语碎片硬连。
 */
internal fun isStrongEnoughArticleInsightPeer(
    titleNearDuplicate: Boolean,
    sharedFollowHitsAll: List<String>,
    specificSharedTerms: List<String>,
    favoriteTagHitsFiltered: List<String>,
    isFavoriteCandidate: Boolean,
): Boolean {
    if (titleNearDuplicate) return true
    val substantiveFollow = sharedFollowHitsAll.filterNot { isBroadFollowTermForPeerMatching(it) }
    val spec = specificSharedTerms
    val strongSpec = spec.filter { it.length >= 4 }
    val strongSpec5 = spec.filter { it.length >= 5 }

    // 收藏：单条标签不再足够；须两条命中标签，或一条「长标签」且另有重合/关注证据，
    // 或单条短标签但标题/摘要重合出 ≥5 字专名（如「奥迪」+「奥迪A6L」）。
    if (isFavoriteCandidate && favoriteTagHitsFiltered.isNotEmpty()) {
        val longTags = favoriteTagHitsFiltered.filter { it.length >= 4 }
        return when {
            favoriteTagHitsFiltered.size >= 2 -> true
            longTags.isNotEmpty() && strongSpec.isNotEmpty() -> true
            longTags.isNotEmpty() && substantiveFollow.isNotEmpty() -> true
            favoriteTagHitsFiltered.size == 1 && strongSpec5.isNotEmpty() -> true
            else -> false
        }
    }

    // 非泛关注词：两条以上；或一条 ≥5 字自定义话题；或一条 + 至少一条 ≥4 字重合词
    if (substantiveFollow.isNotEmpty()) {
        if (substantiveFollow.size >= 2) return true
        val single = substantiveFollow[0]
        if (single.length >= 5) return true
        if (strongSpec.isNotEmpty()) return true
        return false
    }

    // 仅靠标题/摘要抽词重合：至少两条 ≥4 字具体词；或三条以上且含 ≥4 字；或单条 ≥8 字专名
    if (strongSpec.size >= 2) return true
    if (spec.size >= 3 && strongSpec.isNotEmpty()) return true
    if (spec.size == 1 && spec[0].length >= 8) return true

    // 双方仅命中「过宽关注词」、无实质关注词：须两条 ≥4 字重合且其中至少一条 ≥5 字（避免双 4 字泛组合）
    if (sharedFollowHitsAll.isNotEmpty() && substantiveFollow.isEmpty()) {
        return strongSpec.size >= 2 && strongSpec5.isNotEmpty()
    }
    return false
}

/**
 * 主机厂/品牌名（长词优先匹配）；**不含**华为/智驾等供应商词，避免「智驾」把不同车企硬连成同类。
 */
private val AUTOMOTIVE_OEM_BRANDS: List<String> = listOf(
    "阿尔法·罗密欧", "阿尔法罗密欧",
    "一汽奥迪", "一汽大众", "一汽丰田", "一汽红旗",
    "上汽大众", "上汽通用", "上汽通用别克",
    "广汽丰田", "广汽本田", "广汽传祺", "广汽埃安",
    "东风本田", "东风日产", "东风小康",
    "长安福特", "长安马自达", "长安汽车",
    "梅赛德斯-奔驰", "梅赛德斯奔驰", "奔驰", "宝马", "奥迪", "保时捷", "兰博基尼", "宾利",
    "别克", "雪佛兰", "凯迪拉克", "福特", "林肯", "Jeep", "特斯拉",
    "丰田", "本田", "日产", "马自达", "雷克萨斯", "英菲尼迪", "讴歌",
    "大众", "斯柯达", "捷达",
    "比亚迪", "蔚来", "理想", "小鹏", "极氪", "问界", "智界", "享界", "小米汽车", "小米",
    "吉利", "领克", "沃尔沃", "长城", "哈弗", "魏牌", "坦克", "欧拉",
    "奇瑞", "星途", "捷途", "红旗", "宝骏", "五菱",
    "现代", "起亚", "捷尼赛思",
    "劳斯莱斯", "法拉利", "玛莎拉蒂", "迈凯伦", "迈巴赫",
    "阿维塔", "智己", "极狐", "岚图", "深蓝", "腾势", "方程豹",
    "路特斯", "莲花",
).sortedByDescending { it.length }.distinct()

internal fun extractAutomotiveOemBrandHits(text: String): Set<String> {
    val hits = mutableListOf<String>()
    for (brand in AUTOMOTIVE_OEM_BRANDS) {
        if (text.contains(brand)) hits.add(brand)
    }
    return hits.filter { b ->
        hits.none { other -> other != b && other.contains(b) }
    }.toSet()
}

/**
 * 两条资讯是否出现「主机厂/品牌完全对不上」却仍当同类（如奥迪 vs 别克）。
 * 任一侧抽不到品牌名时不启用（避免误杀非车讯）。
 */
internal fun hasAutomotiveOemBrandDisjointConflict(currentText: String, candidateText: String): Boolean {
    val a = extractAutomotiveOemBrandHits(currentText)
    val b = extractAutomotiveOemBrandHits(candidateText)
    if (a.isEmpty() || b.isEmpty()) return false
    return a.intersect(b).isEmpty()
}

/**
 * [ArticleInsight.changeSummary] 若引用《他文标题》作对比，但本篇与所引用文在主机厂品牌上明显不是同一主体，则整句不展示。
 */
fun shouldSuppressChangeSummaryCrossBrand(currentTitle: String, currentDesc: String, changeSummary: String): Boolean {
    val t = changeSummary.trim()
    if (t.isBlank()) return false
    val peerTitle = Regex("""《([^》]{1,120})》""").find(t)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    if (peerTitle.isBlank()) return false
    val currentText = "${currentTitle.trim()}\n${currentDesc.trim()}"
    return hasAutomotiveOemBrandDisjointConflict(currentText, peerTitle)
}
