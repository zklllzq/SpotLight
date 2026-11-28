package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.data.llm.policy.InferenceEnqueuePolicy
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 云端串行队列「主题分类入 tail」的判定只在 [InferenceEnqueuePolicy]，队列实现不得再按字面量比对。 */
class InferenceEnqueuePolicyCloudTailTest {

    @Test
    fun onlyTopicClassify_goesToCloudTail() {
        assertTrue(InferenceEnqueuePolicy.appendToCloudTail(InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY))
        assertFalse(InferenceEnqueuePolicy.appendToCloudTail(InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE))
        assertFalse(InferenceEnqueuePolicy.appendToCloudTail(InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT))
        assertFalse(InferenceEnqueuePolicy.appendToCloudTail(InferenceTaskCoordinator.TASK_TYPE_FAVORITE_SUMMARY_FULL))
        assertFalse(InferenceEnqueuePolicy.appendToCloudTail("翻译"))
    }

    @Test
    fun cloudTaskQueue_mustUsePolicyNotLiteral() {
        val src = SourceGuard.read("data/llm/cloud/CloudTaskQueue.kt")
        assertTrue(src.hasCode("InferenceEnqueuePolicy.appendToCloudTail(taskType)"))
        assertFalse("CloudTaskQueue 不得再写任务类型字面量「主题分类」", src.hasCode("\"主题分类\""))
        val onDeviceQueue = SourceGuard.read("data/llm/OnDeviceTaskQueue.kt")
        assertFalse("OnDeviceTaskQueue 不得再写任务类型字面量「主题分类」", onDeviceQueue.hasCode("\"主题分类\""))
    }
}
