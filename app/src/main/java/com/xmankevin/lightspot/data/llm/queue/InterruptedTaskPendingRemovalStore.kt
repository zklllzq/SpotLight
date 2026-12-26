package com.xmankevin.lightspot.data.llm.queue

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 已中断卡乐观隐藏：完成路径会先清 active 再异步落盘删除。
 * 运行卡、待重试卡、成功历史卡共用同一 Lazy key，中间若露出 CRASH_RECOVERED
 * 就会在成功前闪红「进程被杀」。
 *
 * 移除前登记；只有中断列表流确认这些 id 已经不在，才撤销隐藏。
 * 落盘失败时立刻撤销，让卡回到列表。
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

    /** 中断列表流已不含这些 id 时，结束乐观隐藏。仍在列表里的继续藏着。 */
    fun acknowledgeAbsent(presentIds: Set<String>) {
        ids.update { pending ->
            if (pending.isEmpty()) pending else pending.filterTo(HashSet()) { it in presentIds }
        }
    }
}
