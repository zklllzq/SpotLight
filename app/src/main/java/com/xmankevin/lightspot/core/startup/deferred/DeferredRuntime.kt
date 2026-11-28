package com.xmankevin.lightspot.core.startup.deferred

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator
import com.xmankevin.lightspot.core.startup.StartupReadyToken
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore

/**
 * 启动第三层：必须持有不可伪造的 [StartupReadyToken]。
 * Ready 前构造或访问必须失败。
 *
 * 延迟初始化清单（首帧 Ready 之后才跑，禁止在此启动
 * `preVecScheduler.startMainLoop` / 主 LLM JNI initMnn）：
 * 1. 升级清理旧 GGUF
 * 2. 升级清除 mmap 缓存
 */
interface DeferredRuntime {
    val token: StartupReadyToken
}

class LightSpotDeferredRuntime(
    override val token: StartupReadyToken,
    private val lifecycle: ProcessLifecycleCoordinator,
    private val appContext: Context,
    private val clearAllMmapCache: suspend () -> Unit,
) : DeferredRuntime {
    init {
        require(token.nonce != 0L) { "StartupReadyToken 无效" }
    }

    fun runPendingUpgradeWork(ggufCleanup: Boolean, mmapClearToVersion: Int?) {
        if (ggufCleanup) {
            lifecycle.launchIo {
                try {
                    val manager = OnDeviceLlmManager(appContext, OnDeviceLlmDataStore(appContext))
                    ModelSlot.entries.forEach { slot -> manager.cleanupSlotModel(slot) }
                    Log.i(TAG, "Version upgrade cleanup: removed old GGUF models")
                } catch (e: Exception) {
                    Log.e(TAG, "Version upgrade cleanup failed", e)
                }
            }
        }
        if (mmapClearToVersion != null) {
            val mmapTo = mmapClearToVersion
            lifecycle.launchIo {
                val prefs = appContext.getSharedPreferences("app_version", Context.MODE_PRIVATE)
                runCatching { clearAllMmapCache() }
                    .onFailure { e -> Log.e(TAG, "clearAllMmapCache on version upgrade failed", e) }
                prefs.edit().putInt("last_mmap_cleared_version_code", mmapTo).apply()
                Log.i(TAG, "Version upgrade: mmap cache cleared for versionCode=$mmapTo")
            }
        }
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
