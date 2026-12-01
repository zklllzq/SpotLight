package com.xmankevin.lightspot.data.llm.queue

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 已中断卡乐观隐藏：完成路径会先清 active 再异步落盘删除，
 * 中间一帧会把 CRASH_RECOVERED 卡（红色原因文案）闪出来。
 * 移除前登记、落盘成功或失败后撤销；推理任务列表 VM 订 [pendingIds] 过滤。
 */
object InterruptedTaskPendingRemovalStore {
    private val ids = MutableStateFlow<Set<String>>(emptySet())

    val pendingIds: StateFlow<Set<String>> = ids.asStateFlow()

    fun mark(taskIds: Collection<String>) {
        val add = taskIds.filterTo(HashSet()) { it.isNotBlank() }
        if (add.isNotEmpty()) ids.update { it + add }
    }

    fun clear(taskIds: Collection<String>) {
        if (taskIds.isNotEmpty()) ids.update { it - taskIds.toSet() }
    }
}
