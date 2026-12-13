package com.xmankevin.lightspot.data.llm.translate

/**
 * 端侧/云侧「翻译」落库前的正文规范化：剥离占位符泄漏（如 LINK:、孤立 `[`），避免进入 WebView。
 *
 * 链接回填不再依赖模型输出 `[LINK:n]`：任何 `[LINK:…]` / `[LINK：数字]` / 未闭合 `[LINK:9`
 * 都视为灌水，落库前一律删除。href 由 [HtmlLinkParser.applySourceBlockLinksToTranslatedHtml] 按段几何套回。
 */
object TranslationPostProcessor {

    /** 整行泄漏的 LINK: */
    private val LINE_ONLY_LINK = Regex("(?m)^\\s*LINK:\\s*.*$", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE = Regex("[ \\t]{2,}")
    private val LITERAL_NEWLINE = Regex("""\\n""")
    private val LEAKED_DOC_TAGS = Regex("""</?(?:html|body|head|meta)(?:\s[^>]*)?/?>""", RegexOption.IGNORE_CASE)
    private val RUN_OF_UNDERSCORE = Regex("""_{3,}""")
    /**
     * 模型按旧提示词胡写的伪占位：`[LINK:0]`、`[LINK：数字]`、假 id、截断未闭合的 `[LINK:9`。
     */
    private val HALLUCINATED_LINK_TOKEN = Regex(
        """(?i)\u200B?\s*\[LINK\s*[:：][^\]]{0,48}\]?\s*\u200B?""",
    )
    private val INVISIBLE = Regex("""[\u200B\u200C\u200D\u2060\uFEFF]""")
    private val THINK_PAIR = Regex("""(?is)<think\b[^>]*>.*?</think>""")
    private val THINK_CLOSE = Regex("""(?i)</think>""")
    private val THINK_OPEN = Regex("""(?i)<think\b[^>]*>""")
    private val THINK_TAG = Regex("""(?i)</?think\b[^>]*>""")
    private val PARAGRAPH_BREAK = Regex("""(?:\r?\n){2,}""")
    private val NUM_TOKEN = Regex("""\d+(?:\.\d+)?""")

    private fun paragraphsNearDuplicate(a: String, b: String): Boolean {
        val na = a.replace(Regex("\\s+"), "")
        val nb = b.replace(Regex("\\s+"), "")
        if (na.length < 12 || nb.length < 12) return false
        val shorter = minOf(na.length, nb.length).toDouble()
        val longer = maxOf(na.length, nb.length).toDouble()
        if (shorter / longer < 0.55) return false
        val numsA = NUM_TOKEN.findAll(na).map { it.value }.toSet()
        val numsB = NUM_TOKEN.findAll(nb).map { it.value }.toSet()
        if (numsA.isNotEmpty() && numsB.isNotEmpty() && numsA.intersect(numsB).isEmpty()) return false
        val ba = cjkBigrams(na)
        val bb = cjkBigrams(nb)
        if (ba.isEmpty() || bb.isEmpty()) {
            return na.take(24) == nb.take(24) || nb.contains(na.take(20)) || na.contains(nb.take(20))
        }
        val jac = ba.intersect(bb).size.toDouble() / ba.union(bb).size.toDouble()
        return jac >= 0.42
    }

    private fun cjkBigrams(s: String): Set<String> {
        val chars = s.filter { it.code in 0x4E00..0x9FFF }
        if (chars.length < 2) return emptySet()
        return (0 until chars.length - 1).map { chars.substring(it, it + 2) }.toSet()
    }

    fun containsHallucinatedLinkToken(s: String): Boolean = HALLUCINATED_LINK_TOKEN.containsMatchIn(s)

    fun containsModelThinking(s: String): Boolean =
        THINK_PAIR.containsMatchIn(s) || THINK_TAG.containsMatchIn(s)

    /**
     * 端侧偶发泄漏 `<think>` / 无开标签的 `</think>`：保留终稿（最后一个 `</think>` 之后），丢掉思考稿。
     */
    fun stripModelThinking(raw: String): String {
        var s = raw
        s = THINK_PAIR.replace(s, "\n\n")
        val lastClose = THINK_CLOSE.findAll(s).lastOrNull()
        if (lastClose != null) {
            s = s.substring(lastClose.range.last + 1)
        }
        val open = THINK_OPEN.find(s)
        if (open != null) {
            s = s.substring(0, open.range.first)
        }
        s = THINK_TAG.replace(s, "")
        return s.trim()
    }

    /**
     * 同一段被模型写了两遍（思考稿 + 终稿，中间可能已无标签）时只留后一段。
     */
    fun collapseNearDuplicateParagraphs(text: String): String {
        val parts = text.split(PARAGRAPH_BREAK).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size <= 1) return text.trim()
        val kept = mutableListOf<String>()
        for (p in parts) {
            val prev = kept.lastOrNull()
            if (prev != null && paragraphsNearDuplicate(prev, p)) {
                kept[kept.lastIndex] = p
            } else {
                kept.add(p)
            }
        }
        return kept.joinToString("\n\n")
    }

