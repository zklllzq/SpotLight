package com.xmankevin.lightspot.data.llm.engine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Main LLM 加载态快照：供 Main/residency **禁止**在持 [g_llm_mutex] 的 load/generate 期间
 * 同步调用 [com.xmankevin.lightspot.native.MnnNative.isLoaded] / [getLastLoadBackend]。
 * 由 [MnnLlmEngine] 在 IO 上 load/unload 成功后更新。
 */
object MainLlmStatusSnapshot {
    private val loaded = AtomicBoolean(false)
    private val backend = AtomicReference("")

    fun isLoaded(): Boolean = loaded.get()

    fun backendOrEmpty(): String = backend.get().orEmpty()

    fun snapshot(): Pair<Boolean, String> = loaded.get() to backend.get().orEmpty()

    fun markLoaded(backendLabel: String) {
        loaded.set(true)
        backend.set(backendLabel)
    }

    fun markUnloaded() {
        loaded.set(false)
        backend.set("")
    }

    fun refreshFromNativeIfSafe() {
        // 仅在调用方已保证不在 Main 且可接受短锁时使用
        val isLoaded = runCatching {
            com.xmankevin.lightspot.native.MnnNative.isLoaded()
        }.getOrDefault(false)
        if (!isLoaded) {
            markUnloaded()
            return
        }
        val b = runCatching {
            com.xmankevin.lightspot.native.MnnNative.getLastLoadBackend()
        }.getOrDefault("")
        markLoaded(b)
    }
}
