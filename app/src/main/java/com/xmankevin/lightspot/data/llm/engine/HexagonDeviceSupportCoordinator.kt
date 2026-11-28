package com.xmankevin.lightspot.data.llm.engine

import android.os.Build
import android.util.Log
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.native.MnnNative
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 高通 SoC 判定，供 Hexagon 探测在非高通机器上直接跳过。 */
object HexagonSocGate {
    fun isQualcomm(
        manufacturer: String = Build.SOC_MANUFACTURER,
        hardware: String = Build.HARDWARE,
    ): Boolean {
        val maker = manufacturer.lowercase()
        val hw = hardware.lowercase()
        return maker.contains("qualcomm") || maker == "qti" || hw.contains("qcom")
    }
}

/**
 * 设备级 Hexagon 可用性。结果按系统指纹缓存，不在冷启动首帧路径上调用。
 */
class HexagonDeviceSupportCoordinator(
    private val dataStore: OnDeviceLlmDataStore,
    private val nativeLibDir: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val probe: (String) -> String = { MnnNative.probeHexagonSupport(it) },
    private val qualcomm: () -> Boolean = { HexagonSocGate.isQualcomm() },
    private val fingerprint: () -> String = { Build.FINGERPRINT + ":" + com.xmankevin.lightspot.BuildConfig.VERSION_CODE },
) {
    suspend fun refresh(force: Boolean = false): Boolean {
        Log.i(TAG, "probe stage=enter")
        return com.xmankevin.lightspot.util.perf.PerfTrace.ioSection(
            "HexagonDeviceSupportCoordinator.refresh",
        ) {
            Log.i(TAG, "probe stage=io")
            withContext(ioDispatcher) {
                Log.i(TAG, "probe stage=before-store")
                val print = fingerprint()
                if (!force && dataStore.getHexagonProbeFingerprint() == print) {
                    val supported = dataStore.getHexagonSupported()
                    logProbe(dataStore.getHexagonProbeRaw() ?: "cached", supported)
                    return@withContext supported
                }
                if (!qualcomm()) {
                    val raw = "unsupported:not_qualcomm"
                    dataStore.setHexagonSupport(false, raw, print)
                    dataStore.demoteHexagonSelectionsToAuto()
                    logProbe(raw, false)
                    return@withContext false
                }
                Log.i(TAG, "probe stage=before-native")
                val raw = runCatching { probe(nativeLibDir) }
                    .getOrElse { "unsupported:probe_exception:${it.message}" }
                val supported = raw.startsWith("ok")
                dataStore.setHexagonSupport(supported, raw, print)
                if (!supported) dataStore.demoteHexagonSelectionsToAuto()
                logProbe(raw, supported)
                supported
            }
        }
    }

    private fun logProbe(raw: String, supported: Boolean) {
        Log.i(TAG, "probe raw=$raw supported=$supported")
    }

    private companion object {
        const val TAG = "HexagonDeviceSupport"
    }
}
