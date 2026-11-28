package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParameter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ADR-03：新代码的 `CoroutineDispatcher` 经构造注入（默认值可写 `Dispatchers.IO`），单测可替换。
 * 硬编码 `Dispatchers.IO` / `Default` / `Unconfined` 只许出现在构造/函数参数默认值与 `core/graph/` 装配层；
 * 现网其余用法按「文件 -> 次数」冻结在 [HardcodedDispatcherLegacyAllowlist]，只许删或减次数。`Dispatchers.Main` 不在此列。
 */
class DispatcherInjectionGuardTest {

    @Test
    fun hardcodedDispatchers_onlyInInjectionDefaults_orFrozenLegacy() {
        val actual = KotlinAst.mainFiles()
            .filterKeys { !it.startsWith("core/graph/") }
            .mapNotNull { (rel, file) -> hardcodedDispatcherSummary(file)?.let { "$rel $it" } }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            HardcodedDispatcherLegacyAllowlist,
            "硬编码 Dispatchers 冻结清单（只许删或减次数；新代码把 CoroutineDispatcher 做成构造参数，默认值可写 Dispatchers.IO）",
        )
    }

    @Test
    fun selfTest_parameterDefaultsAllowed_bodyUsesCounted() {
        val sample = KotlinAst.parseText(
            "Sample.kt",
            """
            class Repo(private val io: CoroutineDispatcher = Dispatchers.IO) {
                suspend fun load() = withContext(io) { 1 }
                suspend fun bad() = withContext(Dispatchers.IO) { 2 }
                private val cpu = Dispatchers.Default.limitedParallelism(1)
                suspend fun ui() = withContext(Dispatchers.Main) { 3 }
                // withContext(Dispatchers.Unconfined)
            }
            fun helper(d: CoroutineDispatcher = Dispatchers.Default) = d
            """.trimIndent(),
        )
        assertEquals("IO=1 Default=1 Unconfined=0", hardcodedDispatcherSummary(sample))
    }

    private fun hardcodedDispatcherSummary(file: KtFile): String? {
        val counts = DispatcherNames.associateWith { 0 }.toMutableMap()
        KotlinAst.collect<KtDotQualifiedExpression>(file).forEach { dot ->
            val receiver = dot.receiverExpression.text.removePrefix("kotlinx.coroutines.")
            val name = dot.selectorExpression?.text ?: return@forEach
            if (receiver != "Dispatchers" || name !in DispatcherNames) return@forEach
            val inDefault = PsiTreeUtil.getParentOfType(dot, KtParameter::class.java)
                ?.defaultValue?.let { PsiTreeUtil.isAncestor(it, dot, false) } == true
            if (!inDefault) counts[name] = counts.getValue(name) + 1
        }
        if (counts.values.all { it == 0 }) return null
        return DispatcherNames.joinToString(" ") { "$it=${counts.getValue(it)}" }
    }

    private companion object {
        val DispatcherNames = listOf("IO", "Default", "Unconfined")
    }
}
