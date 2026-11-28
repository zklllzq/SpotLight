package com.xmankevin.lightspot.data.insight.article
import android.os.SystemClock

data class ArticleReadingSessionSnapshot(
    val link: String,
    val title: String,
    val source: String,
    val peerMatchText: String,
    val wordCount: Int,
    val dwellMs: Long,
)

/**
 * 单篇阅读会话计时：前台 active dwell 累计；切后台暂停。
 */
object ArticleReadingSessionTracker {
    private var activeLink: String? = null
    private var title: String = ""
    private var source: String = ""
    private var peerMatchText: String = ""
    private var wordCount: Int = 0
    private var accumulatedMs: Long = 0L
    private var lastResumeUptimeMs: Long = 0L
    private var paused: Boolean = false

    fun startSession(
        link: String,
        title: String,
        source: String,
        wordCount: Int,
        peerMatchText: String = "",
    ) {
        if (activeLink == link && !paused && lastResumeUptimeMs > 0L) return
        resetInternal()
        activeLink = link
        this.title = title.trim().take(80)
        this.source = source.trim()
        this.wordCount = wordCount.coerceAtLeast(0)
        this.peerMatchText = peerMatchText.take(200)
        paused = false
        lastResumeUptimeMs = SystemClock.uptimeMillis()
    }

    fun pauseSession() {
        if (activeLink == null || paused) return
        accumulatedMs += (SystemClock.uptimeMillis() - lastResumeUptimeMs).coerceAtLeast(0L)
        lastResumeUptimeMs = 0L
        paused = true
    }

    fun resumeSession() {
        if (activeLink == null || !paused) return
        paused = false
        lastResumeUptimeMs = SystemClock.uptimeMillis()
    }

    /** 关页前快照（含当前累计 dwell）；不清空 tracker，由 [clearSession] 收尾。 */
    fun snapshotForClose(link: String): ArticleReadingSessionSnapshot? {
        if (activeLink != link) return null
        val dwell = currentDwellMs()
        return ArticleReadingSessionSnapshot(
            link = link,
            title = title,
            source = source,
            peerMatchText = peerMatchText,
            wordCount = wordCount,
            dwellMs = dwell,
        )
    }

    fun updatePeerMatchText(text: String) {
        if (activeLink == null) return
        val trimmed = text.trim().take(200)
        if (trimmed.length > peerMatchText.length) {
            peerMatchText = trimmed
        }
    }

    fun updateWordCount(count: Int) {
        if (activeLink == null) return
        wordCount = maxOf(wordCount, count.coerceAtLeast(0))
    }

    fun clearSession() {
        resetInternal()
    }

    private fun currentDwellMs(): Long {
        val extra = if (!paused && lastResumeUptimeMs > 0L) {
            (SystemClock.uptimeMillis() - lastResumeUptimeMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return accumulatedMs + extra
    }

    private fun resetInternal() {
        activeLink = null
        title = ""
        source = ""
        peerMatchText = ""
        wordCount = 0
        accumulatedMs = 0L
        lastResumeUptimeMs = 0L
        paused = false
    }
}
