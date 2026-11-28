package com.xmankevin.lightspot.data.llm.engine

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.prevec.EmbeddingNpuGate
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative

/**
 * 自动模式（forcedLevel=0）下主引擎的后端回落加载。
 * 本机 Hexagon 探测通过时：Hexagon → OpenCL → CPU；否则 OpenCL → CPU。
 * 用户显式档位不走这里。计时、prevec 让路与阶段记录仍走 [LlmTaskRouter.timedEngineLoad]。
 */
internal class LlmAutoFallbackLoad(
    private val router: LlmTaskRouter,
) {
    suspend fun loadModelAutoFallback(
        slot: ModelSlot,
        path: String,
        mmapDirForBackend: (String) -> String,
        cachedOpEncoder: Int,
        forceCpuForRetry: Boolean?,
        availMb: Long,
        hexagonSupported: Boolean,
        onLoadSuccess: suspend () -> Boolean,
        onOpenClUsed: () -> Unit,
        onSummaryLoadPathCommitted: (String) -> Unit = {},
    ): Boolean {
        val engine = router.engine
        val freshAvailMb = if (slot == ModelSlot.SUMMARY) {
            val am = router.context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                info.availMem / (1024 * 1024)
            } else {
                availMb
            }
        } else {
            availMb
        }

        if (forceCpuForRetry != true && hexagonSupported) {
            EmbeddingNpuGate.releaseHexagonEmbeddingForMainLlm()
            MnnNative.setLookaheadEnabled(false)
            MnnNative.setUseHexagon(true)
            Log.d(TAG, "loadModelAutoFallback: slot=$slot, Hexagon")
            val loadedHex = try {
                router.timedEngineLoad { engine.loadModel(path, null, mmapDirForBackend("hexagon"), cachedOpEncoder) }
            } catch (e: Exception) {
                Log.e(TAG, "loadModelAutoFallback: slot=$slot, Hexagon loadModel threw", e)
                false
            }
            if (loadedHex && MnnNative.getLastLoadBackend().contains("hexagon", ignoreCase = true)) {
                return onLoadSuccess()
            }
            MnnNative.setUseHexagon(false)
        }

        if (forceCpuForRetry != true) {
            MnnNative.setLookaheadEnabled(false)
            MnnNative.setUseHexagon(false)
            MnnNative.setUseOpenCl(true)
            Log.d(TAG, "loadModelAutoFallback: slot=$slot, GPU OpenCL")
            val openclDir = java.io.File(mmapDirForBackend("opencl"))
            OpenClRuntimeCachePolicy.snapshotReadyCache(openclDir)
            val loadedGpu = try {
                router.timedEngineLoad { engine.loadModel(path, null, mmapDirForBackend("opencl"), cachedOpEncoder) }
            } catch (e: Exception) {
                Log.e(TAG, "loadModelAutoFallback: slot=$slot, GPU OpenCL loadModel threw", e)
                false
            }
            if (loadedGpu) {
                if (OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(openclDir)) {
                    router.infoAndCaptureToDisk(
                        "loadModelAutoFallback: restored OpenCL ready snapshot after load " +
                            "bytes=${OpenClRuntimeCachePolicy.runtimeCacheBytes(openclDir)}",
                    )
                }
                onOpenClUsed()
                return onLoadSuccess()
            }
            MnnNative.setUseOpenCl(false)
            MnnNative.setUseHexagon(false)
            Log.d(TAG, "loadModelAutoFallback: slot=$slot, CPU auto final fallback, freshAvailMb=$freshAvailMb")
            val loadedCpuAuto = try {
                router.timedEngineLoad { engine.loadModel(path, null, mmapDirForBackend("cpu"), cachedOpEncoder) }
            } catch (e: Exception) {
                Log.e(TAG, "loadModelAutoFallback: slot=$slot, CPU auto fallback loadModel threw", e)
                false
            }
            if (loadedCpuAuto) return onLoadSuccess()
        }

        if (forceCpuForRetry == true) {
            val cpuMinAvailMb = 3800L
            if (freshAvailMb < cpuMinAvailMb) {
                Log.w(TAG, "loadModelAutoFallback: slot=$slot, skip forced CPU retry (freshAvailMb=$freshAvailMb < $cpuMinAvailMb)")
                return false
            }
            MnnNative.setUseOpenCl(false)
            MnnNative.setUseHexagon(false)
            MnnNative.setLookaheadEnabled(false)
            Log.d(TAG, "loadModelAutoFallback: slot=$slot, CPU forceCpuForRetry, freshAvailMb=$freshAvailMb")
            val loaded = try {
                router.timedEngineLoad { engine.loadModel(path, null, mmapDirForBackend("cpu"), cachedOpEncoder) }
            } catch (e: Exception) {
                Log.e(TAG, "loadModelAutoFallback: slot=$slot, CPU force retry loadModel threw", e)
                false
            }
            if (loaded) return onLoadSuccess()
        }

        Log.e(TAG, "loadModelAutoFallback: slot=$slot, loadModel failed all levels")
        return false
    }

    private companion object {
        const val TAG = LlmTaskRouter.TAG
    }
}
