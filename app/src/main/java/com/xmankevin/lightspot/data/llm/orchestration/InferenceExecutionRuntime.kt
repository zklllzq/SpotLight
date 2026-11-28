package com.xmankevin.lightspot.data.llm.orchestration
import android.content.Context

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
internal object InferenceExecutionGraph {
    @Volatile
    var runtime: InferenceExecutionRuntime? = null
}

class InferenceExecutionRuntime(
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val inferenceStageRecorder: InferenceStageRecorder,
    val appContext: Context,
)
