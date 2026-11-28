package com.xmankevin.lightspot.util.perf
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PerformanceHintManager
import android.os.SystemClock
import android.util.Log
import android.view.Window
import java.lang.reflect.Modifier

import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
/**
 * 导航与复杂 UI 切换时的性能增强。
 *
 * - **Android 12+**：[PerformanceHintManager] 会话 + [Window.setSustainedPerformanceMode]
 * - **高通 SoC（含多数 OPPO/OnePlus/realme 机型）**：反射 [android.util.BoostFramework] `perfLockAcquire`，
 *   拉高大核频率与调度优先级；资讯正文进入时使用 **扩展 hint 列表**（多集群 max + sched boost）。
 * - **ColorOS / realme UI（OPLUS）**：反射 OEM **Jank / 滑动场景** 管理器上的 `slideSceneBegin` / `slideSceneEnd`，
 *   scene id 与系统日志中常见的 `1000` 对齐，减少 `IJankManager slideSceneEnd unknown scene` 类失配、让转场获得更高 UI 优先级。
 *
 * 进入资讯正文请使用 [onNavigationStart] 且 **`articleContentTransition = true`**（由 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator.openArticle] 统一调用）；
 * 若在超时前正文已就绪，[onNavigationEnd] 会取消自动收尾并释放资源。
 */
object NavigationPerfBooster {
    private const val TAG = "NavigationPerfBooster"
    /** 与 ColorOS logcat 中 `slideSceneEnd unknown scene 1000` 等条目常见编号对齐 */
    private const val OPLUS_SCENE_ARTICLE_CONTENT = 1000

    private const val targetDurationNs = 16_666_666L // 60fps
    /** 非正文 [onNavigationStart] 的默认安全超时（ms），防 sustained boost 悬挂；与典型非正文转场窗口量级一致。 */
    private const val DEFAULT_NON_ARTICLE_TIMEOUT_MS = 1200
    private var session: PerformanceHintManager.Session? = null
    private var window: Window? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var boostAutoEndRunnable: Runnable? = null
    private var oplusArticleJankSceneActive = false
    /** [onNavigationStart] 且 `articleContentTransition == true` 时的 [SystemClock.uptimeMillis]，供 UI 对齐转场结束后再 [onNavigationEnd]。 */
    private var lastArticleNavigationStartUptimeMs: Long = 0L

