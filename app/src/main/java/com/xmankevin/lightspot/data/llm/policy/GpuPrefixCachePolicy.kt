package com.xmankevin.lightspot.data.llm.policy
/** GPU / Hexagon 后端 prefix cache 策略。OpenCL 在 3.6.2 可用文件前缀；Hexagon 不用。 */
object GpuPrefixCachePolicy {

    fun isGpuBackend(backend: String?): Boolean {
        if (backend.isNullOrBlank()) return false
        return backend.lowercase().contains("opencl")
    }

    fun stripsPrefixCache(backend: String?): Boolean {
        if (backend.isNullOrBlank()) return false
        return backend.lowercase().contains("hexagon")
    }

    /** @return null 表示不使用 prefix cache key */
    fun effectivePrefixCacheKey(backend: String?, prefixCacheKey: String?): String? {
        if (prefixCacheKey.isNullOrEmpty()) return null
        if (stripsPrefixCache(backend)) return null
        return prefixCacheKey
    }
}
