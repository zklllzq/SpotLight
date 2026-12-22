package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceTelemetry
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.CLOUD_INBOX_TRIAGE_BATCH_SIZE
import com.xmankevin.lightspot.data.llm.inboxtriage.CLOUD_TOPIC_CATALOG_CHUNK_SIZE
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageRunner
import com.xmankevin.lightspot.data.llm.inboxtriage.inboxTriageCloudTextOrEmpty
import com.xmankevin.lightspot.data.llm.summary.MultiSummaryRunner
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityLifecycle
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkRunPendingStore
import com.xmankevin.lightspot.data.llm.orchestration.InboxTriageResumeGate
import com.xmankevin.lightspot.data.llm.orchestration.InsightPendingMergeResult
import com.xmankevin.lightspot.data.llm.orchestration.cancelInboxTriageForegroundWork
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageTerminalBatchResumeReason
import com.xmankevin.lightspot.test.guard.KotlinAst
class InboxTriageCloudTransportGuardTest {

    @Test
    fun invokeCloud_usesChatTextOrChatJson_notArticleSummaryWrapper() {
        val fn = locate("data/llm/engine/LlmCapabilityPrompt.kt")
            .let { KotlinAst.functionTail(it, "invokeCloudLlmForCapability") }
        assertTrue(fn.hasCode("DeepSeekCloudEngine.chatText"))
        assertTrue(fn.hasCode("DeepSeekCloudEngine.chatJson"))
        assertFalse(fn.hasCode("completeCloudPrompt"))
        assertFalse(fn.hasCode("generateArticleSummary"))
        assertFalse(fn.hasCode("generateArticleInsightJson"))
        assertFalse(fn.hasCode("take(8000)"))
        assertFalse(fn.hasText("分点列举"))
    }

    @Test
    fun articleSummaryTruncate_staysOnMultiSummaryRunnerOnly() {
        val runner = locate("data/llm/summary/MultiSummaryRunner.kt")
        assertTrue(runner.hasCode("articlePlainText.take(8000)"))
        val invoke = locate("data/llm/engine/LlmCapabilityPrompt.kt")
            .let { KotlinAst.functionTail(it, "invokeCloudLlmForCapability") }
        assertFalse(invoke.hasCode("take(8000)"))
        assertFalse(invoke.hasText("分点列举"))
    }

    @Test
    fun catalogAndBatch_doNotRaiseTokenBySplittingCatalog() {
        assertEquals(2000, CLOUD_TOPIC_CATALOG_CHUNK_SIZE)
        assertEquals(80, CLOUD_INBOX_TRIAGE_BATCH_SIZE)
    }

    @Test
    fun cloudTriage_doesNotSpendSecondLlmOnReadLater() {
        val runner = locate("data/llm/inboxtriage/InboxTriageRunner.kt")
        val cloudFn = runner.let { KotlinAst.functionTail(it, "triageInboxBucketsCloudExecute") }
        assertFalse(cloudFn.hasCode("runCloudReadLaterOrderPassInTriage"))
        assertFalse(cloudFn.hasCode("resolveReadLaterOrderInSameTriageRun"))
        assertFalse(cloudFn.hasText("稍后读排序"))
        assertFalse(runner.hasCode("fun runCloudReadLaterOrderPassInTriage"))
        assertTrue(cloudFn.hasCode("readLaterOrderFromSameRun = null"))
    }

    @Test
    fun chatText_rethrowsCancellation_andRetryEnsuresActive() {
        val engine = locate("data/llm/DeepSeekCloudEngine.kt")
        val chatText = engine.let { KotlinAst.functionTail(it, "chatText") }
        assertTrue(chatText.hasCode("catch (e: CancellationException)"))
        assertTrue(chatText.hasCode("throw e"))
        val retry = engine.let { KotlinAst.functionTail(it, "retryOnTransientNetwork") }
        assertTrue(retry.hasCode("ensureActive()"))
    }

