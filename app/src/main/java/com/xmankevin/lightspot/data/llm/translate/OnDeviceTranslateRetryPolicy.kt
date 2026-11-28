package com.xmankevin.lightspot.data.llm.translate

/**
 * 端侧翻译重试边界：禁止整篇再跑 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 的 translateChunked。
 * 段级质量二刷仍在 translateChunked 内部；其它 SUMMARY 能力的 emptyAttempt 不受本对象约束。
 */
object OnDeviceTranslateRetryPolicy {
    /** 端侧 translateToSystemLanguage* 篇级循环次数（只 1 次，失败即失败）。 */
    const val ARTICLE_WIDE_ATTEMPTS = 1

    fun articleWideAttemptRange(): IntRange = 0 until ARTICLE_WIDE_ATTEMPTS

    fun shouldRetryPackedUnit(translated: String): Boolean {
        val t = translated.trim()
        if (t.isEmpty()) return true
        return TranslationChunkQuality.isCharRepeatGarbage(t) ||
            TranslationChunkQuality.bodyContainsUnusableParagraph(t)
    }

    fun sourceFingerprint(
        title: String,
        body: String,
        isHtml: Boolean,
        joinWith: String,
    ): String {
        val payload = buildString {
            append(if (isHtml) 'H' else 'P')
            append('|')
            append(joinWith)
            append('|')
            append(title)
            append('\u0000')
            append(body)
        }
        var hash = 0xcbf29ce484222325UL
        for (ch in payload) {
            hash = hash xor ch.code.toULong()
            hash *= 0x100000001b3UL
        }
        return "${payload.length.toString(16)}:${hash.toString(16)}"
    }

    /**
     * 与 [com.xmankevin.lightspot.data.llm.LlmTaskRouter] 段级 guard 完全同一道门
     * （[OnDeviceTranslateUnitGate]）：空稿、刷屏、跑飞、漏译、假标签、照抄、覆盖不足都算坏段；
     * 空白段不算坏段（结构保留）。禁止只看 HTML 可见字数比（长垃圾会过）。
     */
    fun unitLooksBad(source: String, dest: String, isHtml: Boolean): Boolean =
        !OnDeviceTranslateUnitGate.evaluate(source, dest, isHtml).committed

    fun indicesToRegenerate(
        sourceUnits: List<String>,
        destUnits: List<String>,
        isHtml: Boolean,
    ): List<Int> {
        if (sourceUnits.size != destUnits.size) return sourceUnits.indices.toList()
        return sourceUnits.indices.filter { i ->
            unitLooksBad(sourceUnits[i], destUnits[i], isHtml)
        }
    }

    fun weakestUnitIndex(sourceUnits: List<String>, destUnits: List<String>): Int {
        if (sourceUnits.isEmpty()) return 0
        return sourceUnits.indices.maxBy { i ->
            val src = TranslationChunkQuality.visibleContentCount(
                sourceUnits.getOrElse(i) { "" },
            ).coerceAtLeast(1)
            val dst = TranslationChunkQuality.visibleContentCount(
                destUnits.getOrElse(i) { "" },
            ).coerceAtLeast(1)
            src.toDouble() / dst.toDouble()
        }
    }

    fun regenerateIndicesForDraft(
        draft: OnDeviceTranslateDraft,
        isHtml: Boolean,
    ): List<Int> {
        val flagged = indicesToRegenerate(draft.sourceUnits, draft.destUnits, isHtml)
        if (flagged.isNotEmpty()) return flagged
        if (!draft.failedArticleGuard) return emptyList()
        return listOf(weakestUnitIndex(draft.sourceUnits, draft.destUnits))
    }

    /**
     * 重试入口正文字符串可能和首次不同（全文 HTML vs 列表/blocks）。
     * 指纹对得上、切段后 packed 一致、或篇级已失败留下稿时，必须复用稿，禁止整篇当新任务。
     */
    fun shouldReuseDraftPackedUnits(
        draft: OnDeviceTranslateDraft,
        incomingPacked: List<String>,
        incomingFingerprint: String,
    ): Boolean {
        if (draft.sourceUnits.isEmpty()) return false
        if (draft.sourceFingerprint == incomingFingerprint) return true
        if (draft.sourceUnits == incomingPacked) return true
        return draft.failedArticleGuard
    }

    fun packedUnitsStillBad(draft: OnDeviceTranslateDraft?): Boolean {
        if (draft == null) return false
        if (draft.sourceUnits.isEmpty() || draft.sourceUnits.size != draft.destUnits.size) {
            return true
        }
        return indicesToRegenerate(draft.sourceUnits, draft.destUnits, draft.isHtml).isNotEmpty()
    }

    /** 一篇都没落下才拒成功；有好段则走部分成功，禁止整篇丢掉。 */
    fun shouldRefuseArticleSuccess(draft: OnDeviceTranslateDraft?): Boolean {
        if (draft == null) return false
        return TranslationParagraphCommit.shouldRefuseArticleSuccess(
            draft.sourceUnits,
            draft.destUnits,
            draft.isHtml,
        )
    }

    /**
     * 截断/质量二稿选段。两边都不可用时返回 null，禁止「宁长勿对」拣跑飞长稿。
     */
    fun pickUsableTranslationChunk(source: String, first: String, second: String): String? {
        val a = TranslationPostProcessor.polishAgainstSource(source, first)
        val b = TranslationPostProcessor.polishAgainstSource(source, second)
        val badA = TranslationChunkQuality.isUnusable(source, a)
        val badB = TranslationChunkQuality.isUnusable(source, b)
        if (badA && !badB) return b
        if (badB && !badA) return a
        if (badA && badB) return null
        val leakA = a.isBlank() ||
            TranslationChunkQuality.isCharRepeatGarbage(a) ||
            TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(a)
        val leakB = b.isBlank() ||
            TranslationChunkQuality.isCharRepeatGarbage(b) ||
            TranslationPostProcessor.containsPromptLeakOrTranslatorMeta(b)
        if (leakA && !leakB) return b
        if (leakB && !leakA) return a
        if (leakA && leakB) return null
        val visA = TranslationChunkQuality.visibleContentCount(a)
        val visB = TranslationChunkQuality.visibleContentCount(b)
        val preferred = when {
            visA >= visB * 6 / 5 && visA >= visB + 24 -> a
            visB >= visA * 6 / 5 && visB >= visA + 24 -> b
            else -> {
                val scoreA = TranslationChunkQuality.selectionBadness(source, a)
                val scoreB = TranslationChunkQuality.selectionBadness(source, b)
                if (scoreB < scoreA) b else a
            }
        }
        return preferred.takeUnless { TranslationChunkQuality.isUnusable(source, it) }
    }

    fun lessBadTranslationChunk(source: String, first: String, second: String): String {
        val a = TranslationPostProcessor.polishAgainstSource(source, first)
        val b = TranslationPostProcessor.polishAgainstSource(source, second)
        val scoreA = TranslationChunkQuality.selectionBadness(source, a)
        val scoreB = TranslationChunkQuality.selectionBadness(source, b)
        val picked = if (scoreB < scoreA) b else a
        return picked.ifBlank { a.ifBlank { b } }
    }
}
