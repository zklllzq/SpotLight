package com.xmankevin.lightspot.data.llm.engine
import android.util.Log
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设备级 OpenCL 可用性：探测 libOpenCL + platform/device，落库并在不支持时收敛已选的 OpenCL 档位。
 */
class OpenClDeviceSupportCoordinator(
    private val dataStore: OnDeviceLlmDataStore,
    private val probe: () -> String = { MnnNative.probeOpenClSupport() },
) {
    companion object {
        private const val TAG = "OpenClDeviceSupport"
    }

    /**
     * @param force 忽略缓存强制重探
     * @return 当前是否判定为支持 OpenCL
     */
    suspend fun refresh(force: Boolean = false): Boolean = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("OpenClDeviceSupportCoordinator.refresh") {
        if (!force && dataStore.hasOpenClProbeResult()) {
            return@ioSection dataStore.getOpenClSupported()
        }
        val raw = runCatching { probe() }
            .onFailure { Log.w(TAG, "probe threw", it) }
            .getOrElse { "unsupported:probe_exception:${it.message}" }
        val supported = MnnNative.isOpenClSupportProbeOk(raw)
        dataStore.setOpenClSupport(supported, raw)
        if (!supported) {
            val demotedCaps = dataStore.demoteOpenClCapabilityTiersToCpu()
            val demotedEmb = dataStore.demoteOpenClEmbeddingModeToCpu()
            Log.i(
                TAG,
                "unsupported raw=$raw demotedCaps=$demotedCaps demotedEmbedding=$demotedEmb",
            )
        } else {
            Log.i(TAG, "supported raw=$raw")
        }
        supported
    }
}
