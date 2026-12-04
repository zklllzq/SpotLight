package com.xmankevin.lightspot.data.llm.policy

import com.xmankevin.lightspot.util.hash.sha256Hex
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** 前缀缓存键：同一任务、同一段系统提示才命中。旧的固定文件名在第一次生成时清掉。 */
object PrefixCacheKeyPolicy {
    private val swept = AtomicBoolean(false)
    private val legacyFile = Regex("""^(summary|article)_\d+.*""")

    fun key(task: String, systemPrompt: String): String {
        return "$task-${sha256Hex(systemPrompt).take(12)}"
    }

    fun sweepLegacyFilesOnce(prefixDir: File) {
        if (!swept.compareAndSet(false, true)) return
        val files = prefixDir.listFiles() ?: return
        for (file in files) {
            if (legacyFile.matches(file.name)) file.delete()
        }
    }
}
