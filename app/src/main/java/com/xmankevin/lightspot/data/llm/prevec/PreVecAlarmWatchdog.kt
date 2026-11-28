package com.xmankevin.lightspot.data.llm.prevec

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.atomic.AtomicReference

/**
 * Doze 下协程心跳可能冻结；用 [AlarmManager.OnAlarmListener] 在 stall 阈值触发预向量化看门狗恢复。
 * API 33 以下或精确闹钟被拒绝时由 [PreVecScheduler] 协程路径兜底。
 */
object PreVecAlarmWatchdog {

    private const val TAG = "PreVecAlarm"
    private const val ALARM_TAG = "lightspot_prevec_watchdog"
    /** [AlarmManager.setExactAndAllowWhileIdle] Executor 重载仅在 API 37+ 存在。 */
    private const val EXECUTOR_ALARM_API_LEVEL = 37

    private val onFireRef = AtomicReference<(() -> Unit)?>(null)
    private val scheduledPhaseRef = AtomicReference<String?>(null)
    private var activeListener: AlarmManager.OnAlarmListener? = null

    fun scheduleWatchdog(
        context: Context,
        phase: String,
        delayMs: Long,
        onFire: () -> Unit,
    ) {
        cancelWatchdog(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(AlarmManager::class.java) ?: return
        onFireRef.set(onFire)
        scheduledPhaseRef.set(phase)
        val listener = AlarmManager.OnAlarmListener {
            val fire = onFireRef.getAndSet(null)
            scheduledPhaseRef.set(null)
            activeListener = null
            fire?.invoke()
        }
        activeListener = listener
        val triggerAt = System.currentTimeMillis() + delayMs.coerceAtLeast(1_000L)
        try {
            if (Build.VERSION.SDK_INT >= EXECUTOR_ALARM_API_LEVEL) {
                // API 37+：compileSdk 仅暴露 Executor 重载。
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    ALARM_TAG,
                    appCtx.mainExecutor,
                    listener,
                )
            } else {
                // API 33–36：Executor 重载不存在；反射调用 Handler 重载。
                setExactAlarmWithHandler(am, triggerAt, listener)
            }
            Log.d(TAG, "scheduled phase=$phase delayMs=$delayMs triggerAt=$triggerAt")
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm denied, coroutine fallback: ${e.message}")
            onFireRef.set(null)
            scheduledPhaseRef.set(null)
            activeListener = null
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "OnAlarmListener alarm API unavailable, coroutine fallback: ${e.message}")
            onFireRef.set(null)
            scheduledPhaseRef.set(null)
            activeListener = null
        } catch (e: NoSuchMethodError) {
            Log.w(TAG, "OnAlarmListener alarm API unavailable, coroutine fallback: ${e.message}")
            onFireRef.set(null)
            scheduledPhaseRef.set(null)
            activeListener = null
        }
    }

    /** API 33–36：Handler 重载在 compileSdk 37 桩中已移除，须反射调用。 */
    private fun setExactAlarmWithHandler(
        am: AlarmManager,
        triggerAt: Long,
        listener: AlarmManager.OnAlarmListener,
    ) {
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

    fun cancelWatchdog(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        onFireRef.set(null)
        scheduledPhaseRef.set(null)
        val am = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        activeListener?.let { listener ->
            runCatching { am.cancel(listener) }
        }
        activeListener = null
    }

    internal fun scheduledPhaseForTests(): String? = scheduledPhaseRef.get()
}
