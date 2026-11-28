package com.xmankevin.lightspot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.xmankevin.lightspot.MainActivity

/** 单条推理通知车道（端侧 / 云侧 / 后台）的展示状态。 */
internal data class InferenceLaneState(
    val message: String = "端侧模型推理中⋯",
    val indeterminateProgress: Boolean = false,
    val progressMax: Int = 0,
    val progressValue: Int = 0,
    val taskType: String? = null,
    val phase: String? = null,
    val subjectTitle: String? = null,
    val backend: String? = null,
    val visible: Boolean = false,
)

/**
 * 推理前台通知的构建：channel 幂等创建、点击回主界面的 [PendingIntent] 缓存、
 * [InferenceLaneState] → [Notification]（经 [InferenceLiveUpdateNotification.decorate] 装饰）。
 */
internal object InferenceLaneNotificationBuilder {
    const val CHANNEL_ID = "on_device_inference"

    @Volatile
    private var channelReady = false
    @Volatile
    private var cachedContentIntent: PendingIntent? = null

    fun build(context: Context, state: InferenceLaneState): Notification {
        ensureChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentIntent(contentIntent(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        InferenceLiveUpdateNotification.decorate(
            builder = builder,
            context = context,
            message = state.message,
            indeterminateProgress = state.indeterminateProgress,
            progressMax = state.progressMax,
            progressValue = state.progressValue,
            backendLabel = state.backend.orEmpty(),
            taskType = state.taskType,
            subjectTitle = state.subjectTitle,
            phase = state.phase,
        )
        return builder.build()
    }

    private fun contentIntent(context: Context): PendingIntent {
        cachedContentIntent?.let { return it }
        val intent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        cachedContentIntent = intent
        return intent
    }

    fun ensureChannel(context: Context) {
        if (channelReady) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = nm.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val ch = NotificationChannel(
                        CHANNEL_ID,
                        "端侧模型推理",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = "端侧大模型推理（Android 16+ 可提升为状态栏 Live Update）"
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(ch)
                }
                channelReady = true
            } catch (_: Throwable) {
                // 避免因 channel 创建失败导致无法调用 startForeground 而闪退
            }
        } else {
            channelReady = true
        }
    }
}
