package com.xmankevin.lightspot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.xmankevin.lightspot.MainActivity
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.prefs.ConfigImportStage
import java.lang.ref.WeakReference

/**
 * 超大配置包导入前台 Service：降低切后台或息屏时被系统回收的概率。
 * 与 [InferenceService] 类似，仅展示进度通知，无操作按钮。
 */
class ConfigImportForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "config_import"
        private const val NOTIFICATION_ID = 9004
        private const val STOP_SERVICE_DELAY_MS = 800L
        /** 达到该大小（或无法获知大小时）启用前台保活。 */
        const val LARGE_IMPORT_MIN_BYTES = 3L * 1024 * 1024

        @Volatile
        private var foregroundActive = false

        private val stopHandler = Handler(Looper.getMainLooper())
        private var pendingStopRunnable: Runnable? = null

        private data class ProgressState(
            val stage: ConfigImportStage = ConfigImportStage.PARSE,
            val percent: Int = 0,
        )

        @Volatile
        private var lastProgressState = ProgressState()

        private var runningServiceRef: WeakReference<ConfigImportForegroundService>? = null

        /** 无法读取大小或 ≥ [LARGE_IMPORT_MIN_BYTES] 时启用前台保活。 */
        fun shouldUseForegroundGuard(context: Context, uri: Uri): Boolean {
            val length = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull() ?: -1L
            return length < 0 || length >= LARGE_IMPORT_MIN_BYTES
        }

        fun start(context: Context) {
            cancelPendingStop()
            lastProgressState = ProgressState(ConfigImportStage.DECOMPRESS, 0)
            val intent = Intent(context, ConfigImportForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            cancelPendingStop()
            dismissNotification(context)
            context.stopService(Intent(context, ConfigImportForegroundService::class.java))
        }

        fun stopWhenIdle(context: Context) {
            cancelPendingStop()
            dismissNotification(context)
            val appContext = context.applicationContext
            val delayMs = if (foregroundActive) 0L else STOP_SERVICE_DELAY_MS
            val runnable = Runnable {
                pendingStopRunnable = null
                appContext.stopService(Intent(appContext, ConfigImportForegroundService::class.java))
            }
            pendingStopRunnable = runnable
            stopHandler.postDelayed(runnable, delayMs)
        }

        private fun cancelPendingStop() {
            pendingStopRunnable?.let { stopHandler.removeCallbacks(it) }
            pendingStopRunnable = null
        }

        fun dismissNotification(context: Context) {
            runningServiceRef?.get()?.stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundActive = false
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }

        fun updateProgress(context: Context, stage: ConfigImportStage, percent: Int) {
            lastProgressState = ProgressState(stage, percent.coerceIn(0, 100))
            if (!foregroundActive) return
            postProgressNotification(context.applicationContext, lastProgressState)
        }

        private fun postProgressNotification(context: Context, state: ProgressState) {
            val notification = buildNotification(context, state)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(NOTIFICATION_ID, notification)
            runningServiceRef?.get()?.startForeground(NOTIFICATION_ID, notification)
        }

        private fun buildNotification(context: Context, state: ProgressState): Notification {
            ensureChannel(context)
            val percent = state.percent.coerceIn(0, 100)
            val contentText = "${state.stage.label}（$percent%）"
            val contentIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("正在导入个人配置")
                .setContentText(contentText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentIntent)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setProgress(100, percent, false)
                .build()
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                    val existing = nm.getNotificationChannel(CHANNEL_ID)
                    if (existing != null && existing.importance < NotificationManager.IMPORTANCE_DEFAULT) {
                        nm.deleteNotificationChannel(CHANNEL_ID)
                    }
                    if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                        val ch = NotificationChannel(
                            CHANNEL_ID,
                            "个人配置导入",
                            NotificationManager.IMPORTANCE_DEFAULT,
                        ).apply {
                            description = "超大配置包导入进度"
                            setShowBadge(false)
                        }
                        nm.createNotificationChannel(ch)
                    }
                } catch (_: Throwable) {
                    // channel 创建失败时不阻塞 startForeground
                }
            }
        }

        private fun safeStartForeground(service: Service) {
            val notification = try {
                buildNotification(service.applicationContext, lastProgressState)
            } catch (_: Throwable) {
                null
            }
            if (notification != null) {
                service.startForeground(NOTIFICATION_ID, notification)
                foregroundActive = true
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        cancelPendingStop()
        runningServiceRef = WeakReference(this)
        safeStartForeground(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        safeStartForeground(this)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (runningServiceRef?.get() === this) {
            runningServiceRef = null
        }
        foregroundActive = false
        cancelPendingStop()
        super.onDestroy()
        stopForeground(STOP_FOREGROUND_REMOVE)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
    }
}
