package com.xmankevin.lightspot.data.llm.cloud

import com.xmankevin.lightspot.data.llm.BatchWorkStats
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.shouldSubmitBatchForegroundStats
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistory
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundTerminalOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudCredentialFailurePolicyTest {
    @Test
    fun deepSeekMissingMapsToUserFacingCopy() {
        val err = RuntimeException("包了一层", CloudCredentialMissingException.deepSeek())
        assertTrue(CloudCredentialFailurePolicy.isCredentialFailure(err))
        assertEquals(
            CloudCredentialFailurePolicy.DEEPSEEK_MISSING,
            CloudCredentialFailurePolicy.userFacingOrNull(err),
        )
        assertEquals(
            CloudCredentialFailurePolicy.VOLC_MISSING,
            CloudCredentialFailurePolicy.userFacingOrNull(CloudCredentialMissingException.volc()),
        )
    }

    @Test
    fun invalidOrClosedConnectionIsNotMissingCredential() {
        val expired = "播客文案改写使用的 DeepSeek API Key 无效或已过期，请到「设置 → 云端大模型」检查并重新保存 DeepSeek API Key"
        val closed = "播客语音连接在建立后被关闭，请检查「设置 → 云端大模型」中火山引擎 API Key、App-Key、App-Id、Access-Key 是否与控制台一致，或稍后重试"
        assertFalse(CloudCredentialFailurePolicy.isCredentialFailureMessage(expired))
        assertFalse(CloudCredentialFailurePolicy.isCredentialFailureMessage(closed))
        assertFalse(CloudCredentialFailurePolicy.isCredentialFailure(IllegalStateException(expired)))
        assertTrue(CloudCredentialFailurePolicy.isCredentialFailureMessage(CloudCredentialFailurePolicy.VOLC_MISSING))
    }

    @Test
    fun unrelatedFailureIsNotCredential() {
        val err = IllegalStateException("云端没有返回分流结果")
        assertFalse(CloudCredentialFailurePolicy.isCredentialFailure(err))
        assertEquals(null, CloudCredentialFailurePolicy.userFacingOrNull(err))
    }

    @Test
    fun hardFailedOutcomeWritesHistoryEvenWithZeroItems() {
        val stats = BatchWorkStats(durationMs = 1L, processedItemCount = 0)
        assertTrue(
            BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats,
                outcome = BatchForegroundTerminalOutcome.Failed,
                taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            ),
        )
        assertEquals(
            false to false,
            BatchForegroundInferenceHistory.recordSuccessFlags(BatchForegroundTerminalOutcome.Failed),
        )
    }

    @Test
    fun credentialFailureForcesSubmitEvenWithZeroProcessed() {
        val err = CloudCredentialMissingException.deepSeek()
        assertTrue(shouldSubmitBatchForegroundStats(0, isDuplicateRun = false, error = err))
        assertFalse(shouldSubmitBatchForegroundStats(0, isDuplicateRun = false, error = null))
    }
}