    fun sanitizePlain(raw: String): String {
        var s = stripModelThinking(raw)
        s = stripChatSpecialTokens(s)
        s = collapseNearDuplicateParagraphs(s)
        s = HALLUCINATED_LINK_TOKEN.replace(s, " ")
        s = LINE_ONLY_LINK.replace(s, "")
        s = s.replace(Regex("(?m)^\\s*\\[\\s*$"), "")
        s = LITERAL_NEWLINE.replace(s, "\n")
        s = LEAKED_DOC_TAGS.replace(s, "")
        s = RUN_OF_UNDERSCORE.replace(s, "")
        s = INVISIBLE.replace(s, "")
        s = stripPromptInstructionEcho(s)
        s = stripTranslatorMetaNotes(s)
        s = stripMarkdownArtifacts(s)
        s = stripEllipsisPlaceholder(s)
        s = MULTI_SPACE.replace(s, " ")
        s = stripDanglingBoundaryQuotes(s)
        return s.trim()
    }

    /**
     * 小模型在段首/标签后漏出的省略号占位符（「... text ...」「… content …」）：
     * 仅匹配省略号包夹的占位词（text/content/translation/output/result），不误伤正常省略号行文。
     */
    private val ELLIPSIS_PLACEHOLDER = Regex(
        """(^|>)\s*(?:\.{3}|…)\s*(?:text|content|translation|output|result)\s*(?:\.{3}|…)\s*""",
        RegexOption.IGNORE_CASE,
    )

    internal fun stripEllipsisPlaceholder(text: String): String =
        ELLIPSIS_PLACEHOLDER.replace(text) { m -> m.groupValues[1] }

    /**
     * 聊天模板 / 分词 EOS 泄漏进正文（如 `<|endoftext|>`），落库前一律剥掉。
     */
    private val CHAT_SPECIAL_TOKEN = Regex(
        """<\|(?:endoftext|im_end|im_start|end|start|eot_id|eos)\|>|</?\s*s\s*>|<\|[^|]{0,32}\|>""",
        RegexOption.IGNORE_CASE,
    )

    internal fun stripChatSpecialTokens(text: String): String =
        CHAT_SPECIAL_TOKEN.replace(text, "").replace(Regex("""[ \t]{2,}"""), " ").trim()

    /** 段末句号后多出来的英文/弯引号（模型收束残留）。 */
    internal fun stripDanglingBoundaryQuotes(text: String): String =
        text.replace(Regex("""([。！？])["“”''']+\s*(?=\n|$)"""), "$1")

