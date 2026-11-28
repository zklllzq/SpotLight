package com.xmankevin.lightspot.service

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceLiveUpdateNotificationTest {

    @Test
    fun chipTextFor_usesTaskPhaseAsIs() {
        assertEquals("云端改写脚本⋯", InferenceLiveUpdateNotification.chipTextFor("云端改写脚本⋯"))
        assertEquals("TTS 合成 (1/12)", InferenceLiveUpdateNotification.chipTextFor("TTS 合成 (1/12)"))
        assertEquals("生成中 12/40", InferenceLiveUpdateNotification.chipTextFor("生成中 12/40"))
        assertEquals("加载模型", InferenceLiveUpdateNotification.chipTextFor("加载模型"))
        assertEquals("", InferenceLiveUpdateNotification.chipTextFor("   "))
    }

    @Test
    fun resolveProgress_keepsDeterminateWhenCallerMislabelsIndeterminate() {
        val resolved = InferenceLiveUpdateNotification.resolveProgress(
            indeterminateProgress = true,
            progressMax = 40,
            progressValue = 12,
            message = "向量化中 12/40",
        )
        assertFalse(resolved.indeterminate)
        assertEquals(40, resolved.max)
        assertEquals(12, resolved.value)
    }

    @Test
    fun resolveProgress_parsesFractionFromMessage() {
        val resolved = InferenceLiveUpdateNotification.resolveProgress(
            indeterminateProgress = true,
            progressMax = 0,
            progressValue = 0,
            message = "加载模型 3/20",
        )
        assertFalse(resolved.indeterminate)
        assertEquals(20, resolved.max)
        assertEquals(3, resolved.value)
    }

    @Test
    fun themePrimaryArgb_matchesLightSpotTheme() {
        assertEquals(0xFF165DFF.toInt(), InferenceLiveUpdateNotification.themePrimaryArgb(night = false))
        assertEquals(0xFF337EFF.toInt(), InferenceLiveUpdateNotification.themePrimaryArgb(night = true))
    }

    @Test
    fun nextCoalesceDelayMs_postsImmediatelyThenWaits() {
        assertEquals(0L, InferenceLiveUpdateNotification.nextCoalesceDelayMs(1000L, 0L, 1000L))
        assertEquals(0L, InferenceLiveUpdateNotification.nextCoalesceDelayMs(2500L, 1000L, 1000L))
        assertEquals(400L, InferenceLiveUpdateNotification.nextCoalesceDelayMs(1600L, 1000L, 1000L))
    }

    @Test
    fun shouldRefreshStartForeground_onlyOnInterval() {
        assertTrue(
            InferenceLiveUpdateNotification.shouldRefreshStartForeground(1000L, 0L, 3000L),
        )
        assertFalse(
            InferenceLiveUpdateNotification.shouldRefreshStartForeground(2000L, 1000L, 3000L),
        )
        assertTrue(
            InferenceLiveUpdateNotification.shouldRefreshStartForeground(5000L, 1000L, 3000L),
        )
    }

    @Test
    fun liveUpdateSource_doesNotPutTrackerIconOnProgressBar() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/service/InferenceLiveUpdateNotification.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/service/InferenceLiveUpdateNotification.kt")
        val text = src.readCode()
        assertFalse(text.hasCode("setProgressTrackerIcon"))
        assertFalse(text.hasCode("setProgressEndIcon"))
        assertFalse(text.hasCode("setProgressStartIcon"))
        assertFalse(text.hasCode("NotificationCompat.ProgressStyle"))
        assertFalse(text.hasCode("setStyle("))
        assertFalse(text.hasCode("setProgress("))
        assertFalse(text.hasCode("smallIconRes"))
        assertFalse(text.hasCode("ic_launcher_foreground"))
        assertFalse(text.hasCode("ic_launcher_monochrome"))
        assertTrue(text.hasCode("getApplicationIcon"))
        assertTrue(text.hasCode("IconCompat.createWithBitmap"))
        assertTrue(text.hasCode("setLargeIcon"))
    }

    @Test
    fun composeCopy_includesCapabilityBackendProgressAndSubject() {
        val copy = InferenceLiveUpdateNotification.composeCopy(
            fallbackMessage = "加载模型",
            taskType = "单篇摘要",
            phase = "加载模型",
            backendLabel = "GPU (OpenCL)",
            subjectTitle = "一篇很长的文章标题用来测试截断是否会发生在合适的位置上",
            progress = InferenceLiveUpdateNotification.ResolvedProgress(
                indeterminate = false,
                max = 10,
                value = 3,
            ),
        )
        assertEquals("单篇摘要 · OpenCL", copy.title)
        assertTrue(copy.text.contains("加载模型"))
        assertTrue(copy.text.contains("3/10"))
        assertTrue(copy.text.contains("…"))
        assertEquals("加载模型", copy.chip)
        assertEquals(1, Regex("""3/10""").findAll(copy.text).count())
    }

    @Test
    fun composeCopy_doesNotRepeatProgressAlreadyInPhase() {
        val copy = InferenceLiveUpdateNotification.composeCopy(
            fallbackMessage = "生成中 12/40",
            taskType = "AI 速览",
            phase = "生成中 12/40",
            backendLabel = "GPU (OpenCL)",
            subjectTitle = null,
            progress = InferenceLiveUpdateNotification.ResolvedProgress(
                indeterminate = false,
                max = 40,
                value = 12,
            ),
        )
        assertEquals("AI 速览 · OpenCL", copy.title)
        assertEquals("生成中 12/40", copy.text)
        assertEquals("生成中 12/40", copy.chip)
        assertEquals(1, Regex("""12/40""").findAll(copy.text).count())
    }

    @Test
    fun composeCopy_doesNotRepeatProgressAlreadyInPrevecMessage() {
        val copy = InferenceLiveUpdateNotification.composeCopy(
            fallbackMessage = "向量化中 · 进度 8/20",
            taskType = "预向量化",
            phase = "向量化中 · 进度 8/20",
            backendLabel = "GPU (OpenCL)",
            subjectTitle = null,
            progress = InferenceLiveUpdateNotification.ResolvedProgress(
                indeterminate = false,
                max = 20,
                value = 8,
            ),
        )
        assertEquals("预向量化 · OpenCL", copy.title)
        assertEquals("向量化中 · 进度 8/20", copy.text)
        assertEquals("向量化中 · 进度 8/20", copy.chip)
        assertEquals(1, Regex("""8/20""").findAll(copy.text).count())
    }

    @Test
    fun composeCopy_hybridPodcastCloudRewriteUsesPhaseAsChip() {
        val copy = InferenceLiveUpdateNotification.composeCopy(
            fallbackMessage = "云端改写脚本⋯",
            taskType = "文章播客",
            phase = "云端改写脚本⋯",
            backendLabel = "云端+端侧",
            subjectTitle = "一篇文章",
            progress = InferenceLiveUpdateNotification.ResolvedProgress(
                indeterminate = true,
                max = 0,
                value = 0,
            ),
        )
        assertEquals("文章播客 · 端云协同", copy.title)
        assertTrue(copy.text.contains("云端改写脚本⋯"))
        assertEquals("云端改写脚本⋯", copy.chip)
    }

    @Test
    fun foregroundLane_noPlaceholderWhenNothingVisible() {
        val hidden = InferenceLaneState(message = "端侧模型推理中⋯", visible = false)
        assertEquals(null, pickVisibleInferenceLane(hidden, hidden, hidden))
        val prevec = InferenceLaneState(message = "向量化中 · 进度 1/4", taskType = "预向量化", visible = true)
        assertEquals(prevec, pickVisibleInferenceLane(hidden, hidden, prevec))
        val source = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/service/InferenceService.kt").readCode()
        assertFalse(source.hasText("推理任务进行中"))
    }

    @Test
    fun prevecOnlyNotification_titledPrevec() {
        val copy = InferenceLiveUpdateNotification.composeCopy(
            fallbackMessage = "后台预向量化中⋯",
            taskType = "预向量化",
            phase = null,
            backendLabel = "",
            subjectTitle = null,
            progress = InferenceLiveUpdateNotification.ResolvedProgress(indeterminate = true, max = 0, value = 0),
        )
        assertEquals("预向量化", copy.title)
        assertFalse(copy.title.contains("推理任务"))
        assertFalse(copy.text.contains("推理任务"))
    }

    @Test
    fun shortBackendLabel_hybridBeforeCloud() {
        assertEquals("端云协同", InferenceLiveUpdateNotification.shortBackendLabel("云端+端侧"))
        assertEquals("端云协同", InferenceLiveUpdateNotification.shortBackendLabel("端侧+云端"))
        assertEquals("云端", InferenceLiveUpdateNotification.shortBackendLabel("云端"))
        assertEquals("OpenCL", InferenceLiveUpdateNotification.shortBackendLabel("GPU (OpenCL)"))
    }

    @Test
    fun resolveProgress_indeterminateWithoutNumbers() {
        val resolved = InferenceLiveUpdateNotification.resolveProgress(
            indeterminateProgress = true,
            progressMax = 0,
            progressValue = 0,
            message = "端侧模型推理中⋯",
        )
        assertTrue(resolved.indeterminate)
    }
}
