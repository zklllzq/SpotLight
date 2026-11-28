package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCatchClause
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression

/**
 * 取消传递判定（ADR-03 / ADR-06），供 Runner 契约守卫与所有者取消守卫共用：
 * - `swallowCatch`：宽泛 `catch (Exception|Throwable)` 包住挂起调用，既不重抛、不判取消，前面也没有重抛的 `catch (CancellationException)`；
 * - `cancellationNotRethrown`：`catch (CancellationException)` 既不重抛也不 `ensureActive()`
 *   （捕获自己 `withTimeout` 的 `TimeoutCancellationException` 是合法轮询写法，外层取消抛的不是它）；
 * - `suspendRunCatching`：`runCatching` 的 lambda 里有挂起调用。
 */
object CancellationRules {

    fun deviations(file: KtFile): List<String> {
        val suspendNames = suspendFunctionNames + suspendNamesDeclaredIn(file)
        fun containsSuspendCall(root: PsiElement): Boolean =
            KotlinAst.collect<KtCallExpression>(root).any { it.calleeExpression?.text in suspendNames }
        // try 块里没有挂起调用就收不到取消，宽泛 catch 不算吞取消。
        fun KtCatchClause.guardsSuspendingCode(): Boolean =
            (parent as? KtTryExpression)?.tryBlock?.let { containsSuspendCall(it) } == true

        val out = mutableListOf<String>()
        val clauses = KotlinAst.collect<KtCatchClause>(file)
        val swallow = clauses.count { clause ->
            clause.typeName() in BroadCatchTypes &&
                clause.guardsSuspendingCode() &&
                !clause.rethrowsOrChecksCancellation() &&
                !clause.hasPrecedingCancellationRethrow()
        }
        if (swallow > 0) out += "swallowCatch=$swallow"
        val notRethrown = clauses.count { it.typeName() == "CancellationException" && !it.throwsOrEnsuresActive() }
        if (notRethrown > 0) out += "cancellationNotRethrown=$notRethrown"
        val suspendingRunCatching = KotlinAst.collect<KtCallExpression>(file).count { call ->
            call.calleeExpression?.text == "runCatching" && call.lambdaArguments.any { containsSuspendCall(it) }
        }
        if (suspendingRunCatching > 0) out += "suspendRunCatching=$suspendingRunCatching"
        return out
    }

    private fun suspendNamesDeclaredIn(file: KtFile): Set<String> =
        KotlinAst.collect<KtNamedFunction>(file)
            .filter { it.hasModifier(KtTokens.SUSPEND_KEYWORD) }
            .mapNotNull { it.name }
            .toSet()

    private fun KtCatchClause.typeName(): String? = catchParameter?.typeReference?.text?.trim()?.substringAfterLast('.')

    private fun KtCatchClause.throws(): Boolean =
        catchBody?.let { KotlinAst.collect<KtThrowExpression>(it).isNotEmpty() } == true

    /** 处理完任务级取消后 `ensureActive()`：自身被取消时仍会抛出，等价于重抛。 */
    private fun KtCatchClause.throwsOrEnsuresActive(): Boolean =
        throws() || catchBody?.let { KotlinAst.callCount(it, "ensureActive") > 0 } == true

    private fun KtCatchClause.rethrowsOrChecksCancellation(): Boolean {
        val body = catchBody ?: return false
        return throws() ||
            KotlinAst.referenceCount(body, "CancellationException") > 0 ||
            KotlinAst.callCount(body, "ensureActive") > 0
    }

    /** 同一 try 里更早的 `catch (CancellationException)` 已重抛，后面的宽泛 catch 不会再见到取消。 */
    private fun KtCatchClause.hasPrecedingCancellationRethrow(): Boolean {
        val siblings = (parent as? KtTryExpression)?.catchClauses ?: return false
        return siblings.takeWhile { it !== this }.any { it.typeName() == "CancellationException" && it.throwsOrEnsuresActive() }
    }

    private val BroadCatchTypes = setOf("Exception", "Throwable")

    /** 无类型解析：按名字认挂起调用（工程内全部 `suspend fun` + 协程库常用挂起函数），宁可误报不漏报。 */
    private val suspendFunctionNames: Set<String> by lazy {
        KotlinAst.mainFiles().values.flatMap { suspendNamesDeclaredIn(it) }.toSet() + setOf(
            "delay", "withContext", "withTimeout", "withTimeoutOrNull", "await", "awaitAll", "join",
            "first", "firstOrNull", "collect", "emit", "yield", "withLock", "send", "receive",
        )
    }
}
