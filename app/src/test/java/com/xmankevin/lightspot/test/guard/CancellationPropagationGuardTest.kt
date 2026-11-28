package com.xmankevin.lightspot.test.guard

import org.junit.Test

/**
 * ADR-03 取消传递（Runner 以外的所有者）：`*Coordinator` / `*Engine` / `*Scheduler` / `*Queue` / `*Executor`
 * 不得吞掉取消（判定见 [CancellationRules]）。取消只来自显式取消、超时、AI 搜索页关闭；吞掉会让任务队列把
 * 已取消记成完成、超时当普通失败继续跑、底层模型不停。现网偏差按「文件 偏差项」冻结，只许删。
 */
class CancellationPropagationGuardTest {

    @Test
    fun ownersDoNotSwallowCancellation_onlyShrink() {
        val actual = KotlinAst.mainFiles()
            .filterKeys { rel -> OwnerSuffixes.any { rel.endsWith("$it.kt") } }
            .flatMap { (rel, file) -> CancellationRules.deviations(file).map { "$rel $it" } }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            OwnerCancellationAllowlist,
            "所有者吞取消冻结清单（只许删；新所有者必须零偏差）",
        )
    }

    @Test
    fun cancellationRules_selfCheck() {
        val sample = KotlinAst.parseText(
            "SampleCoordinator.kt",
            """
            class SampleCoordinator {
                suspend fun load(): Int = 1
                fun sync(): Int = 1
                suspend fun swallowBroad(): Int = try { load() } catch (e: Exception) { 0 }
                suspend fun syncBroadOk(): Int = try { sync() } catch (e: Exception) { 0 }
                suspend fun notRethrown() { try { load() } catch (e: CancellationException) { log() } }
                suspend fun taskLevelOk() { try { load() } catch (e: CancellationException) { log(); currentCoroutineContext().ensureActive() } }
                suspend fun pollTimeoutOk() { try { withTimeout(500L) { load() } } catch (_: TimeoutCancellationException) { } }
                suspend fun wrapsSuspend() = runCatching { load() }.getOrNull()
                fun wrapsSync() = runCatching { sync() }.getOrNull()
            }
            """.trimIndent(),
        )
        val found = CancellationRules.deviations(sample).toSet()
        check(found == setOf("swallowCatch=1", "cancellationNotRethrown=1", "suspendRunCatching=1")) { "自检失败：$found" }
    }

    private companion object {
        val OwnerSuffixes = listOf("Coordinator", "Engine", "Scheduler", "Queue", "Executor")
    }
}

/** 已清零（2026-10-20）：推理链路 + 进程生命周期 / 迁移 / 文章 / 收藏 / 播客 / 视频 / 图片缓存所有者均不吞取消。 */
private val OwnerCancellationAllowlist: Set<String> = emptySet()
