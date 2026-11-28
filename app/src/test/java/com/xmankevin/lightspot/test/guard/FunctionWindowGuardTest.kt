package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 守卫取函数体禁止 `substringAfter("fun 甲").substringBefore("fun 乙")` 截窗：
 * 函数改可见性、调顺序或删掉乙时会静默退化成「整份文件」或截错范围。
 * 单函数用 [KotlinAst.functionTail]，有意连带后续辅助函数用 [KotlinAst.functionSpan]。
 */
class FunctionWindowGuardTest {

    @Test
    fun testSources_haveNoFunctionHeaderWindows() {
        val root = SourceGuard.repoFile("app/src/test/java")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file -> functionHeaderWindows(KotlinAst.parse(file)).map { "${file.relativeTo(root)}: $it" } }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            label = "函数头截窗（改用 KotlinAst.functionTail / functionSpan）",
            actual = hits,
            frozen = FunctionWindowAllowlist,
        )
    }

    @Test
    fun selfTest_detectsWindowButIgnoresCommentsAndInnerMarkers() {
        val sample = KotlinAst.parseText(
            "Sample.kt",
            """
            fun bad(src: String) = src.substringAfter("private fun foo(")
                .substringBefore("fun bar(")
            fun badTemplate(src: String, fn: String) = src.substringAfter("fun ${'$'}fn(").substringBefore("\n    fun ")
            // src.substringAfter("fun foo(").substringBefore("fun bar(")
            fun innerMarker(src: String) = src.substringAfter("fun foo(").substringBefore("return")
            fun noFun(src: String) = src.substringAfter("val a").substringBefore("val b")
            """.trimIndent(),
        )
        assertEquals(2, functionHeaderWindows(sample).size)
    }

    private fun functionHeaderWindows(file: KtFile): List<String> =
        KotlinAst.collect<KtDotQualifiedExpression>(file).mapNotNull { dot ->
            val before = dot.selectorExpression as? KtCallExpression ?: return@mapNotNull null
            if (before.calleeExpression?.text != "substringBefore" || !before.firstArgMentionsFun()) return@mapNotNull null
            val receiver = dot.receiverExpression as? KtDotQualifiedExpression ?: return@mapNotNull null
            val after = receiver.selectorExpression as? KtCallExpression ?: return@mapNotNull null
            if (after.calleeExpression?.text != "substringAfter" || !after.firstArgMentionsFun()) return@mapNotNull null
            after.valueArguments.first().text
        }

    private fun KtCallExpression.firstArgMentionsFun(): Boolean =
        valueArguments.firstOrNull()?.text?.let { Regex("""\bfun\s""").containsMatchIn(it) } == true

    private companion object {
        val FunctionWindowAllowlist: Set<String> = emptySet()
    }
}
