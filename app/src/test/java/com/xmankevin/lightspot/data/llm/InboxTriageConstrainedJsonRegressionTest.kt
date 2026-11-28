package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inboxtriage.parseOnDeviceInboxTriageModelOutput
/**
 * 离线回归：端侧分类若仍吐出旧 JSON 数组（NOW/LATER/SKIP），解析层须能当兼容回退吃下。
 * 活路径已改为三列「索引|类别|堆名」，不再走 JNI logits 掩码。
 */
class InboxTriageConstrainedJsonRegressionTest {

    @Test
    fun parse_jsonArray_goldenCorpus_allSucceed() {
        val cases = listOf(
            1 to """["NOW"]""",
            2 to """["NOW","LATER"]""",
            3 to """["SKIP","NOW","LATER"]""",
            4 to """["NOW","LATER","SKIP","NOW"]""",
            8 to """["NOW","NOW","LATER","SKIP","LATER","SKIP","NOW","LATER"]""",
            24 to "[" + List(24) { listOf("NOW", "LATER", "SKIP")[it % 3] }.joinToString(",") { "\"$it\"" } + "]",
        )
        for ((n, raw) in cases) {
            assertNotNull("n=$n raw=$raw", parseOnDeviceInboxTriageModelOutput(raw, n))
        }
    }

    @Test
    fun parse_logLikeFailures_stillFailWithoutModel() {
        val bad = listOf(
            """| 标题 | 分类 |
                ||---|---|
                || a | NOW |
            """.trimMargin(),
            "以下是结果：\nNOW\nLATER",
            """</think>["NOW","LATER"]""",
            """["现在读","稍后"]""",
            """["NOW","LATER"]""", // length mismatch when expected 3
        )
        for (raw in bad) {
            assertNull(parseOnDeviceInboxTriageModelOutput(raw, 3))
        }
    }
}