    fun init(context: Context, window: Window) {
        this.window = window
        // 厂商反射不挡品牌启动页首帧。首帧画完再初始化，导航时才用。
        val decor = window.decorView
        decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (decor.viewTreeObserver.isAlive) {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                }
                decor.post {
                    OplusBoostHelper.init()
                    OplusJankSceneBoost.init()
                }
                return true
            }
        })
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            val mgr = context.getSystemService(PerformanceHintManager::class.java) ?: return
            session = mgr.createHintSession(
                intArrayOf(android.os.Process.myTid()),
                targetDurationNs,
            )
            if (Build.VERSION.SDK_INT >= 35) {
                session?.setPreferPowerEfficiency(false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to create PerformanceHintSession", e)
        }
    }

    /**
     * @param boostDurationMs 高通 perfLock 持续时间；资讯正文建议 ≥ 2000。
     * @param articleContentTransition 为 true 时：扩展高通 hint、触发 ColorOS slideSceneBegin，并在此时间后自动 [onNavigationEnd]（若尚未调用）。
     *
     * 非正文路径也加默认安全超时 [onNavigationEnd]（[DEFAULT_NON_ARTICLE_TIMEOUT_MS]），防 [Window.setSustainedPerformanceMode] 悬挂。
     * 显式 [onNavigationEnd] 可取消该超时。
     */
    @JvmOverloads
    fun onNavigationStart(boostDurationMs: Int = 800, articleContentTransition: Boolean = false) {
        boostAutoEndRunnable?.let { mainHandler.removeCallbacks(it) }
        boostAutoEndRunnable = null

        // 关闭文章时先起的非正文 boost：若正文 jank scene 仍活跃，先配对 End，避免 OEM 侧 scene 状态悬挂
        if (!articleContentTransition && oplusArticleJankSceneActive) {
            OplusJankSceneBoost.slideSceneEnd(OPLUS_SCENE_ARTICLE_CONTENT)
            oplusArticleJankSceneActive = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            session?.reportActualWorkDuration(targetDurationNs * 4)
        }
        window?.setSustainedPerformanceMode(true)
        PowerThermalTelemetry.updateSustainedBoost(true)
        if (OplusBoostHelper.isAvailable) {
            OplusBoostHelper.boostForNavigation(boostDurationMs, extendedHints = articleContentTransition)
        }
        if (articleContentTransition) {
            lastArticleNavigationStartUptimeMs = SystemClock.uptimeMillis()
            OplusJankSceneBoost.slideSceneBegin(OPLUS_SCENE_ARTICLE_CONTENT)
            oplusArticleJankSceneActive = true
            val safeMs = boostDurationMs.toLong().coerceIn(600L, 8000L)
            scheduleAutoEnd(safeMs)
        } else {
            // 非正文路径：默认安全超时 End，防 sustained boost 悬挂；显式 onNavigationEnd 可取消
            val safeMs = boostDurationMs.toLong().coerceIn(DEFAULT_NON_ARTICLE_TIMEOUT_MS.toLong(), 1500L)
            scheduleAutoEnd(safeMs)
        }
    }

    private fun scheduleAutoEnd(delayMs: Long) {
        val r = Runnable { onNavigationEnd() }
        boostAutoEndRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    /**
     * 自最近一次资讯正文 [onNavigationStart]（`articleContentTransition == true`）起经过的毫秒数。
     * 用于在正文首帧就绪后仍等到外层 [com.xmankevin.lightspot.ui.navigation.NavTransitions] 滑入结束再 [onNavigationEnd]，避免轻量正文提前挂载时约 50ms 就结束 OEM 滑动场景与 sustained mode，与 300ms 转场末段重叠导致掉帧。
     */
    fun msSinceArticleNavigationStart(): Long {
        val start = lastArticleNavigationStartUptimeMs
        if (start == 0L) return 0L
        return (SystemClock.uptimeMillis() - start).coerceAtLeast(0L)
    }

    fun onNavigationEnd() {
        boostAutoEndRunnable?.let { mainHandler.removeCallbacks(it) }
        boostAutoEndRunnable = null
        if (oplusArticleJankSceneActive) {
            OplusJankSceneBoost.slideSceneEnd(OPLUS_SCENE_ARTICLE_CONTENT)
            oplusArticleJankSceneActive = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            session?.reportActualWorkDuration(targetDurationNs / 2)
        }
        if (Build.VERSION.SDK_INT >= 35) {
            session?.setPreferPowerEfficiency(true)
        }
        window?.setSustainedPerformanceMode(false)
        PowerThermalTelemetry.updateSustainedBoost(false)
    }
}

/**
 * 高通 Performance 锁（ROM 提供 `android.util.BoostFramework`）。OPPO/一加/realme 等高通平台通常可用。
 */
object OplusBoostHelper {
    private var boostClass: Class<*>? = null
    private var boostInstance: Any? = null
    private var perfLockAcquire: java.lang.reflect.Method? = null
    private var perfLockRelease: java.lang.reflect.Method? = null

    private val hintsNavigation: IntArray = intArrayOf(
        0x40C00000, 0xFFF, // MPCTLV3_MAX_FREQ_CLUSTER_BIG_CORE_0
        0x40800000, 1, // MPCTLV3_SCHED_BOOST
    )

    /** 资讯页进入：额外请求第二组大核/性能簇 max（SoC 不支持时 HAL 通常忽略未知 pair） */
    private val hintsArticleExtended: IntArray = intArrayOf(
        0x40C00000, 0xFFF,
        0x40C04000, 0xFFF,
        0x40800000, 1,
    )

