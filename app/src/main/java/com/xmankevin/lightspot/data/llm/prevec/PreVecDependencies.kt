package com.xmankevin.lightspot.data.llm.prevec

import android.content.Context
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.OnDeviceLlmManager
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

internal object PreVecGraph {
    @Volatile var stores: PreVecSchedulerHost? = null
    @Volatile var runtime: PreVecLaneHost? = null
    @Volatile var notifier: PreVecNotifierHost? = null
    @Volatile var scheduler: PreVecScheduler? = null

    fun requireStores(): PreVecSchedulerHost = checkNotNull(stores) { "PreVecGraph.stores 尚未装配" }
    fun requireRuntime(): PreVecLaneHost = checkNotNull(runtime) { "PreVecGraph.runtime 尚未装配" }
    fun requireNotifier(): PreVecNotifierHost = checkNotNull(notifier) { "PreVecGraph.notifier 尚未装配" }
    fun requireScheduler(): PreVecScheduler = checkNotNull(scheduler) { "PreVecGraph.scheduler 尚未装配" }
}

/** 预向量化调度宿主：仓库与模型，真实字段 ≤15。 */
internal class PreVecSchedulerHost(
    val feedRepository: FeedRepository,
    val favoritesDataStore: FavoritesDataStore,
    val vectorizedLinksDataStore: VectorizedLinksDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val notInterestedDataStore: NotInterestedDataStore,
    val notInterestedVectorStore: VectorStore,
    val notInterestedVectorPendingDataStore: NotInterestedVectorPendingDataStore,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore,
    val vectorStore: VectorStore,
    val rssSourceDataStore: RssSourceDataStore,
    val aiUserProfileDataStore: AiUserProfileDataStore,
    val llmTaskRouter: LlmTaskRouter,
    val onDeviceLlmManager: OnDeviceLlmManager,
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val semanticSearchHelper: SemanticSearchHelper,
)

/** 车道 / 队列宿主：运行时与门控，真实字段 ≤15。 */
internal class PreVecLaneHost(
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val onDeviceEmbedding: OnDeviceEmbedding,
    val appScope: CoroutineScope,
    val appContext: Context,
    val backgroundPreVectorizationState: StateFlow<BackgroundPreVectorizationState>,
    val uiPerformanceProtected: StateFlow<Boolean>,
    val aiProfileScheduler: () -> AiProfileScheduler?,
    val isOnDeviceTaskQueueInitialized: () -> Boolean,
    val isInferenceTaskCoordinatorInitialized: () -> Boolean,
    val isMainLlmModelLoadActive: () -> Boolean,
    val hasActiveBackgroundPreVectorizationWork: () -> Boolean,
    val isPreVectorizationEmbeddingLoadActive: () -> Boolean,
    val isPreVectorizationEncodeActive: () -> Boolean,
    val isPreVectorizationGateWaitActive: () -> Boolean,
)

/** 保活 / 通知宿主：UI 副作用，真实字段 ≤15。 */
internal class PreVecNotifierHost(
    val shouldHoldKeepAliveOverlayNow: () -> Boolean,
    val isPreVecSchedulerInitialized: () -> Boolean,
    val onBecameInteractive: () -> Unit,
    val setUiPerformanceProtected: (Boolean) -> Unit,
    val armPreVectorizationBackgroundKeepAlive: () -> Unit,
    val disarmPreVectorizationBackgroundKeepAlive: () -> Unit,
    val refreshPreVectorizationPipelineLabelsForConfiguredMode: suspend () -> Unit,
    val updateBackgroundPreVectorizationState: ((BackgroundPreVectorizationState) -> BackgroundPreVectorizationState) -> Unit,
    val applyPreVectorizationScheduleForCurrentUi: (BackgroundPreVectorizationTaskState, Boolean) -> BackgroundPreVectorizationTaskState,
    val setPreVectorizationEmbeddingLoadActive: (Boolean) -> Unit,
    val setPreVectorizationEncodeActive: (Boolean) -> Unit,
    val setPreVectorizationGateWaitActive: (Boolean) -> Unit,
    val syncPreVectorizationLaneStatusesForCurrentUi: () -> Unit,
    val refreshPreVectorizationNotificationIfKeepAlive: () -> Unit,
    val syncPreVectorizationBackgroundKeepAlive: () -> Unit,
)

internal fun PreVecNotifierHost.scheduleTask(
    task: BackgroundPreVectorizationTaskState,
    isEnhancementLane: Boolean = false,
): BackgroundPreVectorizationTaskState = applyPreVectorizationScheduleForCurrentUi(task, isEnhancementLane)
