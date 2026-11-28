package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.foregroundWorkSlotForTaskType
/**
 * 前台 batch / 延迟 AI 工作在阻塞解除、冷启动、依赖前序出队后的统一续跑契约。
 *
 * **与排队系统关系**（见 [ForegroundWorkLifecycle]）：
 * - [InferenceTaskCoordinator]：队列卡片、依赖 id、双 lane 租约、`activeTaskIds`；
 * - [ForegroundTaskExecutor]：worker 取得租约后 `taskStarted` → 生成中；
 * - [ForegroundWorkResumeProvider]：只回答「有没有活要干 / 该不该启动 worker」，**不**改队列顺序、不绕过租约。
 *
 * 单条前台任务（每日简报、翻译、搜索等 PerItem）不经 Provider，由触发方直接 `taskEnqueued` + `runWithLease`。
 */
interface ForegroundWorkResumeProvider {
    /** 首页三卡 slot；null 表示非 slot batch（预向量化等走独立 Scheduler）。 */
    val slot: ForegroundWorkSlot?

    /** 越小越先 resume（画像 → 分流 → 速览）。 */
    val resumePriority: Int
        get() = slot?.defaultResumePriority ?: Int.MAX_VALUE

    /** 是否有未完成 batch（持久化 runPending + 内存 pending + 队列占位且无 worker）。 */
    suspend fun hasPendingWork(): Boolean

    /** [DeferredBackgroundWorkResume]、冷启动、统一续跑入口。 */
    suspend fun resumePendingAfterBlockingWork(reason: String)

    /**
     * [InferenceTaskCoordinator.releaseDependentsOfRemovedPredecessor] 解除后继依赖后调用。
     * 默认与 [resumePendingAfterBlockingWork] 相同；子类可区分「仅依赖解除」场景。
     */
    suspend fun resumeAfterDependencyReleased(predecessorSlot: ForegroundWorkSlot?, reason: String) {
        resumePendingAfterBlockingWork(reason)
    }

    /** 数据清理 / 用户取消 batch 时清除 pending（可选）。 */
    suspend fun cancelPendingWork() {}

    /**
     * 能力设为「不运行」：batch 须 cancelWithProgress / 部分历史终态，禁止裸 [InferenceTaskCoordinator.taskCancelled]。
     * 与 [cancelForegroundWork] 区分：不设 userStop，以便 re-enable 后可自动续跑。
     */
    suspend fun stopForCapabilityDisabled() {}

    /** 能力从「不运行」恢复：清 stub、恢复 runPending、kick worker。 */
    suspend fun resumeAfterCapabilityReEnabled() {
        resumePendingAfterBlockingWork("capability-re-enabled")
    }

    /**
     * 推理任务列表取消单张 batch 卡：须写部分历史并 [finishForegroundWork]，禁止裸 [InferenceTaskCoordinator.taskCancelled]。
     */
    suspend fun cancelForegroundWork(taskId: String) {
        cancelPendingWork()
    }
}

val ForegroundWorkSlot.defaultResumePriority: Int
    get() = when (this) {
        ForegroundWorkSlot.HomeAiProfile -> 10
        ForegroundWorkSlot.HomeInboxTriage -> 20
        ForegroundWorkSlot.HomeAiInsight -> 30
    }

/**
 * 全 AI batch 续跑注册表：进程启动时一次性 register，**不绑定 ViewModel 生命周期**。
 * 首页 VM 仅提供 [HomeForegroundSchedulingContextBridge] 动态上下文，resume 由本注册表驱动。
 */
object ForegroundWorkResumeRegistry {
    private const val TAG = "ForegroundWorkResume"

    private val providers = CopyOnWriteArrayList<ForegroundWorkResumeProvider>()

    fun register(provider: ForegroundWorkResumeProvider) {
        providers.removeAll { it.slot != null && it.slot == provider.slot }
        providers.add(provider)
    }

    internal fun clearForTest() {
        providers.clear()
    }

    suspend fun resumeAllAfterBlockingWork(reason: String) {
        providers.sortedBy { it.resumePriority }.forEach { provider ->
            if (!provider.hasPendingWork()) return@forEach
            runCatching {
                provider.resumePendingAfterBlockingWork(reason)
            }.onFailure { error ->
                Log.w(TAG, "resume failed slot=${provider.slot} reason=$reason", error)
            }
        }
    }

    /**
     * 前序出队并释放直接后继后，按后继 slot 唤醒对应 Provider（不插队，仅启动 worker / bump）。
     */
    suspend fun cancelForegroundWork(taskId: String, taskType: String) {
        val slot = foregroundWorkSlotForTaskType(taskType)
        val provider = if (slot != null) {
            providers.firstOrNull { it.slot == slot }
        } else {
            null
        }
        if (provider != null) {
            runCatching {
                provider.cancelForegroundWork(taskId)
            }.onFailure { error ->
                Log.w(TAG, "cancelForegroundWork failed slot=$slot taskId=$taskId", error)
            }
            return
        }
        Log.w(TAG, "cancelForegroundWork: no provider for taskType=$taskType taskId=$taskId")
    }

    suspend fun stopForCapabilityDisabled(capability: com.xmankevin.lightspot.data.prefs.AiCapability) {
        val slot = foregroundWorkSlotForCapability(capability) ?: return
        val provider = providers.firstOrNull { it.slot == slot } ?: return
        runCatching {
            provider.stopForCapabilityDisabled()
        }.onFailure { error ->
            Log.w(TAG, "stopForCapabilityDisabled failed slot=$slot capability=${capability.key}", error)
        }
    }

    suspend fun resumeAfterCapabilityReEnabled(capability: com.xmankevin.lightspot.data.prefs.AiCapability) {
        val slot = foregroundWorkSlotForCapability(capability) ?: return
        val provider = providers.firstOrNull { it.slot == slot } ?: return
        runCatching {
            provider.resumeAfterCapabilityReEnabled()
        }.onFailure { error ->
            Log.w(TAG, "resumeAfterCapabilityReEnabled failed slot=$slot capability=${capability.key}", error)
        }
    }

    fun notifyDependentsReleased(
        removedPredecessorId: String,
        removedPredecessorSlot: ForegroundWorkSlot?,
        releasedDependents: List<InferenceTaskState>,
    ) {
        if (releasedDependents.isEmpty()) return
        val releasedSlots = releasedDependents
            .mapNotNull { foregroundWorkSlotForTaskType(it.taskType) }
            .distinct()
        if (releasedSlots.isEmpty()) return
        ForegroundWorkResumeGraph.require().appScope.launch(Dispatchers.IO) {
            providers.sortedBy { it.resumePriority }.forEach { provider ->
                val slot = provider.slot ?: return@forEach
                if (slot !in releasedSlots) return@forEach
                runCatching {
                    provider.resumeAfterDependencyReleased(
                        predecessorSlot = removedPredecessorSlot,
                        reason = "dependency-released-from-$removedPredecessorId",
                    )
                }.onFailure { error ->
                    Log.w(TAG, "dependency kick failed slot=$slot pred=$removedPredecessorId", error)
                }
            }
        }
    }
}
