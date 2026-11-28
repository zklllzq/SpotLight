package com.xmankevin.lightspot.ui.shell

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 进程内滚动快照：旋转可恢复，杀进程 / 冷启动为空（回默认位置）。
 * 禁止跨进程滚动键。子页再进入时由导航所有者 [reset] 抬 epoch；
 * 宿主对 chrome 冻住的同一 LazyListState/ScrollState 回顶（禁止换新实例）。
 */
class AppShellScrollStore {
    private val columnPx = LinkedHashMap<String, Int>()
    private val lazyIndex = LinkedHashMap<String, Int>()
    private val lazyOffset = LinkedHashMap<String, Int>()
    private val epochMap = LinkedHashMap<String, Int>()
    private val _epochs = MutableStateFlow<Map<String, Int>>(emptyMap())
    val epochs: StateFlow<Map<String, Int>> = _epochs.asStateFlow()

    fun columnPx(key: String): Int = columnPx[key] ?: 0

    fun putColumnPx(key: String, px: Int, epoch: Int = epochMap[key] ?: 0) {
        if ((epochMap[key] ?: 0) != epoch) return
        columnPx[key] = px
    }

    fun lazyIndex(key: String): Int = lazyIndex[key] ?: 0

    fun lazyOffset(key: String): Int = lazyOffset[key] ?: 0

    fun putLazy(key: String, index: Int, offset: Int, epoch: Int = epochMap[key] ?: 0) {
        if ((epochMap[key] ?: 0) != epoch) return
        lazyIndex[key] = index
        lazyOffset[key] = offset
    }

    fun epoch(key: String): Int = epochMap[key] ?: 0

    fun reset(key: String) {
        columnPx.remove(key)
        lazyIndex.remove(key)
        lazyOffset.remove(key)
        epochMap[key] = (epochMap[key] ?: 0) + 1
        publishEpochs()
    }

    fun resetKeys(keys: Iterable<String>) {
        var changed = false
        for (key in keys) {
            if (key.isBlank()) continue
            columnPx.remove(key)
            lazyIndex.remove(key)
            lazyOffset.remove(key)
            epochMap[key] = (epochMap[key] ?: 0) + 1
            changed = true
        }
        if (changed) publishEpochs()
    }

    private fun publishEpochs() {
        _epochs.value = epochMap.toMap()
    }
}
