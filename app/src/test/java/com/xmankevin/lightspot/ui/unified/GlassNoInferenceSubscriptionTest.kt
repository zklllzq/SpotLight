package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Task 1.7 RED — 玻璃管线无推理订阅断言。
 *
 * spec `liquid-glass-rendering`：chrome 渲染管线 MUST NOT 订阅推理状态。
 * 断言 `ui/unified/` 目录下所有 .kt 文件不 import / 引用推理状态相关符号：
 * - LlmTaskRouter / PreVecScheduler / OnDeviceTaskQueue / NativeInferenceContentionPolicy
 * - EmbeddingNpuGate / PreVecWorkBlockers / onDeviceLlm / inferenceActive
 *
 * 玻璃与推理协调只应经 [com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator]
 * 单向让路（推理让 UI），不得反向订阅。
 *
 * 本测当前应直接 GREEN（现有架构已解耦，锁契约防回归）。
 */
class GlassNoInferenceSubscriptionTest {

    private val unifiedDir = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified").let { f ->
        if (f.isDirectory) f else File("../app/src/main/java/com/xmankevin/lightspot/ui/unified")
    }

    private val forbiddenPatterns = listOf(
        "LlmTaskRouter",
        "PreVecScheduler",
        "OnDeviceTaskQueue",
        "NativeInferenceContentionPolicy",
        "EmbeddingNpuGate",
        "PreVecWorkBlockers",
        "onDeviceLlm",
        "inferenceActive",
        "LocalInferenceActive",
    )

    @Test
    fun unifiedDirHasNoInferenceSubscription() {
        assertTrue(unifiedDir.isDirectory)
        val ktFiles = unifiedDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("ui/unified 须至少有 1 个 .kt", ktFiles.isNotEmpty())
        ktFiles.forEach { f ->
            val text = f.readCode()
            forbiddenPatterns.forEach { pat ->
                assertFalse(
                    "ui/unified/${f.name} 禁止引用推理符号 '$pat'（玻璃不得订阅推理状态）",
                    text.contains(pat),
                )
            }
        }
    }
}
