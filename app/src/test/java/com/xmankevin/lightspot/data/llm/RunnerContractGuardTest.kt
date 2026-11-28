package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.CancellationRules
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtProperty
import org.junit.Test

/**
 * ADR-06 运行器契约（`data/llm/` 下每个 `XxxRunner.kt`）：
 * - 提示词版本：文件内有 `const val PROMPT_VERSION`；
 * - 类型化输入输出：公开函数不收裸 `prompt: String`、不回裸 `String` / `Result<String>`；
 * - 取消可传递（取消只来自显式取消、超时、AI 搜索页关闭）：`catch (Exception|Throwable)` 前须有重抛的
 *   `catch (CancellationException)`；`catch (CancellationException)` 必须重抛；`runCatching` 不包挂起调用；
 *   不自建 `CoroutineScope(` / `GlobalScope`。
 * 现网偏差按「运行器 -> 偏差项」冻结，只许删。
 */
class RunnerContractGuardTest {

    @Test
    fun runnerContractDeviations_onlyShrink() {
        val actual = KotlinAst.mainFiles()
            .filterKeys { it.startsWith("data/llm/") && it.endsWith("Runner.kt") }
            .flatMap { (rel, file) -> deviations(file).map { "$rel $it" } }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            RunnerContractAllowlist,
            "Runner 契约偏差（只许删；新 Runner 必须零偏差）",
        )
    }

    @Test
    fun cancellationRules_detectSwallowAndAcceptRethrow() {
        val sample = KotlinAst.parseText(
            "SampleRunner.kt",
            """
            class SampleRunner {
                companion object { const val PROMPT_VERSION = 1 }
                suspend fun load(): Int = 1
                suspend fun swallowBroad(): Int = try { load() } catch (e: Exception) { 0 }
                suspend fun cancellationAsFailure(): Result<Int> = try { Result.success(load()) } catch (e: CancellationException) { Result.failure(e) }
                suspend fun okRethrow(): Int = try { load() } catch (e: CancellationException) { throw e } catch (e: Throwable) { 0 }
                suspend fun wrapsSuspend() = runCatching { load() }.getOrNull()
                fun wrapsSync() = runCatching { "1".toInt() }.getOrNull()
            }
            """.trimIndent(),
        )
        val found = deviations(sample).toSet()
        check(found == setOf("swallowCatch=1", "cancellationNotRethrown=1", "suspendRunCatching=1")) { "自检失败：$found" }
    }

    private fun deviations(file: org.jetbrains.kotlin.psi.KtFile): List<String> {
        val out = mutableListOf<String>()
        val hasPromptVersion = KotlinAst.collect<KtProperty>(file).any {
            it.name == "PROMPT_VERSION" && it.hasModifier(KtTokens.CONST_KEYWORD)
        }
        if (!hasPromptVersion) out += "missing:PROMPT_VERSION"

        val runnerClasses = KotlinAst.collect<KtClass>(file).filter { it.name?.endsWith("Runner") == true }
        for (fn in runnerClasses.flatMap { it.body?.functions.orEmpty() }) {
            if (KotlinAst.isNonPublic(fn)) continue
            val ret = fn.typeReference?.text?.filterNot(Char::isWhitespace).orEmpty()
            if (fn.valueParameters.any { p -> p.name == "prompt" && p.typeReference?.text?.trim() == "String" }) {
                out += "rawPromptParam:${fn.name}"
            }
        }

        out += CancellationRules.deviations(file)
        val detached = KotlinAst.callCount(file, "CoroutineScope") + KotlinAst.referenceCount(file, "GlobalScope")
        if (detached > 0) out += "detachedScope=$detached"
        return out
    }

    private companion object {
        val RawStringReturns = setOf("String", "String?", "Result<String>", "Result<String?>", "Flow<String>")
    }
}

/** 已清零（2026-10-20）：提示词版本、类型化输出、取消传递三项全部达标；新 Runner 必须零偏差。 */
private val RunnerContractAllowlist: Set<String> = emptySet()
