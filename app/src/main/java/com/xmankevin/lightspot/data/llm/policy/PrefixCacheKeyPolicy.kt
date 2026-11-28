package com.xmankevin.lightspot.data.llm.policy

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** 前缀缓存键：同一任务、同一段系统提示才命中。旧的固定文件名在第一次生成时清掉。 */
object PrefixCacheKeyPolicy {
    private val swept = AtomicBoolean(false)
    private val legacyFile = Regex("""^(summary|article)_\d+.*""")

    fun key(task: String, systemPrompt: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(systemPrompt.toByteArray(Charsets.UTF_8))
        val hex = digest.take(6).joinToString("") { "%02x".format(it) }
        return "$task-$hex"
    }

    fun sweepLegacyFilesOnce(prefixDir: File) {
        if (!swept.compareAndSet(false, true)) return
        val files = prefixDir.listFiles() ?: return
        for (file in files) {
            if (legacyFile.matches(file.name)) file.delete()
        }
    }
}
