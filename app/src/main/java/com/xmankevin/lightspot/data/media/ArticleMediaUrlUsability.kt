package com.xmankevin.lightspot.data.media

import java.net.URI

/**
 * 正文媒体地址可用性：在绝对化 / Coil 请求之前丢掉哨兵值与 CMS 懒加载桩。
 * 与站点无关；[ArticleMediaUrlPolicy] 只负责 CDN 降质参数洗净。
 */
object ArticleMediaUrlUsability {

    private val SENTINEL_EXACT = setOf(
        "undefined",
        "null",
        "nil",
        "none",
        "n/a",
        "na",
        "void(0)",
        "about:blank",
        "#",
    )

    /**
     * 原始属性值或已绝对化 URL 是否还能当图片 / 海报。
     * `javascript:`、字面哨兵、路径末段哨兵（如 `/undefined`）一律否。
     */
    fun isUsableMediaCandidate(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith('#')) return false
        if (lower in SENTINEL_EXACT) return false
        val path = trimmed.substringBefore('?').substringBefore('#')
        val segment = path.substringAfterLast('/').substringAfterLast('\\').lowercase()
        if (segment in SENTINEL_EXACT) return false
        return true
    }

    /** 空属性绝对化后可能变回正文。片段不参与 HTTP 请求，查询串却可能指向真正的图片。 */
    internal fun isDocumentReference(candidate: String, documentUrl: String?): Boolean {
        if (documentUrl.isNullOrBlank()) return false
        val target = candidate.trim().substringBefore('#')
        val document = documentUrl.trim().substringBefore('#')
        if (target == document) return true
        if (target.substringAfterLast('/') != document.substringAfterLast('/')) return false
        return runCatching { URI(target).normalize() == URI(document).normalize() }.getOrDefault(false)
    }

    /** 现有懒加载占位（1×1、blank、loading.gif 等）。 */
    fun isLikelyLazyPlaceholder(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("data:image") ||
            lower.contains("placeholder") ||
            lower.contains("1x1.") ||
            lower.contains("loading.gif") ||
            lower.contains("lazyload") ||
            lower.contains("blank.gif") ||
            (lower.endsWith(".svg") && !lower.contains("/uploads/"))
    }

    /** 可当海报：候选可用，且不是懒加载占位。 */
    fun isUsableRemotePoster(url: String?): Boolean {
        val u = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (!isUsableMediaCandidate(u)) return false
        if (isLikelyLazyPlaceholder(u)) return false
        return true
    }
}
