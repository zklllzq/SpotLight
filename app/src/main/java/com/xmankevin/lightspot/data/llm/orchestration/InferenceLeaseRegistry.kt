package com.xmankevin.lightspot.data.llm.orchestration
/**
 * L2 调度层：前台租约注册表（cloud / on_device 双 lane holder + lock）。
 *
 * 双 lane 各至多持有一个前台 taskId 租约；coordinator 在 `synchronized(lock)` 原子区间内
 * 执行 canGrant 检查 + set（tryGrantForegroundLease / diagnoseForegroundLeaseBlockReason）。
 * lock 暴露为 [lock] 供 coordinator 复用同一把锁，方法本身自带 synchronized(lock) 可重入。
 */
class InferenceLeaseRegistry {

    @Volatile
    private var holderCloud: String? = null

    @Volatile
    private var holderOnDevice: String? = null

    /** mem-138 书面例外：端侧 AI 搜索向量可与 1 个生成同时持有租约。 */
    @Volatile
    private var holderOnDeviceAiSearch: String? = null

    /** 租约锁；coordinator 在原子区间 synchronized(this) 复用。 */
    internal val lock: Any = Any()

    fun leaseHolderForLane(cloudLane: Boolean): String? = synchronized(lock) {
        if (cloudLane) holderCloud else holderOnDevice
    }

    fun leaseHolderOnDeviceAiSearch(): String? = synchronized(lock) { holderOnDeviceAiSearch }

    fun setLeaseHolderForLane(cloudLane: Boolean, taskId: String?) = synchronized(lock) {
        if (cloudLane) holderCloud = taskId else holderOnDevice = taskId
    }

    fun setOnDeviceAiSearchHolder(taskId: String?) = synchronized(lock) {
        holderOnDeviceAiSearch = taskId
    }

    /** 若指定 lane 的 holder==taskId 则置 null 并返回 true（原子，用于 releaseForegroundLease）。 */
    fun clearLeaseHolderIfMatch(taskId: String, cloudLane: Boolean): Boolean = synchronized(lock) {
        var cleared = false
        val cur = if (cloudLane) holderCloud else holderOnDevice
        if (cur == taskId) {
            if (cloudLane) holderCloud = null else holderOnDevice = null
            cleared = true
        }
        if (!cloudLane && holderOnDeviceAiSearch == taskId) {
            holderOnDeviceAiSearch = null
            cleared = true
        }
        cleared
    }

    fun holdsForegroundLease(taskId: String): Boolean = synchronized(lock) {
        holderCloud == taskId || holderOnDevice == taskId || holderOnDeviceAiSearch == taskId
    }

    /** 清空所有 lane 租约（clearAll 时调用）。 */
    fun clearAll() = synchronized(lock) {
        holderCloud = null
        holderOnDevice = null
        holderOnDeviceAiSearch = null
    }
}
