package com.xmankevin.lightspot.util.perf
import android.util.Log
import java.io.File

/**
 * CPU 拓扑分簇：读取 sysfs `cpuinfo_max_freq` 将核心按最高频率分簇，
 * 供预向量化 CONCESSION 档计算「排除最高频（超大核）簇」的亲和性掩码。
 *
 * 失败兜底（不抛异常、不阻塞加载）：
 * - sysfs 缺失/格式异常 → 返回 0（无亲和性约束，native 不调用 sched_setaffinity）；
 * - 全同频 SoC（单簇）→ 返回 0（无簇可排除，仅靠 1 线程 + nice19 让路）。
 */
object CpuTopology {
    private const val TAG = "LightSpot/CpuTopology"

    @Volatile
    private var cachedNonPrimeMask: Long? = null

    /**
     * 排除最高频簇后的 CPU 亲和性掩码（bit i = cpu i 允许）。
     * 0 表示无约束（解析失败 / 单簇 / 核数超过 64）。
     */
    fun nonPrimeCoreMask(): Long {
        cachedNonPrimeMask?.let { return it }
        val mask = computeNonPrimeCoreMask()
        cachedNonPrimeMask = mask
        return mask
    }

    private fun computeNonPrimeCoreMask(): Long {
        return try {
            val cpuDirs = File("/sys/devices/system/cpu").listFiles { f ->
                f.isDirectory && f.name.matches(Regex("cpu\\d+"))
            } ?: return 0L
            if (cpuDirs.isEmpty() || cpuDirs.size > 64) return 0L
            val freqByCpu = mutableMapOf<Int, Long>()
            for (dir in cpuDirs) {
                val idx = dir.name.removePrefix("cpu").toIntOrNull() ?: continue
                val freqFile = File(dir, "cpufreq/cpuinfo_max_freq")
                val freq = if (freqFile.canRead()) {
                    freqFile.readText().trim().toLongOrNull()
                } else {
                    null
                } ?: continue
                freqByCpu[idx] = freq
            }
            if (freqByCpu.size < 2) return 0L
            val maxFreq = freqByCpu.values.max()
            val nonPrime = freqByCpu.filterValues { it < maxFreq }.keys
            if (nonPrime.isEmpty()) {
                // 全同频：无簇可排除。
                Log.i(TAG, "nonPrimeCoreMask: uniform-frequency SoC, no affinity constraint")
                return 0L
            }
            var mask = 0L
            nonPrime.forEach { cpu -> mask = mask or (1L shl cpu) }
            Log.i(
                TAG,
                "nonPrimeCoreMask: cpus=${freqByCpu.size} maxFreq=$maxFreq " +
                    "nonPrime=${nonPrime.sorted()} mask=0x${mask.toString(16)}",
            )
            mask
        } catch (e: Exception) {
            Log.w(TAG, "nonPrimeCoreMask: sysfs parse failed, fallback to no-affinity", e)
            0L
        }
    }
}
