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

    /** 冷启动快照没读到时，同步门禁按能力默认值（不运行）拦截；读到后把被拦下、实际已开启的能力交回补触发。 */
    @Test
    fun capabilityGate_coldStartUsesDefaultAndBackfills() {
        val router = SourceGuard.readExact("data/llm/LlmTaskRouter.kt")
        assertTrue(router.hasCode("modelChoiceSnapshot[capability] ?: capability.defaultChoice"))
        assertTrue(router.hasCode("gatedBeforeSnapshot += capability"))
        assertTrue(router.hasCode("suspend fun refreshModelChoiceSnapshot(): List<AiCapability>"))
        val lifecycle = SourceGuard.readExact("core/lifecycle/ProcessLifecycleCoordinator.kt")
        assertTrue(lifecycle.hasCode("ForegroundCapabilityLifecycle.onCapabilityReEnabled(cap)"))
        val home = SourceGuard.readExact("ui/screens/HomeViewModel.kt")
        assertTrue("首帧不得因快照未就绪把 AI 分流打成普通列表", home.hasCode("!llmTaskRouter.modelChoiceSnapshotReady.value ||"))
        val feed = SourceGuard.readExact("ui/screens/HomeViewModelInitFeed.kt")
        assertTrue(feed.hasCode("modelChoiceSnapshotReady.first { it }"))
        assertTrue(feed.hasCode("yesterdayCheckAwaitingSnapshot = null"))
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
