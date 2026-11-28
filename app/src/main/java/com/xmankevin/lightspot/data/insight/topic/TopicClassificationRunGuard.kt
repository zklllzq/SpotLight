package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_RUNNING
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 主题分类任务运行期快照：取消时恢复 [TopicClassificationDataStore.tagToTopic] 与分类状态，
 * 避免推理列表「停止」后关注主题页进度条常亮、历史映射丢失。
 */
object TopicClassificationRunGuard {

    private val mutex = Mutex()
    private var snapshotTagToTopic: Map<String, String>? = null
    private var snapshotStatus: String? = null

    suspend fun beginRun(store: TopicClassificationDataStore) {
        mutex.withLock {
            if (snapshotTagToTopic == null) {
                snapshotTagToTopic = store.getTagToTopic()
                val current = store.classificationStatus.first()
                snapshotStatus = if (current == TOPIC_STATUS_RUNNING) {
                    TOPIC_STATUS_COMPLETED
                } else {
                    current
                }
            }
            store.setClassificationStatus(TOPIC_STATUS_RUNNING)
        }
    }

    /** 任务正常结束：丢弃快照（结果已由 [runTopicClassification] 写入）。 */
    suspend fun completeRun() {
        mutex.withLock {
            snapshotTagToTopic = null
            snapshotStatus = null
        }
    }

    /** 用户取消：恢复开始推理前的 tag→topic 与状态。 */
    suspend fun cancelRun(store: TopicClassificationDataStore) {
        mutex.withLock {
            val snap = snapshotTagToTopic ?: return@withLock
            store.setTagToTopic(snap)
            store.setClassificationStatus(snapshotStatus ?: TOPIC_STATUS_COMPLETED)
            snapshotTagToTopic = null
            snapshotStatus = null
        }
    }
}
