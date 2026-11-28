package com.xmankevin.lightspot.debug

import java.security.MessageDigest

data class DebugSessionShardMeta(
    val name: String,
    val mtimeMs: Long,
    val sizeBytes: Long,
)

object DebugSessionStorePolicy {
    const val MAX_BYTES = 256L * 1024 * 1024
    const val WINDOW_MS = 24L * 60 * 60 * 1000
    const val SHA_ALGORITHM = "SHA-256"
    const val DIR_NAME = "debug_session_logs"
    const val EXECUTION_LOG_LINES_NAME = "executionLogLines"

    fun isSessionShard(name: String): Boolean =
        name.endsWith(".log") && name != EXECUTION_LOG_LINES_NAME

    fun selectRecentByMtime(
        files: List<DebugSessionShardMeta>,
        nowMs: Long,
        windowMs: Long = WINDOW_MS,
    ): List<DebugSessionShardMeta> {
        val cutoff = nowMs - windowMs
        return files.filter { isSessionShard(it.name) && it.mtimeMs >= cutoff }
            .sortedBy { it.mtimeMs }
    }

    fun filesToDeleteForCap(
        files: List<DebugSessionShardMeta>,
        maxBytes: Long = MAX_BYTES,
        protectNames: Set<String> = emptySet(),
    ): List<String> {
        val shards = files.filter { isSessionShard(it.name) }.sortedBy { it.mtimeMs }
        var total = shards.sumOf { it.sizeBytes }
        if (total <= maxBytes) return emptyList()
        val delete = mutableListOf<String>()
        for (shard in shards) {
            if (total <= maxBytes) break
            if (shard.name in protectNames) continue
            delete += shard.name
            total -= shard.sizeBytes
        }
        return delete
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance(SHA_ALGORITHM).digest(bytes)
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    fun shouldClearSession(writtenHex: String, rereadHex: String): Boolean =
        writtenHex.isNotEmpty() && writtenHex == rereadHex

    fun exportToastPath(fileName: String, publicDownload: Boolean): String =
        if (publicDownload) "Download/$fileName" else "应用Download/$fileName"

    fun exportToastMessage(ok: Boolean, displayPath: String?, failMessage: String): String =
        if (ok && !displayPath.isNullOrBlank()) "已保存 $displayPath" else failMessage

    fun shipGatePasses(pumpLineCount: Int): Boolean = pumpLineCount > 0
}
