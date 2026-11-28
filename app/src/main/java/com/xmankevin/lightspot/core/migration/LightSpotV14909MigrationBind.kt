package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.triage.TriageFollowRelocationPolicy

internal fun LightSpotV14909Migration.wiredSteps(): List<MigrationStep> = steps(
    needsSplit = {
        run {
            val topics = AppContainer.topicClassificationDataStore.getCustomTopics()
            val owned = AppContainer.topicClassificationDataStore.getTagToTopic().values.toSet()
            val heaps = AppContainer.inboxTriageDataStore.loadHomeHeapRecords().map { it.title }.toSet()
            val follows = AppContainer.inboxTriageDataStore.getUserRules().followedTitleSet()
            val result = TriageFollowRelocationPolicy.relocate(
                customTopics = topics,
                favoriteOwnedTopics = owned,
                heapTitles = heaps,
                existingTriageFollows = follows,
            )
            result.customTopics != topics || result.triageFollows != follows
        }
    },
    split = {
        val topics = AppContainer.topicClassificationDataStore.getCustomTopics()
        val owned = AppContainer.topicClassificationDataStore.getTagToTopic().values.toSet()
        val store = AppContainer.inboxTriageDataStore
        val heaps = store.loadHomeHeapRecords().map { it.title }.toSet()
        val rules = store.getUserRules()
        val result = TriageFollowRelocationPolicy.relocate(
            customTopics = topics,
            favoriteOwnedTopics = owned,
            heapTitles = heaps,
            existingTriageFollows = rules.followedTitleSet(),
        )
        if (result.customTopics != topics) {
            AppContainer.topicClassificationDataStore.setCustomTopics(result.customTopics)
        }
        if (result.triageFollows != rules.followedTitleSet()) {
            store.setUserRules(rules.copy(followedHeapTitles = result.triageFollows.toList()))
        }
        1
    },
)
