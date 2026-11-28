package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ADR-02：对源码文本的断言用 [hasCode]（按词法单元，只看代码）/ [hasText]（只看字符串字面量），
 * 不再用 `contains("…")` / `"…" in 源码`。接收者是否源码由 [SourceReceiverAnalyzer] 追溯判定。
 * 例外：片段含换行或首尾空白的排版断言（空白本身即检查对象）保持 `contains`。
 */
class SourceTextAssertionGuardTest {

    @Test
    fun sourceAssertions_useHasCodeOrHasText() {
        val root = SourceGuard.repoFile("app/src/test/java")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                SourceReceiverAnalyzer.sites(KotlinAst.parse(file))
                    .filterNot { isLayoutNeedle(it.needle.text) }
                    .map { "${file.relativeTo(root).path.replace('\\', '/')}: ${it.needle.text}" }
            }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            hits,
            SourceTextContainsAllowlist,
            "源码文本断言须用 hasCode（代码）/ hasText（字符串内容），禁止 contains(\"…\") / \"…\" in 源码",
        )
    }

    @Test
    fun selfTest_tracesReceiversToSourceReaders() {
        val sample = KotlinAst.parseText(
            "SampleTest.kt",
            """
            class SampleTest {
                private fun source(rel: String): String = SourceGuard.readFamily(rel)
                fun a() {
                    val src = SourceGuard.read("A.kt")
                    val fn = src.let { KotlinAst.functionTail(it, "load") }
                    src.contains("x")
                    fn.contains("y")
                    source("B.kt").substringAfter("fun b").contains("z")
                    "w" in src
                    src.contains("\n    }")
                    SourceGuard.readRaw("C.kt").contains("doc")
                    File("README.md").readCode().contains("md")
                    listOf("a").contains("a")
                    src.hasCode("ok")
                }
            }
            """.trimIndent(),
        )
        val needles = SourceReceiverAnalyzer.sites(sample).filterNot { isLayoutNeedle(it.needle.text) }.map { it.needle.text }
        assertEquals(listOf("\"x\"", "\"y\"", "\"z\"", "\"w\""), needles)
    }

    private fun isLayoutNeedle(literal: String): Boolean {
        val body = literal.removeSurrounding("\"")
        return body.contains("\\n") || body.startsWith(" ") || body.endsWith(" ")
    }

    private companion object {
        val SourceTextContainsAllowlist: Set<String> = emptySet()
    }
}
