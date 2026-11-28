package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferencePhaseUpdatePolicy
/**
 * 基础设施阶段（加载模型中/准备中/缓冲中…）不得覆写业务阶段（v14810 bug1）。
 */
class InferencePhaseUpdatePolicyTest {

    @Test
    fun `infra phase skipped when business phase present`() {
        assertTrue(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "生成画像总结⋯",
                incomingPhase = "加载模型中",
            ),
        )
    }

    @Test
    fun `infra phase applied when no current phase`() {
        assertFalse(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "",
                incomingPhase = "加载模型中",
            ),
        )
    }

    @Test
    fun `infra phase applied over another infra phase`() {
        assertFalse(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "准备中",
                incomingPhase = "加载模型中",
            ),
        )
        assertFalse(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "加载模型中",
                incomingPhase = "缓冲中⋯3 秒",
            ),
        )
    }

    @Test
    fun `cooldown phase skipped when business phase present`() {
        assertTrue(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "收集特征⋯",
                incomingPhase = "缓冲中⋯3 秒",
            ),
        )
    }

    @Test
    fun `business phase always applies`() {
        assertFalse(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "加载模型中",
                incomingPhase = "收集特征⋯",
            ),
        )
        assertFalse(
            InferencePhaseUpdatePolicy.shouldSkipInfraPhaseOverwrite(
                currentPhase = "生成画像总结⋯",
                incomingPhase = "生成中",
            ),
        )
    }

    @Test
    fun `generation start reported only when current is infra or empty`() {
        assertTrue(InferencePhaseUpdatePolicy.shouldReportGenerationStart(""))
        assertTrue(InferencePhaseUpdatePolicy.shouldReportGenerationStart("加载模型中"))
        assertTrue(InferencePhaseUpdatePolicy.shouldReportGenerationStart("准备中"))
        assertTrue(InferencePhaseUpdatePolicy.shouldReportGenerationStart("缓冲中⋯2 秒"))
        assertFalse(InferencePhaseUpdatePolicy.shouldReportGenerationStart("分段摘要中"))
        assertFalse(InferencePhaseUpdatePolicy.shouldReportGenerationStart("合并摘要中"))
        assertFalse(InferencePhaseUpdatePolicy.shouldReportGenerationStart("生成画像总结⋯"))
        assertFalse(InferencePhaseUpdatePolicy.shouldReportGenerationStart("分类中 (2/5)"))
    }
}
