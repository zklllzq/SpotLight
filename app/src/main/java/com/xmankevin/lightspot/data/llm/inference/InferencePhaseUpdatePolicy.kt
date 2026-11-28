package com.xmankevin.lightspot.data.llm.inference

import com.xmankevin.lightspot.data.llm.InferenceTaskState
/**
 * 基础设施阶段覆写守卫（v14810 bug1）：
 * 「加载模型中」「准备中」「缓冲中…」等基础设施阶段不得覆写业务阶段（收集特征/生成画像总结/分段摘要中等）。
 */
object InferencePhaseUpdatePolicy {

    private val infraExactPhases = setOf("加载模型中", "准备中")

    fun isInfrastructurePhase(phase: String): Boolean =
        phase in infraExactPhases || phase.startsWith(InferenceTaskState.PHASE_COOLDOWN_PREFIX)

    /** 返回 true 表示 incoming 为基础设施阶段且 current 已是业务阶段，应跳过本次覆写。 */
    fun shouldSkipInfraPhaseOverwrite(currentPhase: String, incomingPhase: String): Boolean {
        if (!isInfrastructurePhase(incomingPhase)) return false
        val current = currentPhase.trim()
        if (current.isEmpty()) return false
        return !isInfrastructurePhase(current)
    }

    /** 首轮生成开始前补报「生成中」的条件：当前无阶段或仍是基础设施阶段（不得冲掉分段/合并/分类等业务细阶段）。 */
    fun shouldReportGenerationStart(currentPhase: String): Boolean {
        val current = currentPhase.trim()
        return current.isEmpty() || isInfrastructurePhase(current)
    }
}
