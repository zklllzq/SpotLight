package com.xmankevin.lightspot.data.llm.orchestration
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.llm.prevec.PreVecScreenOffKeepAwake

/**
 * 监听屏幕亮灭与锁屏状态，供预向量化闸门推导屏幕是否可交互。
 * 注册于 [com.xmankevin.lightspot.LightSpotApp.onCreate]（进程容器 init 之后）。
 */
object ScreenStateMonitor {
    private const val TAG = "LightSpot/VectorPrecompute"

    @Volatile
    private var registered = false

    @Volatile
    private var lastPublishedScreenInteractive: Boolean? = null

    fun register(context: Context) {
        if (registered) return
        registered = true
        val appContext = context.applicationContext
        publishScreenInteractive(appContext, force = true)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                publishScreenInteractive(appContext, force = true)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_USER_UNLOCKED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            screenStateSystemBroadcastExportFlag(),
        )
    }

    /**
     * @param force true：Activity onResume 补刷，暂停态须再次停 encode；
     * false：主循环实查，仅在亮屏/锁屏值变化时重算（避免每轮误停后台 encode）。
     */
    fun refresh(context: Context, force: Boolean = true) {
        publishScreenInteractive(context.applicationContext, force = force)
    }

    private fun queryScreenInteractive(context: Context): Triple<Boolean, Boolean, Boolean> {
        val pm = context.getSystemService(PowerManager::class.java)
        val km = context.getSystemService(KeyguardManager::class.java)
        val powerInteractive = pm?.isInteractive != false
        val keyguardLocked = km?.isKeyguardLocked == true
        val screenInteractive = powerInteractive && !keyguardLocked
        return Triple(screenInteractive, powerInteractive, keyguardLocked)
    }

    private fun publishScreenInteractive(context: Context, force: Boolean) {
        val (screenInteractive, powerInteractive, keyguardLocked) = queryScreenInteractive(context)
        if (lastPublishedScreenInteractive != screenInteractive) {
            Log.i(
                TAG,
                "screenInteractive=$screenInteractive powerInteractive=$powerInteractive keyguardLocked=$keyguardLocked",
            )
            lastPublishedScreenInteractive = screenInteractive
        }
        PreVecRunModeGate.applyScreenInteractive(
            screenInteractive = screenInteractive,
            force = force,
        )
        PreVecScreenOffKeepAwake.sync(context)
    }
}

/**
 * SCREEN_ON/OFF、USER_PRESENT/UNLOCKED 是系统广播。
 * targetSdk 34+ 动态注册须 [ContextCompat.RECEIVER_EXPORTED]，否则 ColorOS 会丢息屏/亮屏，
 * 预向量化卡在前台暂停态、来不及拉保活就被 Hans 冻住。
 */
internal fun screenStateSystemBroadcastExportFlag(): Int = ContextCompat.RECEIVER_EXPORTED
