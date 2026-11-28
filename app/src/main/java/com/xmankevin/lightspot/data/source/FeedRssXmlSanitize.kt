package com.xmankevin.lightspot.data.source

/**
 * 部分站点 RSS（如爱范儿）会在 CDATA 外写出未转义的裸 `&`
 *（例：`<image>https://…?code=…&</image>`），XmlPullParser 会整源失败，
 * [feedSourceHasVisibleUpdates] 对空拉取返回 false → 该源一直沿用旧缓存、看起来像「刷不到新资讯」。
 *
 * 仅修复 CDATA 外的裸 `&`；CDATA 内原文不动。
 */
internal fun sanitizeRssXmlBareAmpersands(xml: String): String {
    if (xml.isEmpty() || xml.indexOf('&') < 0) return xml
    val n = xml.length
    val out = StringBuilder(n + 32)
    var i = 0
    while (i < n) {
        if (i + 9 <= n && xml.regionMatches(i, "<![CDATA[", 0, 9, ignoreCase = false)) {
            val end = xml.indexOf("]]>", i + 9)
            if (end < 0) {
                out.append(xml, i, n)
                break
            }
            out.append(xml, i, end + 3)
            i = end + 3
            continue
        }
        val c = xml[i]
        if (c == '&') {
            val entityEnd = rssXmlEntityEndExclusive(xml, i)
            if (entityEnd != null) {
                out.append(xml, i, entityEnd)
                i = entityEnd
            } else {
                out.append("&amp;")
                i++
            }
        } else {
            out.append(c)
            i++
        }
    }
    return out.toString()
}

/**
 * 若 [ampIndex] 处为已写好的 XML/HTML 实体（以 `;` 结束），返回实体结束后的下标；否则 null。
 */
internal fun rssXmlEntityEndExclusive(xml: String, ampIndex: Int): Int? {
    if (ampIndex < 0 || ampIndex >= xml.length || xml[ampIndex] != '&') return null
    val semi = xml.indexOf(';', ampIndex + 1)
    if (semi < 0) return null
    // 实体体过长多半是漏写 `;` 的 URL 查询串，不当实体
    if (semi - ampIndex > 48) return null
    val body = xml.substring(ampIndex + 1, semi)
    if (body.isEmpty()) return null
    val ok = when {
        body.equals("amp", ignoreCase = true) ||
            body.equals("lt", ignoreCase = true) ||
            body.equals("gt", ignoreCase = true) ||
            body.equals("quot", ignoreCase = true) ||
            body.equals("apos", ignoreCase = true) -> true
        body.startsWith("#x", ignoreCase = true) -> {
            val hex = body.substring(2)
            hex.isNotEmpty() && hex.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
        }
        body.startsWith("#") -> {
            val digits = body.substring(1)
            digits.isNotEmpty() && digits.all { it.isDigit() }
        }
        else -> body.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' || it == ':' }
    }
    return if (ok) semi + 1 else null
}
