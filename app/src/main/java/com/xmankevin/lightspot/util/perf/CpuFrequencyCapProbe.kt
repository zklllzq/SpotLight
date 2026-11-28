package com.xmankevin.lightspot.util.perf
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * 读取各 CPU 核当前被允许的最高频率，用于感知 OEM 私有热控的限频档位。
 *
 * 背景：ColorOS 的 `com.oplus.athena` 按机身温度分档限频（logcat tag `Battery` 的 `gearVal`），
 * 而 [android.os.PowerManager.getCurrentThermalStatus] 全程返回 0——标准 API 完全看不见这轮降频。
 * `gearVal` 本身没有对外接口，但它压下来的结果会直接落在 cpufreq 的 `scaling_max_freq` 上，
 * 且该节点应用可读（无需 root 或特殊权限）。
 *
 * ## 为什么基线是「观察到的最大值」而不是 `cpuinfo_max_freq`
 *
 * `cpuinfo_max_freq` 是硬件理论峰值，只在极短 burst 内可达；不同机型常态离峰值的距离差得很远，
 * 拿它当分母会把「厂商的常规调度策略」误读成「热控正在压制」。两台实测设备的对比：
 *
 * | 设备 | 超大核硬件峰值 | 空闲时 `scaling_max` | 占峰值 |
 * |---|---|---|---|
 * | PMA120 / SM8850（手机） | 4.61 GHz | 接近峰值 | ~100% |
 * | OPD2515 / SM8845P（平板） | 3.80 GHz | 2.23 GHz | **58.6%** |
 *
 * 平板空闲时就只有 58.6%，跑推理时掉到 43.4%。若以硬件峰值为分母、按手机标定的阈值判断，
 * 这台设备**开机即被判为需要退让**，后台任务会被永久拖慢数倍。
 *
 * 因此改为**按核自适应基线**：以该核运行期间观察到的 `scaling_max_freq` 最大值为分母。
 * 冷启动时基线等于首个采样值（比例 100%，不退让），随后只要观察到更高值就上调，
 * 热控解除后基线会自动回到该机型的真实常态。这样阈值只表达「相对自己的常态掉了多少」，
 * 与机型和绝对频率无关。
 */
object CpuFrequencyCapProbe {

    private const val TAG = "LightSpot/CpuCap"

    private const val CPU_ROOT = "/sys/devices/system/cpu"

    /** 采样节流窗口。热控调档是秒级的，更密的采样只是徒增 sysfs 读取。 */
    private const val CACHE_TTL_MS = 1_000L

    /**
     * @param cores 成功读到限频比例的核数
     * @param worstRatio 所有核中最低的「当前 `scaling_max` / 该核自适应基线」，0~1；判档依据
     * @param avgRatio 各核比例的算术平均，0~1
     * @param worstKhz 最差核当前允许的最高频率
     * @param worstHardwareRatio 最差核相对**硬件峰值**的比例；仅用于日志排查，不参与判档
     */
    data class Snapshot(
        val cores: Int,
        val worstRatio: Double,
        val avgRatio: Double,
        val worstKhz: Long,
        val worstHardwareRatio: Double,
    )

    /** `cpuinfo_max_freq` 是硬件常量，首次读到后不再重复访问 sysfs。 */
    @Volatile
    private var hardwareMaxKhz: List<Pair<Int, Long>>? = null

    /** 每核观察到的 `scaling_max_freq` 最大值，作为该核「未被压制」的基线。 */
    private val baselineKhz = HashMap<Int, Long>()

    @Volatile
    private var cached: Snapshot? = null

    @Volatile
    private var cachedAtElapsed = 0L

    /** 当前限频快照；节点不可读或无有效核时返回 null，调用方应按「未限频」处理。 */
    fun current(): Snapshot? {
        val now = SystemClock.elapsedRealtime()
        val hit = cached
        if (hit != null && now - cachedAtElapsed < CACHE_TTL_MS) {
            return hit
        }
        val snapshot = read()
        cached = snapshot
        cachedAtElapsed = now
        return snapshot
    }

    /** 单测隔离：清掉硬件常量、自适应基线与采样缓存。 */
    internal fun resetForTest() {
        hardwareMaxKhz = null
        synchronized(baselineKhz) { baselineKhz.clear() }
        cached = null
        cachedAtElapsed = 0L
    }

    /**
     * 纯函数形式的比例计算，供单测覆盖基线学习行为。
     *
     * @return 当前值相对基线的比例；[baseline] 为 0 或负数时返回 1.0（视作未限频）
     */
    internal fun ratioAgainstBaseline(currentKhz: Long, baseline: Long): Double =
        if (baseline <= 0L) 1.0 else (currentKhz.toDouble() / baseline.toDouble()).coerceAtMost(1.0)

    private fun read(): Snapshot? {
        val hardware = hardwareMaxKhz ?: readHardwareMaxKhz().also { hardwareMaxKhz = it }
        if (hardware.isEmpty()) return null

        var worstRatio = Double.MAX_VALUE
        var worstKhz = 0L
        var worstHardwareRatio = 1.0
        var ratioSum = 0.0
        var cores = 0
        for ((cpu, hwMaxKhz) in hardware) {
            val capKhz = readKhz("$CPU_ROOT/cpu$cpu/cpufreq/scaling_max_freq") ?: continue
            val baseline = synchronized(baselineKhz) {
                val updated = maxOf(baselineKhz[cpu] ?: 0L, capKhz)
                baselineKhz[cpu] = updated
                updated
            }
            val ratio = ratioAgainstBaseline(capKhz, baseline)
            if (ratio < worstRatio) {
                worstRatio = ratio
                worstKhz = capKhz
                worstHardwareRatio = capKhz.toDouble() / hwMaxKhz.toDouble()
            }
            ratioSum += ratio
            cores++
        }
        if (cores == 0) return null
        return Snapshot(
            cores = cores,
            worstRatio = worstRatio,
            avgRatio = ratioSum / cores,
            worstKhz = worstKhz,
            worstHardwareRatio = worstHardwareRatio,
        )
    }

    private fun readHardwareMaxKhz(): List<Pair<Int, Long>> {
        val result = mutableListOf<Pair<Int, Long>>()
        var cpu = 0
        while (true) {
            val khz = readKhz("$CPU_ROOT/cpu$cpu/cpufreq/cpuinfo_max_freq") ?: break
            result.add(cpu to khz)
            cpu++
        }
        if (result.isEmpty()) {
            Log.i(TAG, "cpufreq unreadable; thermal cap probing disabled")
        }
        return result
    }

    private fun readKhz(path: String): Long? = try {
        val value = File(path).takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()
        value?.takeIf { it > 0L }
    } catch (_: Exception) {
        // 部分核可能离线或节点被 SELinux 拦住，跳过该核即可，不影响其余核的判断
        null
    }
}
