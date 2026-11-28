package com.xmankevin.lightspot.data.llm.prevec

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.xmankevin.lightspot.LightSpotApp
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationWakeLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 息屏后 ColorOS 约 20s 会 ForceRelease [PreVectorizationWakeLock]，协程 delay 与 OpenCL 一起冻住。
 * 本对象只用精确闹钟续锁 + 轻推 1px 浮层，**不** cancel 批、不改档位、不拆浮层。
 */
object PreVecScreenOffKeepAwake {
    private const val TAG = "PreVecScreenOffAwake"
    private const val ALARM_TAG = "lightspot_prevec_screenoff_poke"
    const val POKE_INTERVAL_MS = 8_000L
    private const val EXECUTOR_ALARM_API_LEVEL = 37

    private val poking = AtomicBoolean(false)
    private var activeListener: AlarmManager.OnAlarmListener? = null

    fun sync(context: Context) {
        val appCtx = context.applicationContext
        val powerInteractive = appCtx.getSystemService(PowerManager::class.java)?.isInteractive != false
        val needKeepAwake = !powerInteractive && keepAliveActive()
        if (needKeepAwake) {
            start(appCtx)
        } else {
            stop(appCtx)
        }
    }

    private fun keepAliveActive(): Boolean {
        val runtime = PreVecGraph.runtime ?: return false
        val notifier = PreVecGraph.notifier ?: return false
        if (!runtime.isOnDeviceTaskQueueInitialized()) return false
        return notifier.shouldHoldKeepAliveOverlayNow()
    }

    private fun start(context: Context) {
        if (poking.compareAndSet(false, true)) {
            Log.i(TAG, "start screen-off keep-awake poke every ${POKE_INTERVAL_MS}ms")
        }
        pokeAndReschedule(context)
    }

    fun stop(context: Context) {
        if (!poking.getAndSet(false) && activeListener == null) return
        cancelAlarm(context)
        Log.d(TAG, "stop screen-off keep-awake poke")
    }

    private fun pokeAndReschedule(context: Context) {
        if (!poking.get() || !keepAliveActive()) {
            stop(context)
            return
        }
        PreVectorizationWakeLock.refresh(context)
        (context.applicationContext as? LightSpotApp)?.nudgeKeepAliveOverlay()
        scheduleNext(context)
    }

    private fun scheduleNext(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        cancelAlarm(context)
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val listener = AlarmManager.OnAlarmListener {
            activeListener = null
            pokeAndReschedule(appCtx)
        }
        activeListener = listener
        val triggerAt = System.currentTimeMillis() + POKE_INTERVAL_MS
        try {
            if (Build.VERSION.SDK_INT >= EXECUTOR_ALARM_API_LEVEL) {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    ALARM_TAG,
                    appCtx.mainExecutor,
                    listener,
                )
            } else {
                AlarmManager::class.java.getMethod(
                    "setExactAndAllowWhileIdle",
                    Int::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType,
                    String::class.java,
                    AlarmManager.OnAlarmListener::class.java,
                    Handler::class.java,
                ).invoke(
                    am,
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    ALARM_TAG,
                    listener,
                    Handler(Looper.getMainLooper()),
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm denied: ${e.message}")
            poking.set(false)
            activeListener = null
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "alarm API unavailable: ${e.message}")
            poking.set(false)
            activeListener = null
        } catch (e: NoSuchMethodError) {
            Log.w(TAG, "alarm API unavailable: ${e.message}")
            poking.set(false)
            activeListener = null
        }
    }

    private fun cancelAlarm(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val am = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        activeListener?.let { runCatching { am.cancel(it) } }
        activeListener = null
    }
}
