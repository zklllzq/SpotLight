package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightCentroidTest {

    @Test
    fun tagCentroid_averagesFavoritesWithThatTag() {
        val centroids = computeReadingInsightFollowCentroids(
            followTags = listOf("台积电"),
            followTopics = emptyList(),
            tagToTopic = emptyMap(),
            favoriteTagsByLink = mapOf(
                "a" to listOf("台积电"),
                "b" to listOf("台积电"),
            ),
            articleVectorsByLink = mapOf(
                "a" to floatArrayOf(1f, 0f),
                "b" to floatArrayOf(0f, 1f),
            ),
        )
        val avg = centroids.getValue("台积电")
        assertEquals(0.5f, avg[0], 0.0001f)
        assertEquals(0.5f, avg[1], 0.0001f)
    }

    @Test
    fun topicCentroid_averagesFavoritesMappedToThatTopic() {
        val centroids = computeReadingInsightFollowCentroids(
            followTags = emptyList(),
            followTopics = listOf("芯片"),
            tagToTopic = mapOf("台积电" to "芯片", "光刻机" to "芯片"),
            favoriteTagsByLink = mapOf(
                "a" to listOf("台积电"),
                "b" to listOf("光刻机"),
            ),
            articleVectorsByLink = mapOf(
                "a" to floatArrayOf(1f, 0f),
                "b" to floatArrayOf(1f, 0f),
            ),
        )
        assertNotNull(centroids["芯片"])
    }

    @Test
    fun fewerThanTwoVectors_skipsCentroid() {
        val centroids = computeReadingInsightFollowCentroids(
            followTags = listOf("台积电"),
            followTopics = listOf("芯片"),
            tagToTopic = mapOf("台积电" to "芯片"),
            favoriteTagsByLink = mapOf("a" to listOf("台积电")),
            articleVectorsByLink = mapOf("a" to floatArrayOf(1f, 0f)),
        )
        assertNull(centroids["台积电"])
        assertNull(centroids["芯片"])
    }

    @Test
    fun centroidCompute_doesNotCallEmbedding() {
        val source = SourceGuard.read("data/insight/profile/ReadingInsightCentroids.kt")
        assertFalse(source.hasCode("encodeBatch"))
        assertFalse(source.hasCode("OnDeviceEmbedding"))
    }

    @Test
    fun matchInputsLoader_readsSavedCentroids() {
        val loader = SourceGuard.read("data/insight/profile/ReadingInsightMatchInputsLoader.kt")
        assertTrue(loader.hasCode("ReadingInsightCentroidStore.current()"))
        listOf("ui/screens/MyAiProfileViewModel.kt", "ui/screens/SettingsViewModel.kt").forEach { page ->
            assertFalse("$page 不得自己算对照平均", SourceGuard.read(page).hasCode("ReadingInsightCentroidLedgerStore"))
        }
    }

    @Test
    fun coordinator_startsFromProcessOwnerAfterStartupReady() {
        val graph = SourceGuard.read("core/graph/InsightProcessGraph.kt")
        assertFalse("不得自建脱离所有者的作用域", graph.hasCode("CoroutineScope("))
        assertTrue(graph.hasCode("processLifecycleCoordinator.startReadingInsightCentroids("))
        val lifecycle = SourceGuard.read("core/lifecycle/ProcessLifecycleCoordinator.kt")
        assertTrue(KotlinAst.functionTail(lifecycle, "startReadingInsightCentroids").hasCode("gate.awaitReady()"))
        val run = KotlinAst.functionTail(
            SourceGuard.read("data/insight/profile/ReadingInsightCentroidCoordinator.kt"),
            "run",
        )
        assertTrue(run.hasCode("contentRevisionFlow"))
        assertTrue("一次失败不得停掉后面的更新", run.hasCode("runCatchingCancellable { refresh() }"))
        assertTrue(KotlinAst.functionTail(SourceGuard.read("data/llm/prevec/SqliteVectorStore.kt"), "insert").hasCode("contentRevision"))
    }

    @Test
    fun duplicateTagOnOneArticle_doesNotCountAsTwo() {
        val centroids = computeReadingInsightFollowCentroids(
            followTags = emptyList(),
            followTopics = listOf("芯片"),
            tagToTopic = mapOf("台积电" to "芯片", "光刻机" to "芯片"),
            favoriteTagsByLink = mapOf("a" to listOf("台积电", "光刻机")),
            articleVectorsByLink = mapOf("a" to floatArrayOf(1f, 0f)),
        )
        assertNull(centroids["芯片"])
    }

    @Test
    fun sameCentroids_doNotNotifyPagesAgain() {
        ReadingInsightCentroidStore.save(mapOf("芯片" to floatArrayOf(1f, 0f)))
        val before = ReadingInsightCentroidStore.current()
        ReadingInsightCentroidStore.save(mapOf("芯片" to floatArrayOf(1f, 0f)))
        assertSame(before, ReadingInsightCentroidStore.current())
        ReadingInsightCentroidStore.save(emptyMap())
    }

    @Test
    fun ledger_updatesOnlyChangedFavorite() {
        val ledger = ReadingInsightCentroidLedgerStore()
        val first = ledger.replaceAll(
            followTags = listOf("台积电"),
            followTopics = emptyList(),
            tagToTopic = emptyMap(),
            favoriteTagsByLink = mapOf(
                "a" to listOf("台积电"),
                "b" to listOf("台积电"),
            ),
            articleVectorsByLink = mapOf(
                "a" to floatArrayOf(1f, 0f),
                "b" to floatArrayOf(0f, 1f),
            ),
        )
        assertEquals(0.5f, first.getValue("台积电")[0], 0.0001f)
        val second = ledger.sync(
            followTags = listOf("台积电"),
            followTopics = emptyList(),
            tagToTopic = emptyMap(),
            favoriteTagsByLink = mapOf(
                "a" to listOf("台积电"),
                "b" to listOf("台积电"),
                "c" to listOf("台积电"),
            ),
            articleVectorsByLink = mapOf(
                "a" to floatArrayOf(1f, 0f),
                "b" to floatArrayOf(0f, 1f),
                "c" to floatArrayOf(1f, 0f),
            ),
        )
        val avg = second.getValue("台积电")
        assertEquals(2f / 3f, avg[0], 0.0001f)
        assertEquals(1f / 3f, avg[1], 0.0001f)
    }
}
