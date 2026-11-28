package com.xmankevin.lightspot.service

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceNotificationLaneCallSiteGuardTest {

    @Test
    fun prevecUsesBackgroundLaneNotOnDevice() {
        val keep = SourceGuard.read("data/llm/prevec/PreVecKeepAliveCoordinator.kt")
        val refresh = keep.substringAfter("private fun refreshPreVectorizationServiceNotification()")
        assertTrue(refresh.hasCode("InferenceService.updateBackground("))
        assertFalse(refresh.hasCode("InferenceService.updateProgress("))
        assertFalse(refresh.hasCode("InferenceService.updateOnDevice("))
        val keepAlive = KotlinAst.functionSpan(keep, "syncPreVectorizationBackgroundKeepAlive", "refreshPreVectorizationServiceNotification")
        assertTrue(keepAlive.hasCode("InferenceService.updateBackground(") || keepAlive.hasCode("clearBackground("))
        assertTrue(keepAlive.hasCode("InferenceService.syncForegroundLanes("))
        assertFalse(keepAlive.hasCode("InferenceService.updateProgress("))
    }

    /** 每次刷新都 cancel 未显示车道会被系统按重复操作限流（Shedding cancel (dupe)），只取消确实发出过的车道。 */
    @Test
    fun laneCancelsOnlyPostedNotifications() {
        val src = SourceGuard.read("service/InferenceService.kt")
        val rawCancel = Regex("""\bnm\??\.cancel\(""").findAll(src).count()
        assertTrue("车道通知须经 cancelLaneIfPosted 取消，发现直接 cancel $rawCancel 处", rawCancel == 0)
        assertTrue(src.hasCode("if (postedLaneIds.remove(id)) cancel(id)"))
        listOf("ON_DEVICE_NOTIFICATION_ID", "CLOUD_NOTIFICATION_ID", "BACKGROUND_NOTIFICATION_ID").forEach { id ->
            assertTrue("$id 发出后须登记", src.hasCode("postedLaneIds.add($id)"))
        }
    }

    @Test
    fun foregroundServiceNotificationIdsAreUnique() {
        val idDecl = Regex("""(?:NOTIFICATION_ID|_NOTIFICATION_ID)\s*=\s*(\d+)""")
        val ids = listOf(
            "service/InferenceService.kt",
            "service/ConfigExportForegroundService.kt",
            "service/ConfigImportForegroundService.kt",
        ).flatMap { path -> idDecl.findAll(SourceGuard.read(path)).map { it.groupValues[1] to path }.toList() }
        val dupes = ids.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
        assertTrue("前台服务通知 ID 重复会互相覆盖/取消：$dupes", ids.size >= 5 && dupes.isEmpty())
    }

    @Test
    fun serviceSyncsLanesBeforeStartForeground() {
        val src = SourceGuard.read("service/InferenceService.kt")
        val onCreate = src.let { KotlinAst.functionTail(it, "onCreate") }
        val createSync = onCreate.indexOf("syncForegroundLanes")
        val createStart = onCreate.indexOf("safeStartForeground")
        assertTrue(createSync >= 0 && createStart >= 0 && createSync < createStart)
        val onStart = src.let { KotlinAst.functionTail(it, "onStartCommand") }
        val startSync = onStart.indexOf("syncForegroundLanes")
        val startFg = onStart.indexOf("safeStartForeground")
        assertTrue(startSync >= 0 && startFg >= 0 && startSync < startFg)
        assertTrue(src.hasCode("FOREGROUND_SERVICE_IMMEDIATE"))
        assertFalse(src.hasCode("FOREGROUND_SERVICE_DEFERRED"))
    }

    @Test
    fun hybridPodcastCloudRewriteGoesThroughCloudQueue() {
        val podcast = SourceGuard.read("data/podcast/generation/PodcastService.kt")
        val reportAt = podcast.indexOf("reportCloudTask(")
        val scriptAt = podcast.indexOf("generateCloudPodcastDeepSeekScript(")
        assertTrue(reportAt >= 0 && scriptAt >= 0 && reportAt < scriptAt)
        assertTrue(podcast.hasText("云端改写脚本"))
        val gen = SourceGuard.read("data/llm/podcast/PodcastRunner.kt")
            .let { KotlinAst.functionTail(it, "generateCloudPodcastDeepSeekScript") }
        assertFalse(
            "DeepSeek 脚本入口不得自己再套一层 reportCloudTask，外层 PodcastService 已排队",
            gen.hasCode("reportCloudTask("),
        )
    }

    @Test
    fun serviceDoesNotDumpStartMessageIntoOnDeviceLane() {
        val src = SourceGuard.read("service/InferenceService.kt")
        val startFn = src.let { KotlinAst.functionTail(it, "start") }
        assertFalse(
            "start() 不得把 extra message 写入 onDeviceState",
            startFn.hasCode("onDeviceState ="),
        )
        assertTrue(src.hasCode("fun syncForegroundLanes("))
        assertTrue(src.hasCode("fun updateBackground("))
        assertTrue(src.hasCode("fun updateCloud("))
        assertTrue(src.hasCode("nm.notify(CLOUD_NOTIFICATION_ID"))
        assertTrue(src.hasCode("nm.notify(BACKGROUND_NOTIFICATION_ID"))
    }
}
