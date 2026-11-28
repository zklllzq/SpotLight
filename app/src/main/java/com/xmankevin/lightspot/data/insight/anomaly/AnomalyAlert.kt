package com.xmankevin.lightspot.data.insight.anomaly

import kotlinx.serialization.Serializable
import com.xmankevin.lightspot.data.model.FeedItem
import java.net.URI
import java.security.MessageDigest
import java.text.Normalizer

/**
 * AI 分流给出的「异常变化提醒」（统计规则落地，不向分类模型要 ANOMALY_ALERT）。
 *
 * - [signature] 用于去重（下拉刷新 / 冷启动重分流同话题只出现一次）与 dismiss 持久化；
 *   计算方式：`sha1(normalize(text) + "|" + kind + "|" + top3Hosts)`，
 *   其中 `normalize` 走 `Normalizer.NFKC` + 小写 + 去除标点。
 * - [enrichState] 用于 UI 渲染联网增强态；初始为 [EnrichState.PENDING]，主路径完成后由
 *   `AnomalyWebEnricher` 异步回填至 [EnrichState.ENRICHED] / [EnrichState.FAILED]，
 *   联网开关关或配额耗尽写 [EnrichState.DISABLED]。
 */
@Serializable
data class AnomalyAlert(
    val text: String,
    val kind: Kind,
    val evidenceLinks: List<String>,
    val signature: String,
    /** 联网检索用资讯标题里的词，不用「本批出现结论反转信号」这类组标题。 */
    val searchQuery: String = "",
    val evidenceSources: List<EvidenceSource>? = null,
    val timeline: List<TimelinePoint>? = null,
    val enrichState: EnrichState = EnrichState.PENDING,
) {
    @Serializable
    enum class Kind {
        /** 旧快照里的来源集中报道。不再生成，上屏和合并时丢弃。 */
        BREAKING,
        REVERSAL,
        DEBUNK,
        SURGE,
    }
    @Serializable
    enum class EnrichState { PENDING, DISABLED, ENRICHED, FAILED }

    @Serializable
    data class EvidenceSource(
        val host: String,
        val title: String,
        val url: String,
        /** 权威域白名单命中为正；0 表示未命中；越大越可信 */
        val trustScore: Int = 0,
        /** 对上的本地资讯链接。空表示这条不是缓存里的一篇。生成落组时写上，首页不再重对。 */
        val cachedArticleLink: String = "",
        /** 这篇资讯的来源名。仅 [cachedArticleLink] 非空时使用。 */
        val cachedArticleSource: String = "",
        /** 这篇资讯的发布时间原文。仅 [cachedArticleLink] 非空时使用。 */
        val cachedArticlePubDate: String = "",
    )

    @Serializable
    data class TimelinePoint(
        /** 可为 `2025-03-10` / `3 月 10 日` / `3 小时前` / `昨日` 等显示文本 */
        val dateOrRelTime: String,
        val summary: String,
        val sourceHost: String,
        /** 这条带时间的网页原文。空则仍可按来源对上 [EvidenceSource.url]。 */
        val url: String = "",
        /** 对上的本地资讯链接。生成落组时从本地来源抄上。 */
        val cachedArticleLink: String = "",
        /** 这篇资讯的来源名。 */
        val cachedArticleSource: String = "",
        /** 这篇资讯的发布时间原文。 */
        val cachedArticlePubDate: String = "",
    )

    companion object {
        /**
         * 计算异常提醒签名。对同一话题的不同文案（大小写 / 全半角 / 标点差异）归一到同一签名，
         * 避免因 LLM 每次措辞微调导致 dismiss 失效。
         *
         * @param evidenceLinks 用于取 Top3 host；与 [FeedItem.link] 一致（HTTP(S) URL）。
         */
        fun computeSignature(
            text: String,
            kind: Kind,
            evidenceLinks: List<String>,
        ): String {
            val normText = normalizeText(text)
            val topHosts = topHostsFromLinks(evidenceLinks, 3)
            val raw = "$normText|${kind.name}|$topHosts"
            return sha1Hex(raw)
        }

        internal fun normalizeText(text: String): String {
            val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC)
            val lower = nfkc.lowercase()
            val sb = StringBuilder(lower.length)
            for (ch in lower) {
                when {
                    ch.isLetterOrDigit() -> sb.append(ch)
                    ch.isWhitespace() -> { /* 折叠空白 */ }
                    else -> { /* 去除所有标点：中英文句读、问叹、引号、连字符等 */ }
                }
            }
            return sb.toString()
        }

        internal fun topHostsFromLinks(links: List<String>, take: Int): String {
            if (links.isEmpty()) return ""
            val counts = LinkedHashMap<String, Int>()
            links.forEach { url ->
                val host = extractHost(url) ?: return@forEach
                counts[host] = (counts[host] ?: 0) + 1
            }
            return counts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(take)
                .joinToString(",") { it.key }
        }

        private fun extractHost(url: String): String? = runCatching {
            val u = URI(url.trim())
            u.host?.removePrefix("www.")?.lowercase()?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        private fun sha1Hex(s: String): String {
            val md = MessageDigest.getInstance("SHA-1")
            val bytes = md.digest(s.toByteArray(Charsets.UTF_8))
            val hex = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                val v = b.toInt() and 0xff
                hex.append("0123456789abcdef"[v ushr 4])
                hex.append("0123456789abcdef"[v and 0x0f])
            }
            return hex.toString()
        }
    }
}
