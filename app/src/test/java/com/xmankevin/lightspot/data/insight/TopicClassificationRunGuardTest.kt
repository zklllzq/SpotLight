package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_RUNNING
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.insight.topic.TopicClassificationRunGuard
@RunWith(RobolectricTestRunner::class)
class TopicClassificationRunGuardTest {

    @Test
    fun cancelRun_restoresTagToTopicAndStatusBeforeBeginRun() = runBlocking {
        val store = TopicClassificationDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
        store.setTagToTopic(mapOf("AI" to "科技", "汽车" to "出行"))
        store.setClassificationStatus(TOPIC_STATUS_COMPLETED)

        TopicClassificationRunGuard.beginRun(store)
        store.setTagToTopic(mapOf("AI" to "其他"))
        assertEquals(TOPIC_STATUS_RUNNING, store.classificationStatus.first())

        TopicClassificationRunGuard.cancelRun(store)

        assertEquals(TOPIC_STATUS_COMPLETED, store.classificationStatus.first())
        assertEquals(mapOf("AI" to "科技", "汽车" to "出行"), store.getTagToTopic())
    }

    @Test
    fun completeRun_discardsSnapshotWithoutRestore() = runBlocking {
        val store = TopicClassificationDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
        store.setTagToTopic(mapOf("芯片" to "科技"))
        store.setClassificationStatus(TOPIC_STATUS_COMPLETED)

        TopicClassificationRunGuard.beginRun(store)
        store.mergeTagToTopic(mapOf("芯片" to "半导体"))
        TopicClassificationRunGuard.completeRun()

        assertEquals(mapOf("芯片" to "半导体"), store.getTagToTopic())
        TopicClassificationRunGuard.cancelRun(store)
        assertEquals(mapOf("芯片" to "半导体"), store.getTagToTopic())
    }
}