    @Test
    fun cloudTriage_httpHasHardTimeout_andQueueEndDoesNotRerun() {
        val runner = locate("data/llm/inboxtriage/InboxTriageRunner.kt")
        val helper = runner.let { KotlinAst.functionTail(it, "invokeInboxTriageCloudText") }
        assertFalse(helper.hasCode("withTimeout("))
        assertFalse(helper.hasCode("CloudLlmTimeout.TRIAGE"))
        assertTrue(helper.hasCode("inboxTriageCloudTextOrEmpty()"))
        assertTrue(helper.hasCode("abortRemainingHttp"))
        assertTrue(helper.hasCode("DeepSeekCallGuard.isTimeoutFailure"))
        val engine = locate("data/llm/DeepSeekCloudEngine.kt")
        assertFalse(engine.hasCode("CloudLlmTimeout.TRIAGE"))
        assertFalse(engine.hasCode("triageCloudClient"))
        assertEquals(2, engine.split("callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS").size - 1)
        val retry = engine.let { KotlinAst.functionTail(it, "retryOnTransientNetwork") }
        assertTrue(retry.hasCode("DeepSeekCallGuard.isTimeoutFailure(e)"))
        val routerInvoke = locate("data/llm/engine/LlmCapabilityPrompt.kt")
            .let { KotlinAst.functionTail(it, "invokeCloudLlmForCapability") }
        assertFalse(routerInvoke.hasCode("AiCapability.HOME_INBOX_TRIAGE -> CloudLlmTimeout.TRIAGE"))
        val cloudFn = runner.let { KotlinAst.functionTail(it, "triageInboxBucketsCloudExecute") }
        assertFalse(cloudFn.hasCode("invokeCloudLlmForCapability"))
        assertTrue(cloudFn.hasCode("invokeInboxTriageCloudText"))
        val catalog = runner.let { KotlinAst.functionTail(it, "inferInboxTriageTopicCatalogCloud") }
        assertFalse(catalog.hasCode("invokeCloudLlmForCapability"))
        assertTrue(catalog.hasCode("invokeInboxTriageCloudText"))
        assertFalse(runner.hasCode("fun assignInboxTriageTopicsCloud"))
        assertFalse(runner.hasCode("fun assignInboxTriageTopicsOnDevice"))
        assertFalse(runner.hasCode("fun runInboxTriageTopicCatalogThenAssign"))
        assertFalse(runner.hasText("仅输出一个 JSON 数组"))
        val readLaterPass = runner.let { KotlinAst.functionTail(it, "runOnDeviceReadLaterOrderPass") }
        assertTrue(readLaterPass.hasCode("structuredJsonDecode = false"))
        assertFalse(readLaterPass.hasCode("structuredJsonDecode = true"))
        assertFalse(readLaterPass.hasCode("PREFIX_CACHE_KEY_ARTICLE"))
        assertTrue(cloudFn.hasCode("nameInboxTriageAnomalyAlerts("))
        assertFalse("异常组必须先由模型起出合格主题，运行器不得直接拿规则片段成组", runner.hasCode("AnomalyAlertRuleBuilder"))
        assertFalse(cloudFn.hasCode("parseAnomalyAlertsFromRaw"))
        val vm = locate("ui/screens/HomeViewModelInitTriageRun.kt")
        val collect = vm.substringAfter("InboxTriageResumeGate.resumeRequests.collect")
            .substringBefore("deps.insight.homeForegroundSchedulingContextBridge.register")
        assertTrue(collect.hasCode("isInboxTriageTerminalBatchResumeReason(reason)"))
        assertTrue(collect.hasText("terminal-batch"))
        assertTrue(collect.hasText("card-already-queued"))
        val orchestration = locate("data/llm/orchestration/AiInsightScheduleOrchestration.kt")
        val terminal = orchestration.substringAfter("fun isInboxTriageTerminalBatchResumeReason")
            .substringBefore("data class InsightPendingMergeResult")
        assertTrue(terminal.hasText("cloud-queue-task-end"))
        assertTrue(terminal.hasText("on-device-queue-task-end"))
        assertTrue(terminal.hasText("ai-summary-task-end"))
    }

    @Test
    fun inboxTriageStop_cancelsCloudJob() {
        val providers = locate("data/llm/orchestration/ForegroundWorkResumeProviders.kt")
        val inbox = providers.substringAfter("class HomeInboxTriageForegroundResumeProvider")
            .substringBefore("class HomeAiInsightForegroundResumeProvider")
        assertTrue(inbox.hasCode("override suspend fun cancelForegroundWork"))
        assertTrue(inbox.hasCode("cancelInboxTriageForegroundWork"))
        val lifecycle = locate("data/llm/orchestration/ForegroundCapabilityLifecycle.kt")
        assertTrue(lifecycle.hasCode("fun cancelInboxTriageForegroundWork"))
        val cancelTriage = lifecycle.substringAfter("internal suspend fun cancelInboxTriageForegroundWork")
        val clearIdx = cancelTriage.indexOf("ForegroundWorkRunPendingStore.clearPending")
        val cloudIdx = cancelTriage.indexOf("cancelCloudTask(taskId)")
        val onDeviceIdx = cancelTriage.indexOf("onDeviceTaskQueue.cancelTask(taskId)")
        assertTrue(clearIdx >= 0)
        assertTrue(cloudIdx >= 0)
        assertTrue(onDeviceIdx >= 0)
        assertTrue(clearIdx < cloudIdx)
        assertTrue(clearIdx < onDeviceIdx)
        val vm = locate("ui/screens/InferenceTaskListViewModel.kt")
        val cancelFn = vm.substringAfter("fun cancelForegroundTask")
            .substringBefore("if (task.taskType in listOf")
        assertTrue(cancelFn.hasCode("ForegroundWorkSlot.HomeInboxTriage"))
        val triageStart = cancelFn.indexOf("if (slot == ForegroundWorkSlot.HomeInboxTriage)")
        assertTrue(triageStart >= 0)
        val triageBranch = cancelFn.substring(triageStart, cancelFn.indexOf("return", triageStart))
        val vmClearIdx = triageBranch.indexOf("ForegroundWorkRunPendingStore.clearPending")
        val vmCloudIdx = triageBranch.indexOf("cancelCloudTask(task.taskId)")
        assertTrue(vmClearIdx >= 0)
        assertTrue(vmCloudIdx >= 0)
        assertTrue(vmClearIdx < vmCloudIdx)
        assertTrue(cancelFn.hasCode("cancelCloudTask(task.taskId)"))
        val telemetry = locate("data/llm/cloud/CloudInferenceTelemetry.kt")
        val execute = telemetry.let { KotlinAst.functionTail(it, "executeChat") }
        assertTrue(execute.hasCode("catch (e: CancellationException)"))
        val cancelCatch = execute.substringAfter("catch (e: CancellationException)")
            .substringBefore("catch (e: HttpException)")
        assertTrue(cancelCatch.hasCode("throw e"))
        assertFalse(cancelCatch.hasCode("recordGenericFailure"))
    }

    private fun locate(relative: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            File("../app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 $relative")
    }
}
