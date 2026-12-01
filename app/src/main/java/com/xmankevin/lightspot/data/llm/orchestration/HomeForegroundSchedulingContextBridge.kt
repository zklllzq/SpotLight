package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability

/**
 * 首页前台流水线（分流 / 速览）调度所需的动态上下文。
 * [HomeViewModel] 在 init 注册、[onCleared] 注销；Scheduler / ResumeProvider 经 [HomeForegroundSchedulingContextBridge] 读取。
 */
data class HomeForegroundSchedulingContext(
    val feedItems: List<FeedItem>,
    val triageRunning: Boolean,
    val lastAutoBumpKey: String?,
    val triageDoneLinks: Set<String>,
    /** 已进堆的资讯链接；自动分流只对未入堆且未标 done 的增量请求 bump。 */
    val triageAssignedLinks: Set<String> = emptySet(),
    val readLinks: Set<String>,
    /** 新分流候选 key 与 lastAutoBumpKey 不一致时请求 bump（与 worker 是否启动无关）。 */
    val requestTriageBump: (candidateKey: String) -> Unit,
    /** 与 [HomeForegroundPipeline.shouldDeferInsightWorkerForActiveTriage] 一致的三路 gate。 */
    val triageBlockingInsightWorker: suspend () -> Boolean,
    /** 分流从 running→idle 的 elapsedRealtime 时间戳；null 表示从未空闲。用于 6.6 idle detection。 */
    val triageIdleSinceElapsedMs: Long? = null,
)

class HomeForegroundSchedulingContextBridge {
    @Volatile
    private var provider: (suspend () -> HomeForegroundSchedulingContext)? = null

    fun register(provider: suspend () -> HomeForegroundSchedulingContext) {
        this.provider = provider
    }

    fun unregister() {
        provider = null
    }

    suspend fun current(): HomeForegroundSchedulingContext? = provider?.invoke()
}

/**
 * 分流 batch 续跑信号：由 [HomeInboxTriageForegroundResumeProvider] 发出，[HomeViewModel] 收集后 bump 触发器。
 */
object InboxTriageResumeGate {
    const val REASON_USER_FORCE = "user-force"
    private val requests = kotlinx.coroutines.flow.MutableSharedFlow<String>(
        extraBufferCapacity = 1,
    )
    val resumeRequests: kotlinx.coroutines.flow.SharedFlow<String> = requests

    fun requestResume(reason: String) {
        val rt = ForegroundWorkResumeGraph.runtime
        if (rt != null &&
            rt.isLlmTaskRouterInitialized() &&
            rt.llmTaskRouter.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE)
        ) {
            return
        }
        requests.tryEmit(reason)
    }

    private val userStopRequested = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * 用户点停止（刷新胶囊 / 推理列表）：本轮分流收尾时据此只在本进程钉住这批候选；
     * 其它原因的取消不标，收尾时撤销认领。
     */
    fun markUserStop() = userStopRequested.set(true)

    fun consumeUserStop(): Boolean = userStopRequested.getAndSet(false)
}
