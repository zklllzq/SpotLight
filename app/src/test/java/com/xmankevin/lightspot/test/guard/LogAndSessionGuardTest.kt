package com.xmankevin.lightspot.test.guard

import com.xmankevin.lightspot.debug.DebugSessionShardMeta
import com.xmankevin.lightspot.debug.DebugSessionStorePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LogAndSessionGuardTest {

    private val mainJava = listOf(
        SourceGuard.repoFile("app/src/main/java"),
        SourceGuard.repoFile("app/src/main/java"),
    ).first { it.isDirectory }

    private val debugJava = listOf(
        SourceGuard.repoFile("app/src/debug/java"),
        SourceGuard.repoFile("app/src/debug/java"),
    ).first { it.isDirectory }

    @Test
    fun perfLogAndHomeTabTraceMustBeDebugGated() {
        val perf = mainJava.resolve("com/xmankevin/lightspot/util/perf/PerfLog.kt").readCode()
        assertTrue(perf.hasCode("BuildConfig.DEBUG"))
        assertTrue(perf.hasCode("if (!BuildConfig.DEBUG) return"))
        val tab = mainJava.resolve("com/xmankevin/lightspot/ui/HomeTabTrace.kt").readCode()
        assertTrue(tab.hasCode("BuildConfig.DEBUG"))
        assertTrue(tab.hasCode("if (!BuildConfig.DEBUG) return"))
    }

    @Test
    fun inferenceDiskLogMustNotKeepDownloadMirror() {
        val text = mainJava.resolve("com/xmankevin/lightspot/data/llm/inference/InferenceDiskLog.kt").readCode()
        assertFalse(text.hasCode("resolveDownloadMirrorFile"))
        assertFalse(text.hasCode("downloadMirrorFile"))
        assertTrue(text.hasCode("DebugSessionDiskLog"))
    }

    @Test
    fun appContainerMustStartSessionStoreAndPump() {
        val text = SourceGuard.read("AppContainer.kt")
        assertTrue(text.hasCode("DebugSessionDiskLog.init("))
        assertTrue(text.hasCode("DebugLogcatPump.start("))
    }

    @Test
    fun uncaughtCrashIsWrittenSynchronouslyThenHandedBack() {
        val store = mainJava.resolve("com/xmankevin/lightspot/debug/DebugSessionDiskLog.kt").readCode()
        assertTrue(KotlinAst.functionTail(store, "init").hasCode("installCrashRecorder()"))
        val install = KotlinAst.functionTail(store, "installCrashRecorder")
        assertTrue("崩溃后须交还原处理链，不吞崩溃", install.hasCode("previous.uncaughtException(thread, error)"))
        val record = KotlinAst.functionTail(store, "recordCrash")
        assertTrue("崩溃线程上同步落盘", record.hasCode("writeToShard(shard,"))
        assertFalse("不得再排进写盘队列（进程先死就丢）", record.hasCode("executor.execute"))
        assertTrue("先让已排队的行写完", record.hasCode("executor.awaitTermination("))
    }

    @Test
    fun logcatPumpReconnectsWhileStarted() {
        val pump = mainJava.resolve("com/xmankevin/lightspot/debug/DebugLogcatPump.kt").readCode()
        assertTrue("泵断线须循环重挂", pump.hasCode("while (started.get())"))
        assertTrue(pump.hasCode("ReconnectDelayMs"))
    }

    @Test
    fun moreSettingsHasSaveRecentLogCopy() {
        val text = debugJava.resolve("com/xmankevin/lightspot/ui/screens/DebugSettingsScreen.kt").readCode()
        assertTrue(text.hasText("保存近期日志"))
        assertTrue(text.hasText("把近 24 小时的日志打包到系统下载目录。保存成功后，清空本机会话。"))
        assertTrue(text.hasCode("\"保存\""))
        assertTrue(text.hasCode("showDisplayToast"))
        assertFalse(text.hasCode("saveRecentLogStatus"))
        assertFalse(text.hasText("已保存到下载并清空本机会话"))
    }

    @Test
    fun saveToastKeepsPathAndZipNameShort() {
        val path = DebugSessionStorePolicy.exportToastPath(
            "SpotLight-session-20260830-150801.zip",
            publicDownload = true,
        )
        assertEquals("Download/SpotLight-session-20260830-150801.zip", path)
        val toast = DebugSessionStorePolicy.exportToastMessage(true, path, "保存失败")
        assertEquals("已保存 Download/SpotLight-session-20260830-150801.zip", toast)
        assertTrue(toast.length <= 64)
        assertEquals(
            "应用Download/a.zip",
            DebugSessionStorePolicy.exportToastPath("a.zip", publicDownload = false),
        )
        assertEquals("保存失败，未清空", DebugSessionStorePolicy.exportToastMessage(false, path, "保存失败，未清空"))
    }

    @Test
    fun broadcastUsesSameZipExporter() {
        val text = debugJava.resolve("com/xmankevin/lightspot/debug/DebugTtsReceiver.kt").readCode()
        assertTrue(text.hasCode("DebugSessionZipExporter.exportRecent24h"))
        assertFalse(text.hasCode("InferenceDiskLog.exportToDownload"))
    }

    @Test
    fun shaMismatchDoesNotClear() {
        assertFalse(DebugSessionStorePolicy.shouldClearSession("aa", "bb"))
        assertFalse(DebugSessionStorePolicy.shouldClearSession("", ""))
        assertTrue(DebugSessionStorePolicy.shouldClearSession("aa", "aa"))
    }

    @Test
    fun sha256IsStable() {
        val hex = DebugSessionStorePolicy.sha256Hex("lightspot".toByteArray())
        assertEquals("e3b0c442".length, 8)
        assertEquals(64, hex.length)
        assertEquals(hex, DebugSessionStorePolicy.sha256Hex("lightspot".toByteArray()))
    }

    @Test
    fun mtimeWindowKeepsLast24hOnly() {
        val now = 1_000_000_000_000L
        val day = DebugSessionStorePolicy.WINDOW_MS
        val files = listOf(
            DebugSessionShardMeta("old.log", now - day - 1, 10),
            DebugSessionShardMeta("new.log", now - 1, 10),
            DebugSessionShardMeta("executionLogLines", now, 10),
        )
        val picked = DebugSessionStorePolicy.selectRecentByMtime(files, now)
        assertEquals(listOf("new.log"), picked.map { it.name })
    }

    @Test
    fun rollerSkipsProtectedZipSources() {
        val files = listOf(
            DebugSessionShardMeta("a.log", 1, 200),
            DebugSessionShardMeta("b.log", 2, 200),
        )
        val delete = DebugSessionStorePolicy.filesToDeleteForCap(
            files,
            maxBytes = 250,
            protectNames = setOf("b.log"),
        )
        assertEquals(listOf("a.log"), delete)
        assertFalse(delete.contains("b.log"))
    }

    @Test
    fun shipGateRequiresPumpLines() {
        assertFalse(DebugSessionStorePolicy.shipGatePasses(0))
        assertTrue(DebugSessionStorePolicy.shipGatePasses(1))
    }

    @Test
    fun clearPolicyIgnoresTaskHistoryName() {
        assertFalse(DebugSessionStorePolicy.isSessionShard("executionLogLines"))
        assertTrue(DebugSessionStorePolicy.isSessionShard("session-1.log"))
    }
}
