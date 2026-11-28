package com.xmankevin.lightspot.core.diagnostics

import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class DiagnosticDomain {
    MIGRATION,
    PLAYBACK,
    DI,
}

data class StructuredDiagnosticEvent(
    val timestampMs: Long,
    val domain: DiagnosticDomain,
    val event: String,
    val runId: String? = null,
    val stepId: String? = null,
    val phase: String? = null,
    val checkpointDigest: String? = null,
    val attempt: Int? = null,
    val commandId: String? = null,
    val transitionId: String? = null,
    val mediaIdDigest: String? = null,
    val transport: String? = null,
    val bgmState: String? = null,
    val completedUnits: Int? = null,
    val totalUnits: Int? = null,
    val durationMs: Long? = null,
    val errorClass: String? = null,
)

interface StructuredDiagnosticSink {
    fun emit(event: StructuredDiagnosticEvent)
    fun snapshot(): List<StructuredDiagnosticEvent>
    fun clear()
}

/**
 * 迁移与播客共用的有界结构化事件信封。
 * 禁止写入正文、字幕、标题原文、配置值、密钥或音频内容。
 */
class BoundedDiagnosticLog(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : StructuredDiagnosticSink {
    private val lock = ReentrantLock()
    private val events = ArrayDeque<StructuredDiagnosticEvent>(capacity)

    override fun emit(event: StructuredDiagnosticEvent) {
        runCatching {
            lock.withLock {
                if (events.size >= capacity) {
                    events.removeFirst()
                }
                events.addLast(event.copy(timestampMs = event.timestampMs.takeIf { it > 0 } ?: clock()))
            }
        }
    }

    override fun snapshot(): List<StructuredDiagnosticEvent> = lock.withLock {
        events.toList()
    }

    override fun clear() = lock.withLock {
        events.clear()
    }

    companion object {
        const val DEFAULT_CAPACITY = 256
    }
}

object DiagnosticRedaction {
    private val forbidden = listOf(
        "translatedBody",
        "subtitle",
        "script",
        "apiKey",
        "password",
        "token",
        "secret",
    )

    fun mediaIdDigest(mediaId: String?): String? {
        if (mediaId.isNullOrBlank()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(mediaId.toByteArray())
        return digest.joinToString("") { b -> "%02x".format(b) }.take(16)
    }

    fun checkpointDigest(checkpoint: String?): String? {
        if (checkpoint.isNullOrBlank()) return null
        return mediaIdDigest(checkpoint)
    }

    fun assertNoUserContent(event: StructuredDiagnosticEvent) {
        val blob = event.toString()
        forbidden.forEach { key ->
            check(!blob.contains(key, ignoreCase = true)) { "诊断不得包含 $key" }
        }
    }
}

object AppStructuredDiagnostics {
    val shared: BoundedDiagnosticLog = BoundedDiagnosticLog()
}
