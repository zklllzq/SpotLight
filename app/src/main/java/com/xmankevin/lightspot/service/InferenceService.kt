package com.xmankevin.lightspot.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import java.lang.ref.WeakReference

/**
 * 共享推理前台 Service：端侧 / 云侧 / 端云协同 / 预向量化在 RUNNING_FULL
 * （退后台、息屏、锁屏，与预向量化同一套门控）时共用这一条 Service。
 *
 * 三车道各自一条通知，互不覆盖：
 * - 前台端侧：翻译 / 收藏 / 端侧播客 / AI 速览（端侧）等
 * - 前台云侧/端云协同：云端任务
 * - 后台：预向量化 / 增强预向量化 / 不感兴趣整理
 */
class InferenceService : Service() {

    companion object {
        const val ON_DEVICE_NOTIFICATION_ID = 9001
        const val CLOUD_NOTIFICATION_ID = 9002
        const val BACKGROUND_NOTIFICATION_ID = 9005
        private const val STOP_SERVICE_DELAY_MS = 800L

        @Volatile
        private var foregroundActive = false

        private val stopHandler = Handler(Looper.getMainLooper())
        private var pendingStopRunnable: Runnable? = null
        private var pendingVisualRunnable: Runnable? = null
        private var pendingTerminalResync: Runnable? = null
        @Volatile
        private var lastPostedElapsedMs = 0L
        @Volatile
        private var lastStartForegroundElapsedMs = 0L
        @Volatile
        private var lastFgsNotificationId = ON_DEVICE_NOTIFICATION_ID
        /**
         * 已发出、尚未移除的车道通知。只对其中的 ID 调 cancel：无条件 cancel 未显示车道会被系统按重复操作限流。
         * 进程启动时按「三条都可能残留」起步，首轮各清一次上个进程留下的普通通知。
         */
        private val postedLaneIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>().apply {
            addAll(listOf(ON_DEVICE_NOTIFICATION_ID, CLOUD_NOTIFICATION_ID, BACKGROUND_NOTIFICATION_ID))
        }

        private fun NotificationManager.cancelLaneIfPosted(id: Int) {
            if (postedLaneIds.remove(id)) cancel(id)
        }

        @Volatile
        private var appContextRef: Context? = null
        @Volatile
        private var onDeviceTerminalHold = false
        @Volatile
        private var cloudTerminalHold = false

        @Volatile
        private var onDeviceState = InferenceLaneState()
        @Volatile
        private var cloudState = InferenceLaneState()
        @Volatile
        private var backgroundState = InferenceLaneState()

        private var runningServiceRef: WeakReference<InferenceService>? = null

        private fun bindRunningService(service: InferenceService) {
            runningServiceRef = WeakReference(service)
        }

        private fun unbindRunningService(service: InferenceService) {
            if (runningServiceRef?.get() === service) {
                runningServiceRef = null
            }
        }

        /** 启动前台 Service。车道文案由 [syncForegroundLanes] / [updateBackground] 写入，不吃启动参数。 */
        fun start(context: Context) {
            cancelPendingStop()
            val intent = Intent(context, InferenceService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: ForegroundServiceStartNotAllowedException) {
                android.util.Log.w("InferenceService", "start skipped: FGS not allowed in background", e)
            } catch (e: IllegalStateException) {
                android.util.Log.w("InferenceService", "start skipped: $e")
            }
        }

        /** 停止前台 Service 并清除通知。 */
        fun stop(context: Context) {
            cancelPendingStop()
            dismissNotification(context)
            context.stopService(Intent(context, InferenceService::class.java))
        }

        /** 推理队列空闲时调用：立即移除通知；Service 本体稍后再 stop，避免与 startForeground 竞态。 */
        fun stopWhenIdle(context: Context) {
            cancelPendingStop()
            val wasForeground = foregroundActive
            dismissNotification(context)
            val instance = runningServiceRef?.get()
            if (instance != null) {
                instance.stopSelf()
                return
            }
            val appContext = context.applicationContext
            val delayMs = if (wasForeground) 0L else STOP_SERVICE_DELAY_MS
            val runnable = Runnable {
                pendingStopRunnable = null
                appContext.stopService(Intent(appContext, InferenceService::class.java))
            }
            pendingStopRunnable = runnable
            stopHandler.postDelayed(runnable, delayMs)
        }

        private fun cancelPendingStop() {
            pendingStopRunnable?.let { stopHandler.removeCallbacks(it) }
            pendingStopRunnable = null
        }

        private fun cancelPendingVisualUpdate() {
            pendingVisualRunnable?.let { stopHandler.removeCallbacks(it) }
            pendingVisualRunnable = null
        }

        private fun cancelPendingTerminalResync() {
            pendingTerminalResync?.let { stopHandler.removeCallbacks(it) }
            pendingTerminalResync = null
        }

        /** 清除通知栏条目并退出前台态（Service 实例仍可能短暂存活）。 */
        fun dismissNotification(context: Context) {
            cancelPendingVisualUpdate()
            cancelPendingTerminalResync()
            runningServiceRef?.get()?.stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundActive = false
            lastPostedElapsedMs = 0L
            lastStartForegroundElapsedMs = 0L
            lastFgsNotificationId = ON_DEVICE_NOTIFICATION_ID
            onDeviceTerminalHold = false
            cloudTerminalHold = false
            onDeviceState = InferenceLaneState()
            cloudState = InferenceLaneState()
            backgroundState = InferenceLaneState()
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancelLaneIfPosted(ON_DEVICE_NOTIFICATION_ID)
            nm?.cancelLaneIfPosted(CLOUD_NOTIFICATION_ID)
            nm?.cancelLaneIfPosted(BACKGROUND_NOTIFICATION_ID)
        }

        fun updateOnDevice(
            context: Context,
            message: String,
            indeterminateProgress: Boolean = false,
            progressMax: Int = 0,
            progressValue: Int = 0,
            taskType: String? = null,
            phase: String? = null,
            subjectTitle: String? = null,
            backend: String? = null,
        ) {
            onDeviceState = InferenceLaneState(
                message = message,
                indeterminateProgress = indeterminateProgress,
                progressMax = progressMax,
                progressValue = progressValue,
                taskType = taskType,
                phase = phase,
                subjectTitle = subjectTitle,
                backend = backend,
                visible = true,
            )
            if (!foregroundActive) return
            scheduleVisualUpdate(context.applicationContext)
        }

        fun updateCloud(
            context: Context,
            message: String,
            indeterminateProgress: Boolean = false,
            progressMax: Int = 0,
            progressValue: Int = 0,
            taskType: String? = null,
            phase: String? = null,
            subjectTitle: String? = null,
            backend: String? = null,
        ) {
            cloudState = InferenceLaneState(
                message = message,
                indeterminateProgress = indeterminateProgress,
                progressMax = progressMax,
                progressValue = progressValue,
                taskType = taskType,
                phase = phase,
                subjectTitle = subjectTitle,
                backend = backend,
                visible = true,
            )
            if (!foregroundActive) return
            scheduleVisualUpdate(context.applicationContext)
        }

        fun updateBackground(
            context: Context,
            message: String,
            indeterminateProgress: Boolean = false,
            progressMax: Int = 0,
            progressValue: Int = 0,
            taskType: String? = null,
            phase: String? = null,
            backend: String? = null,
        ) {
            backgroundState = InferenceLaneState(
                message = message,
                indeterminateProgress = indeterminateProgress,
                progressMax = progressMax,
                progressValue = progressValue,
                taskType = taskType,
                phase = phase,
                backend = backend,
                visible = true,
            )
            if (!foregroundActive) return
            scheduleVisualUpdate(context.applicationContext)
        }

        fun clearBackground(context: Context) {
            if (!backgroundState.visible) return
            backgroundState = InferenceLaneState()
            if (!foregroundActive) return
            scheduleVisualUpdate(context.applicationContext)
        }

        fun setupPhaseUpdateCallback(context: Context) {
            appContextRef = context.applicationContext
            InferenceExecutionGraph.runtime?.inferenceTaskCoordinator?.setPhaseUpdateCallback {
                syncForegroundLanes(context.applicationContext)
            }
        }

        /** 队列变更后：两条前台车道各自只展示本车道任务。 */
        fun syncForegroundLanes(context: Context) {
            val appContext = context.applicationContext
            val queue = InferenceExecutionGraph.runtime?.inferenceTaskCoordinator?.queueState?.value ?: return
            val onDevice = InferenceNotificationLanes.pickOnDevice(queue.runningTasks, queue.queuedTasks)
            val cloud = InferenceNotificationLanes.pickCloud(queue.runningTasks, queue.queuedTasks)
            if (onDevice != null) {
                onDeviceTerminalHold = false
                applyTask(appContext, onDevice, cloudLane = false)
            } else if (!onDeviceTerminalHold) {
                onDeviceState = InferenceLaneState()
            }
            if (cloud != null) {
                cloudTerminalHold = false
                applyTask(appContext, cloud, cloudLane = true)
            } else if (!cloudTerminalHold) {
                cloudState = InferenceLaneState()
            }
            if (!foregroundActive) return
            scheduleVisualUpdate(appContext)
        }

        /** 前台任务出队后：该车道无下一任务则展示终态，再短留后收掉本车道。 */
        fun onForegroundWorkFinished(
            backend: String,
            taskType: String,
            modelPipeline: String?,
            articleTitle: String?,
            outcome: ForegroundWorkOutcome,
            partialSuccess: Boolean,
        ) {
            val ctx = appContextRef ?: return
            val cloudLane = InferenceNotificationLanes.isCloudLane(backend)
            val stillRunning = InferenceExecutionGraph.runtime?.inferenceTaskCoordinator?.queueState?.value
                ?.runningTasks?.any { InferenceNotificationLanes.isCloudLane(it.backend) == cloudLane } == true
            if (stillRunning) {
                if (cloudLane) cloudTerminalHold = false else onDeviceTerminalHold = false
                syncForegroundLanes(ctx)
                return
            }
            val phase = InferenceNotificationLanes.terminalPhase(outcome, partialSuccess)
            val label = InferenceNotificationLanes.backendLabel(backend, modelPipeline)
            if (cloudLane) {
                cloudTerminalHold = true
                updateCloud(
                    context = ctx,
                    message = phase,
                    taskType = taskType,
                    phase = phase,
                    subjectTitle = articleTitle,
                    backend = label,
                )
            } else {
                onDeviceTerminalHold = true
                updateOnDevice(
                    context = ctx,
                    message = phase,
                    taskType = taskType,
                    phase = phase,
                    subjectTitle = articleTitle,
                    backend = label,
                )
            }
            scheduleTerminalResync(ctx)
        }

        private fun applyTask(context: Context, task: InferenceTaskState, cloudLane: Boolean) {
            val parsed = InferenceLiveUpdateNotification.parseProgress(task.phase)
            val label = InferenceNotificationLanes.backendLabel(task.backend, task.modelPipeline)
            val isCurrent = task.status == InferenceTaskState.TaskStatus.Running
            val phase = task.cardPhaseLine(isCurrent)
            if (cloudLane) {
                updateCloud(
                    context = context,
                    message = phase,
                    indeterminateProgress = parsed == null,
                    progressMax = parsed?.second ?: 0,
                    progressValue = parsed?.first ?: 0,
                    taskType = task.taskType,
                    phase = phase,
                    subjectTitle = task.articleTitle,
                    backend = label,
                )
            } else {
                updateOnDevice(
                    context = context,
                    message = phase,
                    indeterminateProgress = parsed == null,
                    progressMax = parsed?.second ?: 0,
                    progressValue = parsed?.first ?: 0,
                    taskType = task.taskType,
                    phase = phase,
                    subjectTitle = task.articleTitle,
                    backend = label,
                )
            }
        }

        private fun scheduleTerminalResync(context: Context) {
            cancelPendingTerminalResync()
            val appContext = context.applicationContext
            val runnable = Runnable {
                pendingTerminalResync = null
                onDeviceTerminalHold = false
                cloudTerminalHold = false
                syncForegroundLanes(appContext)
            }
            pendingTerminalResync = runnable
            stopHandler.postDelayed(runnable, InferenceNotificationLanes.TerminalHoldMs)
        }

        private fun scheduleVisualUpdate(context: Context) {
            val appContext = context.applicationContext
            val delayMs = InferenceLiveUpdateNotification.nextCoalesceDelayMs(
                nowElapsed = SystemClock.elapsedRealtime(),
                lastPostedElapsed = lastPostedElapsedMs,
                minIntervalMs = InferenceLiveUpdateNotification.VisualMinIntervalMs,
            )
            if (pendingVisualRunnable != null) return
            val runnable = Runnable {
                pendingVisualRunnable = null
                flushVisualUpdate(appContext)
            }
            pendingVisualRunnable = runnable
            stopHandler.postDelayed(runnable, delayMs)
        }

        private fun flushVisualUpdate(context: Context) {
            if (!foregroundActive) return
            lastPostedElapsedMs = SystemClock.elapsedRealtime()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val service = runningServiceRef?.get()

            if (onDeviceState.visible) {
                nm.notify(ON_DEVICE_NOTIFICATION_ID, InferenceLaneNotificationBuilder.build(context, onDeviceState))
                postedLaneIds.add(ON_DEVICE_NOTIFICATION_ID)
            }
            if (cloudState.visible) {
                nm.notify(CLOUD_NOTIFICATION_ID, InferenceLaneNotificationBuilder.build(context, cloudState))
                postedLaneIds.add(CLOUD_NOTIFICATION_ID)
            }
            if (backgroundState.visible) {
                nm.notify(BACKGROUND_NOTIFICATION_ID, InferenceLaneNotificationBuilder.build(context, backgroundState))
                postedLaneIds.add(BACKGROUND_NOTIFICATION_ID)
            }

            val fgsId = when {
                onDeviceState.visible -> ON_DEVICE_NOTIFICATION_ID
                cloudState.visible -> CLOUD_NOTIFICATION_ID
                backgroundState.visible -> BACKGROUND_NOTIFICATION_ID
                else -> lastFgsNotificationId
            }
            if (service != null) {
                val refreshFg = fgsId != lastFgsNotificationId ||
                    InferenceLiveUpdateNotification.shouldRefreshStartForeground(
                        nowElapsed = lastPostedElapsedMs,
                        lastFgElapsed = lastStartForegroundElapsedMs,
                        refreshMs = InferenceLiveUpdateNotification.StartForegroundRefreshMs,
                    )
                if (refreshFg) {
                    val state = pickVisibleInferenceLane(onDeviceState, cloudState, backgroundState)
                    if (state == null) {
                        dismissNotification(context)
                        return
                    }
                    service.startForeground(fgsId, InferenceLaneNotificationBuilder.build(context, state))
                    postedLaneIds.add(fgsId)
                    lastStartForegroundElapsedMs = lastPostedElapsedMs
                    lastFgsNotificationId = fgsId
                }
            }
            if (!onDeviceState.visible && fgsId != ON_DEVICE_NOTIFICATION_ID) {
                nm.cancelLaneIfPosted(ON_DEVICE_NOTIFICATION_ID)
            }
            if (!cloudState.visible && fgsId != CLOUD_NOTIFICATION_ID) {
                nm.cancelLaneIfPosted(CLOUD_NOTIFICATION_ID)
            }
            if (!backgroundState.visible && fgsId != BACKGROUND_NOTIFICATION_ID) {
                nm.cancelLaneIfPosted(BACKGROUND_NOTIFICATION_ID)
            }
        }

        /** 无论如何都调用 startForeground，失败时重试一次兜底（避免 ForegroundServiceDidNotStartInTimeException 闪退） */
        private fun safeStartForeground(service: Service) {
            val attachId = when {
                onDeviceState.visible -> ON_DEVICE_NOTIFICATION_ID
                cloudState.visible -> CLOUD_NOTIFICATION_ID
                backgroundState.visible -> BACKGROUND_NOTIFICATION_ID
                else -> ON_DEVICE_NOTIFICATION_ID
            }
            val attachState = when (attachId) {
                ON_DEVICE_NOTIFICATION_ID -> onDeviceState.takeIf { it.visible }
                CLOUD_NOTIFICATION_ID -> cloudState.takeIf { it.visible }
                else -> backgroundState.takeIf { it.visible }
            }
            if (attachState == null) {
                foregroundActive = false
                attachQuietForegroundThenStop(service, ON_DEVICE_NOTIFICATION_ID)
                return
            }
            var notification = try {
                InferenceLaneNotificationBuilder.build(service.applicationContext, attachState)
            } catch (_: Throwable) {
                null
            }
            if (notification == null) {
                try {
                    InferenceLaneNotificationBuilder.ensureChannel(service)
                    val fallback = NotificationCompat.Builder(service.applicationContext, InferenceLaneNotificationBuilder.CHANNEL_ID)
                        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                    InferenceLiveUpdateNotification.decorate(
                        builder = fallback,
                        context = service.applicationContext,
                        message = attachState.message,
                        indeterminateProgress = attachState.indeterminateProgress,
                        progressMax = attachState.progressMax,
                        progressValue = attachState.progressValue,
                        backendLabel = attachState.backend.orEmpty(),
                        taskType = attachState.taskType,
                        subjectTitle = attachState.subjectTitle,
                        phase = attachState.phase,
                    )
                    notification = fallback.build()
                } catch (_: Throwable) {}
            }
            if (notification != null) {
                service.startForeground(attachId, notification)
                postedLaneIds.add(attachId)
                foregroundActive = true
                lastPostedElapsedMs = SystemClock.elapsedRealtime()
                lastStartForegroundElapsedMs = lastPostedElapsedMs
                lastFgsNotificationId = attachId
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        cancelPendingStop()
        bindRunningService(this)
        // 先按队列写入车道，再 startForeground：云端/端云协同任务不得先挂 9001 端侧占位。
        syncForegroundLanes(applicationContext)
        safeStartForeground(this)
        com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock.acquire(applicationContext)
        syncForegroundLanes(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        syncForegroundLanes(applicationContext)
        safeStartForeground(this)
        com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock.acquire(applicationContext)
        syncForegroundLanes(applicationContext)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unbindRunningService(this)
        foregroundActive = false
        cancelPendingStop()
        cancelPendingVisualUpdate()
        cancelPendingTerminalResync()
        lastPostedElapsedMs = 0L
        lastStartForegroundElapsedMs = 0L
        lastFgsNotificationId = ON_DEVICE_NOTIFICATION_ID
        super.onDestroy()
        stopForeground(STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancelLaneIfPosted(ON_DEVICE_NOTIFICATION_ID)
        nm?.cancelLaneIfPosted(CLOUD_NOTIFICATION_ID)
        nm?.cancelLaneIfPosted(BACKGROUND_NOTIFICATION_ID)
    }
}
