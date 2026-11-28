package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class OnDeviceOutputAnomalyPolicyTest {

    @Test
    fun shortFence_andNonJson_unusableButNoMmapClear() {
        assertTrue(OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput("```"))
        assertTrue(OnDeviceOutputAnomalyPolicy.lacksStructureMarkers("```"))
        assertFalse(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput("```"))
        assertFalse(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap("```", jniGarbageAborted = false))

        assertTrue(OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput("智"))
        assertFalse(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput("智"))
        assertFalse(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap("智", jniGarbageAborted = false))

        // 短同字符串仍只算格式异常
        assertFalse(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput("``````"))
        assertFalse(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap("``````", jniGarbageAborted = false))
    }

    @Test
    fun validJsonShape_notUnusable() {
        val raw = """{"摘要":"测试","标签":["a"]}"""
        assertFalse(OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(raw))
        assertFalse(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap(raw, jniGarbageAborted = false))
    }

    @Test
    fun charSpam_isGraphCorruption_allowsMmapClear() {
        val spam = "!!!!!!!!!"
        assertTrue(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput(spam))
        assertTrue(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap(spam, jniGarbageAborted = false))
    }

    @Test
    fun jniGarbage_allowsMmapClearEvenIfShort() {
        assertTrue(OnDeviceOutputAnomalyPolicy.shouldAutoClearMmap("```", jniGarbageAborted = true))
    }

    @Test
    fun freeformAligned_graphCorruptionOnly() {
        // 自由文本（搜索扩词等）只看构图损坏：缺结构不算
        assertFalse(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput("你好世界扩展词"))
        assertTrue(OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput("!!!!!!!!!!"))
    }

    @Test
    fun charRepeat_72PercentThreshold_minLength12() {
        assertTrue(OnDeviceOutputAnomalyPolicy.isCharRepeatOutput("的的的的的的的的的的的的的的的"))
        assertFalse(OnDeviceOutputAnomalyPolicy.isCharRepeatOutput("的的的的的的"))
        assertFalse(OnDeviceOutputAnomalyPolicy.isCharRepeatOutput("人工智能 -> 科技\n汽车 -> 出行"))
    }

    @Test
    fun garbageLine_blankLowDiversityBangSpamOrNoAlnum() {
        assertTrue(OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine("   "))
        assertTrue(OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine("ababababababababab"))
        assertTrue(OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine("真的吗！！！"))
        assertTrue(OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine("。。。。。。。。。。。。"))
        assertFalse(OnDeviceOutputAnomalyPolicy.looksLikeGarbageLine("苹果发布新款芯片，性能提升 20%"))
    }
}
