package com.xmankevin.lightspot.data.usage

import android.os.SystemClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 采样、存盘和导入叠加都在 [mutex] 里串行，不占主线程。
 * [clock] 用开机时长：用户改系统时间不会多算或少算。
 */
class AppUsageDurationRuntime(
    private val scope: CoroutineScope,
    private val store: AppUsageDurationStore,
    private val readSignals: () -> AppUsageDurationSignals,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutex = Mutex()
    private var pendingSaveMs: Long? = null
    private val coordinator = AppUsageDurationCoordinator(onPersist = { saved -> pendingSaveMs = saved })
    private val _displayedMs = MutableStateFlow(0L)
    val displayedMs: StateFlow<Long> = _displayedMs.asStateFlow()

    fun start() {
        scope.launch(dispatcher) {
            mutex.withLock {
                coordinator.replaceSaved(store.getDurationMs())
                _displayedMs.value = coordinator.displayedMs()
            }
            while (isActive) {
                mutex.withLock {
                    coordinator.onSignals(readSignals(), clock())
                    pendingSaveMs?.let { store.setDurationMs(it) }
                    pendingSaveMs = null
                    _displayedMs.value = coordinator.displayedMs()
                }
                delay(1_000L)
            }
        }
    }

    /** 导出用：含还没到存盘时刻的那一段，与导入叠加同一口径。 */
    suspend fun exportDurationMs(): Long = mutex.withLock {
        maxOf(store.getDurationMs(), coordinator.displayedMs())
    }

    suspend fun applyImportedDuration(importedMs: Long?) {
        if (importedMs == null) return
        mutex.withLock {
            // 导入可能早于首次读盘，取两者较大的作为本机时长；含还没存盘的那一段。
            val local = maxOf(store.getDurationMs(), coordinator.displayedMs())
            val merged = mergeImportedUsageDuration(local, importedMs)
            store.setDurationMs(merged)
            coordinator.replaceSaved(merged)
            _displayedMs.value = coordinator.displayedMs()
        }
    }
}
