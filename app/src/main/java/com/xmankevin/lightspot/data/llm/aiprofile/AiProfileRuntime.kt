package com.xmankevin.lightspot.data.llm.aiprofile
import android.content.Context
import com.xmankevin.lightspot.data.prefs.ReadingInsightsDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
internal object AiProfileGraph {
    @Volatile
    var runtime: AiProfileRuntime? = null

    fun require(): AiProfileRuntime = checkNotNull(runtime) { "AiProfileGraph 尚未装配" }
}

class AiProfileRuntime(
    val appScope: CoroutineScope,
    val appContext: Context,
    val aiUserProfileDataStore: AiUserProfileDataStore,
    val llmTaskRouter: LlmTaskRouter,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val backgroundPreVectorizationState: StateFlow<BackgroundPreVectorizationState>,
    val topicClassificationDataStore: TopicClassificationDataStore,
    val notInterestedDataStore: NotInterestedDataStore,
    val favoritesDataStore: FavoritesDataStore,
    val notInterestedVectorStore: VectorStore,
    val readingInsightsDataStore: ReadingInsightsDataStore,
    val readLaterDataStore: ReadLaterDataStore,
    val podcastDataStore: PodcastDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
)
