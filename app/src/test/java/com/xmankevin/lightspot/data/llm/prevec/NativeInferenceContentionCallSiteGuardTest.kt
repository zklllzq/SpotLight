package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预向量化让路 / generation idle 必须先问 NativeInferenceContentionPolicy。 */
class NativeInferenceContentionCallSiteGuardTest {

    @Test
    fun prevecWaitForGenerationIdle_mustConsultPolicy() {
        val root = checkNotNull(SourceGuard.locate("data/llm/prevec/NativeInferenceContentionPolicy.kt").parentFile) {
            "NativeInferenceContentionPolicy.kt 没有父目录"
        }
        for (file in root.walkTopDown().filter { it.isFile && it.extension == "kt" }) {
            val src = file.readCode()
            if (!src.hasCode("waitForGenerationIdle(")) continue
            if (file.name == "NativeInferenceContentionPolicy.kt") continue
            assertTrue(
                "${file.name} 调用 waitForGenerationIdle 前必须问 NativeInferenceContentionPolicy",
                src.hasCode("NativeInferenceContentionPolicy"),
            )
        }
    }

    @Test
    fun preVecWorkBlockersYield_delegatesToPolicy() {
        val src = SourceGuard.read("data/llm/prevec/PreVecWorkBlockers.kt")
        assertTrue(
            src.hasCode("NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork"),
        )
        assertTrue(
            src.hasCode("NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding") ||
                src.hasCode("shouldYieldPreVectorizationToOnDeviceLlmQueue"),
        )
    }
}
