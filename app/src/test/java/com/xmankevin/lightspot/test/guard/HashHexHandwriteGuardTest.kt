package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘要转十六进制只走 `util/hash`（[com.xmankevin.lightspot.util.hash.sha256Hex] / `toLowerHex`）：
 * 落盘文件名与指纹靠它逐字稳定，禁止各处再手写 `MessageDigest` + `"%02x"`。
 */
class HashHexHandwriteGuardTest {

    @Test
    fun messageDigest_onlyInAllowlistedFiles() {
        val users = digestUsers()
        val offenders = users - MessageDigestAllowlist
        assertTrue("手写 MessageDigest，改用 util/hash 的 sha256Hex / toLowerHex：$offenders", offenders.isEmpty())
        val stale = MessageDigestAllowlist - users
        assertTrue("白名单只许删：以下文件已不再用 MessageDigest，请从 MessageDigestAllowlist 移除：$stale", stale.isEmpty())
    }

    @Test
    fun perByteHexFormat_onlyInHashUtil() {
        val offenders = KotlinAst.mainFiles().filter { (path, file) ->
            path != HASH_UTIL &&
                KotlinAst.collect<KtStringTemplateExpression>(file).any { PerByteHexFormat.containsMatchIn(it.text) }
        }.keys
        assertTrue("手写逐字节十六进制格式，改用 util/hash 的 toLowerHex：$offenders", offenders.isEmpty())
    }

    @Test
    fun selfCheck_detectsHandwrittenDigest() {
        val sample = KotlinAst.parseText(
            "Sample.kt",
            """
            // MessageDigest.getInstance("SHA-256") 只在注释里
            fun a(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            fun b(s: String) = MessageDigest.getInstance("MD5")
            // "%02x" 只在注释里
            fun c(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
            """.trimIndent(),
        )
        val hits = KotlinAst.collect<KtDotQualifiedExpression>(sample).count(::isDigestFactoryCall)
        assertTrue("自检：应识别出 2 处调用（注释不计），实际 $hits", hits == 2)
        val formats = KotlinAst.collect<KtStringTemplateExpression>(sample).count { PerByteHexFormat.containsMatchIn(it.text) }
        assertTrue("自检：应识别出 1 处逐字节格式（注释不计），实际 $formats", formats == 1)
    }

    private fun digestUsers(): Set<String> = KotlinAst.mainFiles().filter { (_, file) ->
        KotlinAst.collect<KtDotQualifiedExpression>(file).any(::isDigestFactoryCall)
    }.keys

    private fun isDigestFactoryCall(expr: KtDotQualifiedExpression): Boolean {
        val call = expr.selectorExpression as? KtCallExpression ?: return false
        return call.calleeExpression?.text == "getInstance" &&
            expr.receiverExpression.text.filterNot(Char::isWhitespace) in DigestReceivers
    }

    private companion object {
        const val HASH_UTIL = "util/hash/Sha256Hex.kt"

        /**
         * 冻结白名单，只许删（2026-12-05 用户选「加守卫禁止手写哈希」时登记）：
         * - util/hash：唯一实现；
         * - AnomalyAlert：SHA-1 签名（算法不同，十六进制已走 toLowerHex），已落盘的 dismiss 记录依赖它；
         * - FeedDescriptionHtmlPolicy：取摘要前 8 字节拼 Long 指纹，不是十六进制。
         */
        val MessageDigestAllowlist = setOf(
            HASH_UTIL,
            "data/insight/anomaly/AnomalyAlert.kt",
            "data/prefs/FeedDescriptionHtmlPolicy.kt",
        )

        val DigestReceivers = setOf("MessageDigest", "java.security.MessageDigest")

        val PerByteHexFormat = Regex("""%02[xX]""")
    }
}