    /**
     * 小模型常把 user/system 里的翻译约束整句抄进正文。按句剥除，不依赖某一篇文章。
     */
    private val PROMPT_ECHO_SENTENCE = Regex(
        """[^。！？\n]*?(?:Q\s*[1-4]\s*[–\-—~～到至]\s*Q\s*[1-4]|Q1[–\-—]Q4)[^。！？\n]*?(?:季度|第\s*N\s*季)[^。！？\n]*[。．]?""" +
            """|[^。！？\n]*?不要(?:把|将)?原(?:文|始)?(?:机构|公司|品牌)?(?:名称)?改[成为][^。！？\n]*[。．]?""" +
            """|[^。！？\n]*?不要译[成为]影视剧[^。！？\n]*[。．]?""",
    )

    // 长英文引用可能完全没有中文句号。先筛必含词，避免逐字符回溯整行。
    private fun mayContainInstructionEcho(text: String): Boolean =
        text.contains("不要") || ('Q' in text && '季' in text)

    internal fun stripPromptInstructionEcho(text: String): String {
        var s = text
        if (mayContainInstructionEcho(s)) s = PROMPT_ECHO_SENTENCE.replace(s, "")
        s = s.replace(Regex("""[ \t]{2,}"""), " ")
        s = s.replace(Regex("""\n{3,}"""), "\n\n")
        return s.trim()
    }

    /**
     * 译注 / 译法讨论 / 自我修正：一律不是正文。
     */
    private val META_PAREN = Regex(
        """[（(]\s*(?:注[:：]|此处|若需|因指令|指令要求|保留原|官方中文|简体中文对应|强调[「"]?不将|应译为)[^）)]{0,280}[）)]""",
    )
    private val META_BLOCK = Regex(
        // 行首：说明/注意/修正（允许 **说明：** 这类 markdown 加粗）
        """(?m)^[ \t]*(?:\*{1,2}|＊)?\s*(?:注意|修正|说明|更正)\s*(?:\*{1,2})?\s*[:：].*$""" +
            """|(?:注意|修正)\s*[:：][^\n]{0,400}""" +
            """|修正后[^\n]{0,240}""" +
            """|更正并[^\n]{0,240}""" +
            """|简化输出[^\n]{0,120}""" +
            """|准确对应\s*[:：][^\n]{0,200}""" +
            """|应译为[「"'][^「"']{1,40}[」"'][^\n。！？]{0,80}""" +
            """|官方中文译名[^\n。！？]{0,80}""" +
            """|重新调整为准确语境[^\n]*""" +
            """|根据上下文逻辑[^\n]*""",
    )
    /** 句末后紧跟译注：保留句号，只剥「**说明：**…」 */
    private val META_INLINE_AFTER_SENTENCE = Regex(
        """([。！？])\s*(?:\*{1,2}|＊)?\s*(?:注意|修正|说明|更正)\s*(?:\*{1,2})?\s*[:：][^\n]*""",
    )
    /** 译法讨论续行（「用户提供的输入…」「在中文语境下…」），不是正文。 */
    private val META_DIGRESSION_LINE = Regex(
        """(?m)^[ \t]*(?:用户提供的输入|在中文语境下|通常直接使用[「"'].{0,24}[」"']来指代|指的是(?:汽车)?制造商)[^\n]*$""",
    )
    /**
     * 「因此，“真实译文…”」：说明块末尾常把正文塞进引号；剥译注时回收引号内句子。
     */
    private val META_THEREFORE_SALVAGE = Regex(
        """因此[，,]\s*[「『"'\u201C\u201D]([^」』"'\u201C\u201D\n]{4,240})""",
    )
    private val META_TAIL = Regex(
        """(?:因指令要求|若需保留中文|公认的简体中文对应|将其翻译为其公认|官方中文译名|更正并简化|简化输出以符合)[^\n]*$""",
    )

    /**
     * 模型拒译 / 把翻译指令当成正文：短标题段尤其容易把整段写成「无法完成翻译…」。
     */
    private val TRANSLATION_REFUSAL = Regex(
        """无法完成翻译|我无法(?:完成)?翻译|我不能翻译|作为翻译助手|翻译助手本身|“翻译助手”|并未提供.{0,24}源文本|请提供(?:原文|源文本)|指示我作为""",
    )

