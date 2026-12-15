package com.xmankevin.lightspot

import android.app.Application
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.video.VideoFrameDecoder
import coil3.svg.SvgDecoder
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.network.CoilWafNetworkInterceptor
import com.xmankevin.lightspot.data.llm.orchestration.ScreenStateMonitor
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate
import com.xmankevin.lightspot.data.article.autocache.ArticleAutoCacheRuntimeScheduler
import com.xmankevin.lightspot.data.prefs.ImageCacheMemory
import com.xmankevin.lightspot.native.SystemTtsVoiceCatalog
import com.xmankevin.lightspot.util.cleanup.CacheCleaner
import com.xmankevin.lightspot.util.platform.OverlayInstallMaintenance
import com.xmankevin.lightspot.util.power.PowerThermalTelemetry
import com.xmankevin.lightspot.native.ReleaseMinifyIntegrityProbe
import com.xmankevin.lightspot.util.video.AppEmbeddedVideoBackgroundPause
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LightSpotApp : Application(), SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 后台保活：1 像素近黑硬件 overlay。推理任务或预向量化待处理时进入后台添加，用户真正回应用时移除。 */
    private var keepAliveOverlayView: View? = null

    override fun onCreate() {
        super.onCreate()
        // 隔离进程（PDF 沙箱服务等）无文件权限、不得注册广播；应用级初始化会让其启动即崩，服务永不连上。
        if (android.os.Process.isIsolated()) return
        ReleaseMinifyIntegrityProbe.run()
        com.xmankevin.lightspot.cli.installUnifiedObserveHookStore(debug = BuildConfig.DEBUG)
        com.xmankevin.lightspot.ui.installUnifiedHostHookStore()
        AppContainer.init(this)
        startDebugCommandChannel()
        AppContainer.requestMigrationThenDeferredRuntime()
        AppEmbeddedVideoBackgroundPause.install(this)
        logRecentMemoryLimiterExitsIfAny()
        ScreenStateMonitor.register(this)
        PreVecRunModeGate.syncAppForegroundFromProcessLifecycle()
        // D1：应用从后台恢复到前台时检测推理任务是否卡死；预向量化闸门以进程级前后台为准（比 Activity onStop 更可靠）。
        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    val overlayArmed = keepAliveOverlayView != null ||
                        PreVecRunModeGate.keepAliveOverlayShowing.value
                    if (overlayArmed) {
                        // addView 过程中 view 可能还没赋值；门控旗标先立，不得当成用户回应用。
                        PreVecRunModeGate.setKeepAliveOverlayShowing(true)
                        PreVecRunModeGate.setAppForeground(false)
                    } else {
                        PreVecRunModeGate.setAppForeground(true)
                        removeKeepAliveOverlay()
                        AppContainer.setLowMemoryPressure(false)
                        appScope.launch {
                            AppContainer.startupGate.awaitReady()
                            AppContainer.onAppResumed()
                            ArticleAutoCacheRuntimeScheduler.onAppForeground(this@LightSpotApp)
                            PowerThermalTelemetry.init(this@LightSpotApp)
                            PowerThermalTelemetry.start()
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().prepareBackgroundKeepAlive()
                    appScope.launch {
                        AppContainer.startupGate.awaitReady()
                        ArticleAutoCacheRuntimeScheduler.onAppBackground(this@LightSpotApp)
                        PowerThermalTelemetry.stop()
                    }
                }
                else -> {}
            }
        })
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    AppContainer.setLowMemoryPressure(true)
                    AppContainer.translationNotify.setTranslationLowMemoryFallback()
                    // 释放图片内存镜像，为端侧模型加载腾出空间，降低 OOM/闪退
                    ImageCacheMemory.clearMemoryMirror()
                }
            }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            override fun onLowMemory() {}
        })
        ImageCacheMemory.init(AppContainer.imageCacheDataStore)
        // A4：覆盖安装后冷启动一次性「强制裁剪」（保留天数与常规相同，只是立即跑）；否则走常规 800ms 延迟裁剪。
        // 二选一只跑一次 cleaner，避免「强制」与「常规」同一次冷启动叠跑两遍。
        val forcedPrune = OverlayInstallMaintenance.consumePendingForcedPrune(this)
        appScope.launch(Dispatchers.Main.immediate) {
            AppContainer.startupGate.awaitReady()
            if (!forcedPrune) delay(800)
            appScope.launch(Dispatchers.Default) {
                if (forcedPrune) {
                    CacheCleaner.cleanOldCache(this@LightSpotApp, CacheCleaner.FORCED_PRUNE_MAX_AGE_DAYS)
                } else {
                    CacheCleaner.cleanOldCache(this@LightSpotApp)
                }
            }
        }
        if (BuildConfig.DEBUG) {
            appScope.launch(Dispatchers.IO) {
                AppContainer.startupGate.awaitReady()
                runSystemTtsVoiceSurveyForDebug()
            }
        }
        appScope.launch {
            AppContainer.startupGate.awaitReady()
            ArticleAutoCacheRuntimeScheduler.start(this@LightSpotApp)
        }
        PowerThermalTelemetry.updateLiquidGlass(true)
    }

    /**
     * C2：限制 Coil 解码并发为 2，避免打开多图文章时 bitmap decode 抢占 CPU 造成 UI 丢帧。
     * 默认（coil3.4）解码跑在 `Dispatchers.Default`，并发度不受限；本地 trace 多次出现
     * `decodeBitmapInternal` 与 `measureAndLayout` 同时竞争 CPU，导致转场动画的帧预算被吃掉。
     * 仅限制 decoder，fetcher/interceptor 走默认（网络/内存查询不是 CPU 瓶颈）。
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val decoderDispatcher = Dispatchers.Default.limitedParallelism(2)
        return ImageLoader.Builder(context)
            .decoderCoroutineContext(decoderDispatcher)
            .memoryCache { MemoryCache.Builder().maxSizeBytes(imageMemoryCacheBytes(context)).build() }
            .components {
                add(CoilWafNetworkInterceptor)
                add(
                    com.xmankevin.lightspot.data.image.RepositoryImageFetchEngine.Factory {
                        com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph.runtime
                            ?.imageCacheRepository
                    },
                )
                // 为视频 URL（mp4/webm/mov…）启用首帧解码，用作内嵌视频封面兜底，
                // 场景：源 HTML 的 <video> 无 poster 属性（如 Ars Technica 等）。
                add(VideoFrameDecoder.Factory())
                // `<img src="*.svg">` 等远程 SVG：解码为位图供正文/全屏 PhotoView 使用。
                add(SvgDecoder.Factory(renderToBitmap = true))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    /**
     * 位图像素在 native 堆（API 26+），上限按整机内存算：默认 25% 应用堆只装得下十来张栏宽图，
     * 多图正文来回滑会挤掉再重解。取 1/40 整机内存，不低于默认值。
     */
    private fun imageMemoryCacheBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val heapClassMb = am?.let { if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_LARGE_HEAP != 0) it.largeMemoryClass else it.memoryClass } ?: 256
        val defaultBytes = heapClassMb * 1024L * 1024L / 4
        val totalBytes = am?.let { ActivityManager.MemoryInfo().also(it::getMemoryInfo).totalMem } ?: 0L
        return maxOf(defaultBytes, totalBytes / 40)
    }

    fun ensureKeepAliveOverlayIfNeeded(force: Boolean = false) {
        addKeepAliveOverlayIfNeeded(force = force)
    }

    private fun addKeepAliveOverlayIfNeeded(force: Boolean = false) {
        if (keepAliveOverlayView != null) return
        if (!force && !com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph.require().shouldHoldKeepAliveOverlayNow()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.w("LightSpotApp", "keep-alive overlay skipped: no overlay permission")
            return
        }
        val wm = applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val view = View(this).apply {
            // 全透明会被合成器优化掉，GPU 随息屏停钟；1px 近黑硬件层才能占住合成。
            setBackgroundColor(0x01000000)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            1,
            1,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = 0
            y = 0
        }
        try {
            PreVecRunModeGate.setKeepAliveOverlayShowing(true)
            wm.addView(view, params)
            keepAliveOverlayView = view
        } catch (_: Exception) { /* 无悬浮窗权限或窗口添加失败时忽略 */ }
    }

    fun isKeepAliveOverlayShowing(): Boolean = keepAliveOverlayView != null

    /** 息屏续跑：轻推 1px 硬件层，避免合成器把空缓冲优化掉后 GPU 停钟。 */
    fun nudgeKeepAliveOverlay() {
        val view = keepAliveOverlayView ?: return
        view.post { view.invalidate() }
    }

    fun dismissKeepAliveOverlayIfShowing() {
        removeKeepAliveOverlay()
    }

    private fun removeKeepAliveOverlay() {
        val view = keepAliveOverlayView ?: return
        keepAliveOverlayView = null
        PreVecRunModeGate.setKeepAliveOverlayShowing(false)
        try {
            (applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.removeView(view)
        } catch (_: Exception) { /* 忽略 */ }
    }

    /** Debug 冷启动：枚举系统 TTS 中文音色，供双人播报可行性判断（logcat 标签 SystemTtsVoiceCatalog）。 */
    private suspend fun runSystemTtsVoiceSurveyForDebug() {
        Log.i(TAG_TTS_VOICE_SURVEY, "survey: starting")
        val result = try {
            SystemTtsVoiceCatalog.surveyZhVoices(this)
        } catch (e: Exception) {
            Log.e(TAG_TTS_VOICE_SURVEY, "survey: failed", e)
            return
        }
        Log.i(
            TAG_TTS_VOICE_SURVEY,
            "engine=${result.enginePackage} zhCount=${result.voices.size} " +
                "distinctGenders=${result.distinctGenderCount} dualVoiceFeasible=${result.dualVoiceFeasible}",
        )
        Log.i(TAG_TTS_VOICE_SURVEY, "conclusion: ${result.conclusion}")
        result.voices.forEach { voice ->
            Log.i(
                TAG_TTS_VOICE_SURVEY,
                "voice name=${voice.name} locale=${voice.locale} genderHint=${voice.genderHint}",
            )
        }
    }

    private fun startDebugCommandChannel() {
        if (!BuildConfig.DEBUG) return
        runCatching {
            Class.forName("com.xmankevin.lightspot.debug.cli.CliRuntime")
                .getMethod("start", Application::class.java)
                .invoke(null, this)
        }.onFailure { e ->
            Log.w("LightSpotApp", "debug command channel not started: ${e.message}")
        }
    }

    private fun logRecentMemoryLimiterExitsIfAny() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        appScope.launch(Dispatchers.Default) {
            runCatching {
                val am = getSystemService(ActivityManager::class.java) ?: return@runCatching
                am.getHistoricalProcessExitReasons(packageName, 0, 8).forEach { info ->
                    val desc = info.description.orEmpty()
                    if (desc.contains("MemoryLimiter", ignoreCase = true) ||
                        info.reason == ApplicationExitInfo.REASON_LOW_MEMORY
                    ) {
                        Log.w(
                            "LightSpotApp",
                            "ApplicationExitInfo memory: reason=${info.reason} desc=$desc ts=${info.timestamp}",
                        )
                    }
                }
            }.onFailure { e ->
                Log.d("LightSpotApp", "exit reasons unavailable: ${e.message}")
            }
        }
    }

    private companion object {
        private const val TAG_TTS_VOICE_SURVEY = "SystemTtsVoiceCatalog"
    }

}
