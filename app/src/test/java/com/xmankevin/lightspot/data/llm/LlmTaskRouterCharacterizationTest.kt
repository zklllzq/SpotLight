package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
/**
 * Router 门面快照：只锁路由 / 加载 / 引擎原语；禁止再长回队列或 toast。
 */
class LlmTaskRouterCharacterizationTest {

    @Test
    fun facade_exposesRouteLoadAndEnginePrimitives() {
        val router = SourceGuard.readExact("data/llm/LlmTaskRouter.kt")
        assertTrue(router.hasCode("suspend fun willUseOnDeviceForCapability("))
        assertTrue(router.hasCode("fun isCapabilityDisabledNow("))
        assertTrue(router.hasCode("suspend fun isCapabilityDisabled("))
        assertTrue(router.hasCode("internal suspend fun ensureEngineLoaded("))
        // 引擎原语以 Router 扩展函数形式住在 engine/，断言指向真实文件
        val generate = SourceGuard.readExact("data/llm/engine/LlmTaskRouterGenerate.kt")
        assertTrue(generate.hasCode("suspend fun LlmTaskRouter.generateWithTimeout("))
        assertTrue(generate.hasCode("suspend fun LlmTaskRouter.invokeCloudLlmForCapability("))
        val prompt = SourceGuard.readExact("data/llm/engine/LlmCapabilityPrompt.kt")
        assertTrue(prompt.hasCode("suspend fun runCapabilityPrompt("))
    }

    @Test
    fun facade_mustNotOwnQueueOrToast() {
        val src = SourceGuard.readExact("data/llm/LlmTaskRouter.kt")
        assertFalse(src.hasCode("Channel<"))
        assertFalse(src.hasCode("showDisplayToast"))
        assertFalse(src.hasCode("import com.xmankevin.lightspot.ui."))
        assertTrue(SourceGuard.locate("data/llm/cloud/CloudTaskQueue.kt").isFile)
    }
}
