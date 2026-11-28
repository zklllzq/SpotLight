package com.xmankevin.lightspot.service

import android.app.Service
import android.util.Log

/** 前台通知只挂在真有内容的车道上；三条都不可见时返回 null，不再补「推理任务进行中」占位。 */
internal fun pickVisibleInferenceLane(
    onDevice: InferenceLaneState,
    cloud: InferenceLaneState,
    background: InferenceLaneState,
): InferenceLaneState? = when {
    onDevice.visible -> onDevice
    cloud.visible -> cloud
    background.visible -> background
    else -> null
}

/**
 * Service 起来时任务已经结束（启动与队列清空赛跑）：系统要求 startForegroundService 后必须 startForeground，
 * 否则闪退。这里用应用名挂一下立刻移除并停掉自己，标题不写「推理任务」，也不留通知。
 */
internal fun attachQuietForegroundThenStop(service: Service, notificationId: Int) {
    val appLabel = service.applicationInfo.loadLabel(service.packageManager).toString()
    val quiet = runCatching {
        InferenceLaneNotificationBuilder.build(
            service.applicationContext,
            InferenceLaneState(message = "", taskType = appLabel),
        )
    }.getOrNull() ?: return
    Log.i("InferenceService", "no visible lane on attach; quiet startForeground then stop")
    service.startForeground(notificationId, quiet)
    service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
    service.stopSelf()
}