    @SuppressLint("PrivateApi")
    fun init() {
        try {
            boostClass = Class.forName("android.util.BoostFramework")
            boostInstance = boostClass?.getDeclaredConstructor()?.newInstance()
            perfLockAcquire = boostClass?.getMethod(
                "perfLockAcquire",
                Int::class.javaPrimitiveType,
                IntArray::class.java,
            )
            perfLockRelease = boostClass?.getMethod(
                "perfLockReleaseHandler",
                Int::class.javaPrimitiveType,
            )
        } catch (_: Exception) {
            // 非高通或未集成 BoostFramework
        }
    }

    @JvmOverloads
    fun boostForNavigation(durationMs: Int = 500, extendedHints: Boolean = false) {
        try {
            val hints = if (extendedHints) hintsArticleExtended else hintsNavigation
            perfLockAcquire?.invoke(boostInstance, durationMs, hints)
        } catch (_: Exception) { }
    }

    fun releaseBoost() {
        try {
            perfLockRelease?.invoke(boostInstance, 0)
        } catch (_: Exception) { }
    }

    val isAvailable: Boolean get() = boostInstance != null
}

/**
 * ColorOS / OPLUS 滑动与掉帧治理：通过 `slideSceneBegin` 声明应用内「内容转场」场景，与系统 IJankManager 统计对齐。
 */
@SuppressLint("PrivateApi")
object OplusJankSceneBoost {
    private const val TAG = "OplusJankSceneBoost"

    private var slideSceneBegin: java.lang.reflect.Method? = null
    private var slideSceneEnd: java.lang.reflect.Method? = null
    private var receiver: Any? = null

    fun init() {
        val classNames = listOf(
            "com.oplus.jank.OplusJankManager",
            "com.oplus.animation.OplusJankManager",
            "android.view.OplusJankManager",
        )
        for (cn in classNames) {
            try {
                val c = Class.forName(cn)
                val getInstance = c.methods.firstOrNull { m ->
                    Modifier.isStatic(m.modifiers) && m.name == "getInstance" && m.parameterCount == 0
                }
                if (getInstance != null) {
                    val inst = getInstance.invoke(null) ?: continue
                    val begin = c.methods.firstOrNull { it.name == "slideSceneBegin" }
                    val end = c.methods.firstOrNull { it.name == "slideSceneEnd" }
                    if (begin != null && end != null) {
                        begin.isAccessible = true
                        end.isAccessible = true
                        slideSceneBegin = begin
                        slideSceneEnd = end
                        receiver = inst
                        Log.i(TAG, "Bound slide scene: $cn")
                        return
                    }
                }
            } catch (_: Throwable) { }
        }
    }

    fun slideSceneBegin(sceneId: Int) {
        invokeSlide(slideSceneBegin, sceneId)
    }

    fun slideSceneEnd(sceneId: Int) {
        invokeSlide(slideSceneEnd, sceneId)
    }

    private fun invokeSlide(m: java.lang.reflect.Method?, sceneId: Int) {
        if (m == null) return
        try {
            val target = receiver
            when (m.parameterTypes.size) {
                0 -> m.invoke(target)
                1 -> {
                    val p = m.parameterTypes[0]
                    when (p) {
                        Int::class.javaPrimitiveType, Int::class.javaObjectType -> m.invoke(target, sceneId)
                        else -> m.invoke(target, sceneId)
                    }
                }
                2 -> {
                    if (m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                        m.parameterTypes[1] == Int::class.javaPrimitiveType
                    ) {
                        m.invoke(target, sceneId, 0)
                    }
                }
                else -> { }
            }
        } catch (_: Throwable) {
            if (Log.isLoggable(TAG, Log.VERBOSE)) {
                Log.v(TAG, "invokeSlide skipped for ${m.name}")
            }
        }
    }
}
