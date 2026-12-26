package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.prefs.AiCapability
import kotlinx.coroutines.runBlocking

internal fun InferenceTaskCoordinator.taskCompletedNow(
    taskId: String,
    searchResultLinks: List<String>? = null,
    partialSuccess: Boolean = false,
) = runBlocking {
    taskCompleted(taskId, searchResultLinks, partialSuccess)
}

internal fun InferenceTaskCoordinator.taskCancelledNow(taskId: String) = runBlocking {
    taskCancelled(taskId)
}

internal fun InferenceTaskCoordinator.finishForegroundWorkNow(
    taskId: String,
    outcome: ForegroundWorkOutcome,
) = runBlocking {
    finishForegroundWork(taskId, outcome)
}

internal fun InferenceTaskCoordinator.evictPerItemTasksForDisabledCapabilityNow(
    capability: AiCapability,
) = runBlocking {
    evictPerItemTasksForDisabledCapability(capability)
}