    internal fun stripTranslatorMetaNotes(text: String): String {
        // 先捞「因此，“正文”」再剥译注，避免 salvage 与说明块一起被删掉
        val salvages = META_THEREFORE_SALVAGE.findAll(text).map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
        var s = META_PAREN.replace(text, "")
        s = META_INLINE_AFTER_SENTENCE.replace(s, "$1")
        s = META_BLOCK.replace(s, "")
        s = META_DIGRESSION_LINE.replace(s, "")
        // 残留的「因此，“…”」整段去掉（正文已 salvage）
        s = META_THEREFORE_SALVAGE.replace(s, "")
        s = META_TAIL.replace(s, "")
        s = TRANSLATION_REFUSAL.replace(s, "")
        for (cap in salvages) {
            val normalized = cap.trim().trimEnd('。', '！', '？', '.', '!', '?')
            if (normalized.length >= 4 && !s.contains(normalized.take(minOf(12, normalized.length)))) {
                s = s.trimEnd() + "\n" + normalized + "。"
            }
        }
        s = s.replace(Regex("""[ \t]{2,}"""), " ")
        s = s.replace(Regex("""\n{3,}"""), "\n\n")
        return s.trim()
    }

    fun containsPromptLeakOrTranslatorMeta(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty()) return false
        if (CHAT_SPECIAL_TOKEN.containsMatchIn(s)) return true
        if (mayContainInstructionEcho(s) && PROMPT_ECHO_SENTENCE.containsMatchIn(s)) return true
        if (META_PAREN.containsMatchIn(s)) return true
        if (META_INLINE_AFTER_SENTENCE.containsMatchIn(s)) return true
        if (META_BLOCK.containsMatchIn(s)) return true
        if (META_DIGRESSION_LINE.containsMatchIn(s)) return true
        if (META_TAIL.containsMatchIn(s)) return true
        if (s.contains("不要译成影视剧") || s.contains("不要译为影视剧") ||
            s.contains("不要把原文机构") || s.contains("不要把原始公司")
        ) {
            return true
        }
        if (s.contains("因指令要求") || s.contains("若需保留中文")) return true
        if (s.contains("应译为") || s.contains("官方中文译名") || s.contains("重新调整为准确语境")) return true
        if (s.contains("修正后") || s.contains("更正并") || s.contains("简化输出")) return true
        if (s.contains("用户提供的输入") || s.contains("在中文语境下")) return true
        if (Regex("""(?:\*{1,2})?说明(?:\*{1,2})?\s*[:：]""").containsMatchIn(s)) return true
        if (Regex("""修正\s*[:：]""").containsMatchIn(s)) return true
        if (TRANSLATION_REFUSAL.containsMatchIn(s)) return true
        return false
    }

    private val FISCAL_Q = Regex("""\bQ([1-4])\b""", RegexOption.IGNORE_CASE)
    private val TV_SEASON = Regex("""\bseasons?\b""", RegexOption.IGNORE_CASE)
    private val CN_QUARTER = mapOf(1 to "一", 2 to "二", 3 to "三", 4 to "四")

    /**
     * 原文是财季 Q1–Q4 / quarter、且没有 TV season 时：把「第N季」修成「第N季度」。
     */
    fun repairFiscalQuarterTerms(source: String, dest: String): String {
        if (dest.isBlank() || source.isBlank()) return dest
        if (TV_SEASON.containsMatchIn(source)) return dest
        val qs = FISCAL_Q.findAll(source).map { it.groupValues[1].toInt() }.toSet()
        val hasQuarterWord = Regex("""\bquarters?\b|\bquarterly\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)
        if (qs.isEmpty() && !hasQuarterWord) return dest
        var out = dest
        val nums = if (qs.isNotEmpty()) qs else setOf(1, 2, 3, 4)
        for (q in nums) {
            val cn = CN_QUARTER.getValue(q)
            out = out.replace(Regex("第${cn}季(?!度)"), "第${cn}季度")
            out = out.replace(Regex("第${q}季(?!度)"), "第${q}季度")
        }
        return out
    }

    /**
     * 中文为主的段落里，删掉后接的整句英文续写（专名单词保留）。
     */
    fun stripRunawayEnglishContinuation(dest: String): String {
        if (!TranslationChunkQuality.hasRunawayEnglishContinuation(dest)) return dest
        var s = dest
        Regex("""(?:^|\n|[。！？]\s*)([A-Z][A-Za-z0-9'%,.\- ]{48,}[.!?]?)""")
            .findAll(dest)
            .toList()
            .asReversed()
            .forEach { m ->
                val g = m.groups[1] ?: return@forEach
                val words = g.value.trim().split(Regex("\\s+")).filter { it.any { c -> c.isLetter() } }
                if (words.size >= 8) {
                    s = s.removeRange(g.range)
                }
            }
        return s.replace(Regex("""\n{3,}"""), "\n\n").trim()
    }

    /**
     * 云端逐项返回的是已对齐的可见文本。只做无损的段内规范化；不能按句数截尾、
     * 去重相似段、删除引用中的小写词或把短标题换回原文。异常交给分批器重译。
     */
    internal fun polishCloudPiece(source: String, dest: String, chinese: Boolean): String {
        val clean = sanitizePlain(dest)
        if (!chinese || clean.none { it.code in 0x4E00..0x9FFF }) return clean
        val simplified = preferSimplifiedChinese(clean)
        val fiscal = repairFiscalQuarterTerms(source, simplified)
        return TranslationInstitutionGlossary.repair(source, TranslationEnglishMonths.repair(source, fiscal))
    }

    fun polishAgainstSource(source: String, dest: String): String {
        var s = sanitizePlain(dest)
        s = preferSimplifiedChinese(s)
        s = stripRunawayEnglishContinuation(s)
        s = repairFiscalQuarterTerms(source, s)
        s = collapseRedundantAdjustedPhrasing(s)
        s = TranslationChunkQuality.softRepairAbsentBrandsAndPlaceholders(source, s)
        s = TranslationChunkQuality.softRepairNearMissNumbers(source, s)
        s = TranslationChunkQuality.softRepairTruncatedCategoryCodes(source, s)
        s = TranslationChunkQuality.softRepairFiftyYearsAsFifthAnniversary(source, s)
        // 源语接地两层：月表、机构表。人名 / 标题金句 / 搭配不在这两层。
        s = TranslationEnglishMonths.repair(source, s)
        s = TranslationInstitutionGlossary.repair(source, s)
        s = TranslationChunkQuality.stripLeftoverLowercaseSourceWords(source, s)
        s = TranslationChunkQuality.stripLeadingOrphanListIndex(source, s)
        s = stripRedundantSameNameParens(s)
        s = stripCrossBrandGlossParens(source, s)
        s = stripUnsourcedGroupSuffix(source, s)
        s = repairPayToAirMisdirectedToPlatform(source, s)
        s = repairNthTimeInYears(source, s)
        s = repairMediaProgrammingNotCoding(source, s)
        s = repairPriceHikeNotStockPrice(source, s)
        s = TranslationChunkQuality.clipDestToSourceSentenceBudget(source, s)
        s = TranslationChunkQuality.fallbackTinyHeadingIfBloated(source, s)
        return s.trim()
    }

    /**
     * 端侧译文目标为简体中文时，把偶发繁体段收成简体（ICU Traditional-Simplified）。
     * 对已是简体的文本基本幂等；ICU 不可用时原样返回。
     */
    internal fun preferSimplifiedChinese(text: String): String {
        if (text.none { it.code in 0x4E00..0x9FFF }) return text
        return runCatching {
            android.icu.text.Transliterator.getInstance("Traditional-Simplified").transliterate(text)
        }.getOrDefault(text)
    }

    /**
     * 「调整后的经调整后 EBITDA」一类叠床架屋：小模型把 adjusted 译两遍。
     */
    internal fun collapseRedundantAdjustedPhrasing(text: String): String {
        var s = text
        s = Regex("""调整后的?\s*经\s*调整后""").replace(s, "调整后")
        s = Regex("""经\s*调整后的?\s*调整后""").replace(s, "调整后")
        s = Regex("""经\s*调整后的?\s*经\s*调整后""").replace(s, "调整后")
        return s
    }

    /** 拉丁专名后的同名括注，如 Brand（Brand）。 */
    internal fun stripRedundantSameNameParens(text: String): String =
        Regex(
            """\b([A-Za-z][A-Za-z0-9]+)\s*[（(]\s*\1\s*[）)]""",
            RegexOption.IGNORE_CASE,
        ).replace(text, "$1")

    /**
     * 译文把两个原文机构叠成「A（B）」括注。保留先行专名。
     */
    internal fun stripCrossBrandGlossParens(source: String, dest: String): String {
        val orgs = Regex("""\b[A-Z][A-Za-z0-9]{2,}\b""").findAll(source).map { it.value }.toSet()
        if (orgs.size < 2) return dest
        return Regex(
            """([A-Za-z][A-Za-z0-9]+)\s*[（(]\s*([A-Za-z][A-Za-z0-9]+(?:\s+[A-Z][A-Za-z0-9]+)*)\s*[）)]""",
        ).replace(dest) { m ->
            val head = m.groupValues[1]
            val inner = m.groupValues[2]
            val innerCompact = inner.replace(" ", "")
            val headInSource = orgs.any { it.equals(head, ignoreCase = true) }
            val innerInSource = orgs.any {
                it.equals(inner, ignoreCase = true) || it.equals(innerCompact, ignoreCase = true)
            }
            val same = head.equals(innerCompact, ignoreCase = true) ||
                head.equals(inner, ignoreCase = true)
            if (headInSource && innerInSource && !same) head else m.value
        }
    }

    /** 原文该品牌后没有 Group/Pictures 等时，去掉译文硬加的「集团/影业/频道」等。 */
    internal fun stripUnsourcedGroupSuffix(source: String, dest: String): String =
        Regex("""\b([A-Z][A-Za-z0-9]+)\s*(集团|影业|影视|工作室|频道)""").replace(dest) { m ->
            val brand = m.groupValues[1]
            val suffix = m.groupValues[2]
            val allow = when (suffix) {
                "集团" -> "Group|Holdings|Corporation|Corp"
                "影业", "影视" -> "Pictures|Films|Studios"
                "工作室" -> "Studios|Workshop"
                "频道" -> "Channel|Network"
                else -> ""
            }
            val sourced = allow.isNotEmpty() && Regex(
                """\b${Regex.escape(brand)}\s+(?:$allow)\b""",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(source)
            if (sourced) m.value else brand
        }

    /**
     * 原文是 pay … to air … on PLATFORM，译文却写成「向 PLATFORM 支付」（把播出平台当成收款方）。
     */
    internal fun repairPayToAirMisdirectedToPlatform(source: String, dest: String): String {
        val platforms = Regex(
            """\bpay\b.{0,180}?\bto air\b.{0,160}?\bon\s+([A-Z][A-Za-z0-9]+)""",
            setOf(RegexOption.IGNORE_CASE),
        ).findAll(source).map { it.groupValues[1] }.toSet()
        if (platforms.isEmpty()) return dest
        var s = dest
        for (p in platforms) {
            s = Regex("""向\s*${Regex.escape(p)}\s*支付""").replace(s, "支付")
            s = Regex("""支付给\s*${Regex.escape(p)}""").replace(s, "支付")
        }
        return s
    }

    private val EN_ORDINAL_CN = mapOf(
        "first" to "一", "second" to "二", "third" to "三", "fourth" to "四",
        "fifth" to "五", "sixth" to "六", "seventh" to "七", "eighth" to "八",
        "ninth" to "九", "tenth" to "十",
    )
    private val EN_COUNT_CN = mapOf(
        "two" to "两", "three" to "三", "four" to "四", "five" to "五",
        "six" to "六", "seven" to "七", "eight" to "八", "nine" to "九", "ten" to "十",
        "2" to "两", "3" to "三", "4" to "四", "5" to "五",
        "6" to "六", "7" to "七", "8" to "八", "9" to "九", "10" to "十",
    )

    /**
     * 「for the Nth time in M years」被译成「第 M 年」（把次数当成年份）。
     */
    internal fun repairNthTimeInYears(source: String, dest: String): String {
        val m = Regex(
            """for the (first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth) time in (two|three|four|five|six|seven|eight|nine|ten|\d+) years""",
            RegexOption.IGNORE_CASE,
        ).find(source) ?: return dest
        val nth = EN_ORDINAL_CN[m.groupValues[1].lowercase()] ?: return dest
        val years = EN_COUNT_CN[m.groupValues[2].lowercase()] ?: return dest
        if (dest.contains("第${nth}次")) return dest
        val yearUnit = if (years == "两") "两" else years
        return Regex("""第${yearUnit}年(?![度代纪])""").replaceFirst(dest, "${yearUnit}年中的第${nth}次")
    }

    /**
     * 媒体语境的 programming（节目）被译成「编程」。原文无 software/coding 时收回。
     */
    internal fun repairMediaProgrammingNotCoding(source: String, dest: String): String {
        if (!Regex("""\bprogramming\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)) return dest
        if (Regex("""\b(software|coding|programmer|compiler|source code)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(source)
        ) {
            return dest
        }
        var s = dest
        s = s.replace("编程内容", "节目")
        s = Regex("""更多编程""").replace(s, "更多节目")
        s = s.replace("编程", "节目")
        return s
    }

    /**
     * 原文是 raise/hike prices，译文却写成「股价」（stock price）。无 stock/share 依据时改为「价格」。
     */
    internal fun repairPriceHikeNotStockPrice(source: String, dest: String): String {
        if (!dest.contains("股价")) return dest
        if (!Regex("""\braises?\s+prices?\b|\bprice\s+hikes?\b|\bprice\s+increase|\braised\s+its\s+prices?\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(source)
        ) {
            return dest
        }
        if (Regex("""\bstock\b|\bshare\s+prices?\b|\bequity\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
            return dest
        }
        return dest.replace("股价", "价格")
    }

    private val TITLE_ENTITY_ECHO = Regex(
        """^([A-Za-z][A-Za-z0-9]*(?:Universal)?)\s*[:：]\s*(?:\1\s*[:：]\s*)+""",
    )
    private val TITLE_TRAILING_JUNK = Regex("""([0-9％%]|[\u4E00-\u9FFF])[`'A-Za-z]+$""")
    private val MARKDOWN_FENCE_LINE = Regex("""(?m)^\s*```(?:[\w+-]*)?\s*$""")
    private val MARKDOWN_BACKTICKS = Regex("""`+""")

    fun stripMarkdownArtifacts(text: String): String {
        var s = MARKDOWN_FENCE_LINE.replace(text, "")
        s = MARKDOWN_BACKTICKS.replace(s, "")
        return s.trim()
    }

    /**
     * 标题不得带 HTML。占位符路径若误用「保留标签」提示，模型会在标题末补 `</div></p></body></html>`。
     */
    fun sanitizeTitle(raw: String): String {
        var visible = runCatching {
            org.jsoup.Jsoup.parseBodyFragment(stripModelThinking(raw)).body().text().replace('\u00A0', ' ')
        }.getOrDefault(LEAKED_DOC_TAGS.replace(stripModelThinking(raw), ""))
        visible = TITLE_ENTITY_ECHO.replace(visible, "")
        visible = stripPromptInstructionEcho(visible)
        visible = stripTranslatorMetaNotes(visible)
        visible = stripMarkdownArtifacts(visible)
        visible = TITLE_TRAILING_JUNK.replace(visible, "$1")
        return MULTI_SPACE.replace(visible, " ").trim()
    }
}
