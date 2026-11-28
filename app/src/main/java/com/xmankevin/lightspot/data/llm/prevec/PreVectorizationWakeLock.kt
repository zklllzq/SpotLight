package com.xmankevin.lightspot.data.llm.prevec
import android.content.Context
import android.os.PowerManager
import android.util.Log

/**
 * 后台预向量化 Running 时持有 PARTIAL_WAKE_LOCK，与 [com.xmankevin.lightspot.service.InferenceService]
 * 前台通知叠加，不替代。
 *
 * ColorOS [OplusProxyWakeLock] 会把普通 PARTIAL_WAKE_LOCK 丢进 ForceRelease 列表：
 * Java [PowerManager.WakeLock.isHeld] 仍可能为 true，但内核锁已被摘掉，[acquire] 早退即假持锁。
 * 息屏续跑必须 [refresh]（先拿到新锁再放旧锁），禁止先 release 再 acquire 留下空窗。
 */
object PreVectorizationWakeLock {
    private const val TAG = "LightSpot:PreVectorization"
    private const val LOG_TAG = "LightSpot/VectorPrecompute"
    private const val MAX_HOLD_MS = 4 * 60 * 60 * 1000L

    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquire(context: Context) {
        if (wakeLock?.isHeld == true) return
        refresh(context)
    }

    /**
     * 无缝换新锁：ColorOS 强制释放后 Java 侧仍可能 [isHeld]=true，必须重建。
     * 先 acquire 新锁再 release 旧锁，避免 encode 中出现无锁空窗。
     */
    @Synchronized
    fun refresh(context: Context) {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return
        val next = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG).apply {
            setReferenceCounted(false)
            acquire(MAX_HOLD_MS)
        }
        val prev = wakeLock
        wakeLock = next
        if (prev != null && prev !== next) {
            runCatching { if (prev.isHeld) prev.release() }
        }
        Log.d(LOG_TAG, "wakeLock refreshed held=${next.isHeld}")
    }

    @Synchronized
    fun release() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }
}
