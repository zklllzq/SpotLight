package com.xmankevin.lightspot.ui.unified.hdr

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

/**
 * 单个按压光晕点的渲染参数。
 *
 * [centerX]/[centerY] 为**窗口坐标**（[androidx.compose.ui.layout.positionInWindow]），
 * 全局 overlay 用此坐标在覆盖全窗口的 SurfaceView 上定位光晕，与 per-component 路径像素一致。
 *
 * [componentLeft]/[componentTop]/[componentWidth]/[componentHeight] 为组件在窗口中的矩形，
 * shader SDF 用此矩形裁切光晕到组件背板形状（等效原 per-component 的 SurfaceView matchParentSize + clip）。
 *
 * [neighborhood] 为**可空**子对象，只承载运动拖尾。静止按压为 `null`，不构造额外对象（design D19）。
 * 新增运动类信息**只许**挂在本字段下，不得继续平铺字段。
 */
data class GlowPointParams(
    val colorR: Float,
    val colorG: Float,
    val colorB: Float,
    val colorA: Float,
    val centerX: Float,
    val centerY: Float,
    val radiusPx: Float,
    val peak: Float,
    val featherMul: Float,
    val cornerRadiusPx: Float,
    val componentLeft: Float,
    val componentTop: Float,
    val componentWidth: Float,
    val componentHeight: Float,
    /** 窗口空间光晕圆边 AA，须由局部 [GlowShapeMaskAaPx] 经缩放写入（贴近背板，禁止宽带抹边）。 */
    val shapeAaPx: Float = GlowShapeMaskAaPx,
    /** 窗口空间圆边 HDR 峰值软收，须由局部 [GlowShapeHdrPeakSoftPx] 经缩放写入。 */
    val shapePeakSoftPx: Float = GlowShapeHdrPeakSoftPx,
    val neighborhood: GlowNeighborhood? = null,
) {

    /**
     * 窗口坐标 → SurfaceView 本地坐标（overlay 只覆盖内容区时非窗口原点，见 [HdrGlowOverlayRoot]）。
     *
     * 平移必须**同时**覆盖光晕中心与组件矩形。
     */
    fun translated(dx: Float, dy: Float): GlowPointParams {
        if (dx == 0f && dy == 0f) return this
        return copy(
            centerX = centerX - dx,
            centerY = centerY - dy,
            componentLeft = componentLeft - dx,
            componentTop = componentTop - dy,
        )
    }
}

/**
 * 全局按压光晕 overlay 协调器。
 *
 * 按压组件通过 [register]/[update]/[unregister] 维护自身光晕点。
 * **跟手坐标不得写 Snapshot**：已存在 id 的更新只改普通表 + [onPointsChanged] 直推 SurfaceView。
 * Snapshot 只在空 ↔ 非空翻转时写一次，供 [HdrGlowOverlayRoot] 开关 `setActive`。
 *
 * - [update] 仅在 id 已注册时生效，避免泄漏未注册的更新。
 * - [unregister] 幂等；键不存在时禁止进 Snapshot 写路径。
 */
class HdrGlowOverlayCoordinator {
    private val points = LinkedHashMap<String, GlowPointParams>()
    private val pending = LinkedHashMap<String, GlowPointParams>()
    private val activeState = mutableStateOf(false)

    /** 冷启动首次：只建 GL + 透明清帧，不 setActive。横竖屏 / 父子级相同。 */
    var requestIdlePrepare: (() -> Unit)? = null

    /** 当前活跃按压点（只读视图）。跟手读此表**不会**订阅 Compose。 */
    val glowPoints: Map<String, GlowPointParams> get() = points

    /**
     * 光点列表变更回调（主线程）。[HdrGlowOverlayRoot] 挂上后直推 GL，避免每帧重组 AndroidView。
     */
    var onPointsChanged: ((List<GlowPointParams>) -> Unit)? = null
        set(value) {
            field = value
            value?.invoke(ArrayList(points.values))
        }

    /**
     * 延迟清空残留点（进页瞬间不清，由 Compose 盖住消散）。
     * 源 chrome 仍可在下层继续加速消散。
     */
    fun clearForNavigationCover() {
        if (points.isEmpty() && pending.isEmpty()) return
        pending.clear()
        points.clear()
        publishPoints()
        syncActive()
    }

    fun register(id: String, params: GlowPointParams) {
        if (HdrGlowOverlayActiveRegistry.isPublishingSuppressed()) return
        // 下级页新按压：抬回 ZOrderOnTop，并清掉导航残留光点
        if (HdrGlowOverlayActiveRegistry.isComposeCoverActive() && !points.containsKey(id)) {
            HdrGlowOverlayActiveRegistry.endComposeCover(clear = true)
        }
        if (HdrGlowGlPrepare.shouldDeferPublish()) {
            pending[id] = params
            requestIdlePrepare?.invoke()
            return
        }
        val existed = points.containsKey(id)
        points[id] = params
        publishPoints()
        if (!existed) syncActive()
    }

    fun flushPendingAfterPipelineReady() {
        HdrGlowGlPrepare.markPipelineReady()
        if (pending.isEmpty()) return
        val snapshot = LinkedHashMap(pending)
        pending.clear()
        snapshot.forEach { (id, params) ->
            val existed = points.containsKey(id)
            points[id] = params
            if (!existed) syncActive()
        }
        publishPoints()
    }

    fun update(id: String, params: GlowPointParams) {
        if (HdrGlowOverlayActiveRegistry.isPublishingSuppressed()) return
        if (pending.containsKey(id)) {
            pending[id] = params
            return
        }
        if (!points.containsKey(id)) return
        points[id] = params
        publishPoints()
    }

    /**
     * 摘掉光点；幂等。
     *
     * **门关期热路径**：`UnifiedInteractiveChromePressGlow` 的 composition 体在需求门关闭时每次重组都会调
     * 一次，滚动一屏就是每帧几十次。故先用一次 `containsKey` 短路，禁止空摘写 Snapshot。
     */
    fun unregister(id: String) {
        pending.remove(id)
        if (!points.containsKey(id)) return
        points.remove(id)
        publishPoints()
        syncActive()
    }

    fun isActive(): Boolean = activeState.value

    private fun publishPoints() {
        onPointsChanged?.invoke(ArrayList(points.values))
    }

    private fun syncActive() {
        val next = points.isNotEmpty()
        if (activeState.value != next) {
            activeState.value = next
        }
    }
}

/** 全局按压光晕 overlay 协调器 CompositionLocal。 */
val LocalHdrGlowOverlayCoordinator = compositionLocalOf<HdrGlowOverlayCoordinator?> { null }

/**
 * 已挂载的 overlay 协调器 / SurfaceView 注册表。
 * 导航时把 HDR Surface 沉到 Compose 下，让 L2/L3 盖住未散完光晕；消散窗结束后再清并恢复顶层。
 */
object HdrGlowOverlayActiveRegistry {
    private val coordinators = java.util.concurrent.CopyOnWriteArrayList<HdrGlowOverlayCoordinator>()
    private val surfaces = java.util.concurrent.CopyOnWriteArrayList<java.lang.ref.WeakReference<HdrGlowGLSurfaceView>>()
    @Volatile
    private var suppressUntilElapsedMs: Long = 0L
    @Volatile
    private var composeCoverActive: Boolean = false
    @Volatile
    private var coverGeneration: Int = 0

    /**
     * 单测可替换：默认用 main Handler；JVM 单测设为 `{ _, _ -> }` 跳过延迟清层。
     */
    @Volatile
    var postDelayed: (delayMs: Long, action: () -> Unit) -> Unit = { delayMs, action ->
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(action, delayMs)
    }

    fun attach(coordinator: HdrGlowOverlayCoordinator) {
        if (!coordinators.contains(coordinator)) {
            coordinators.add(coordinator)
        }
    }

    fun detach(coordinator: HdrGlowOverlayCoordinator) {
        coordinators.remove(coordinator)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun attachSurface(view: HdrGlowGLSurfaceView) {
        surfaces.removeAll { it.get() == null || it.get() == view }
        surfaces.add(java.lang.ref.WeakReference(view))
        view.setDrawnUnderCompose(composeCoverActive)
    }

    fun detachSurface(view: HdrGlowGLSurfaceView) {
        surfaces.removeAll { it.get() == null || it.get() == view }
    }

    fun isPublishingSuppressed(): Boolean =
        System.currentTimeMillis() < suppressUntilElapsedMs

    fun isComposeCoverActive(): Boolean = composeCoverActive

    /**
     * 进下级页：Surface 沉到 Compose 下（不清光点，允许消散续推），
     * [clearAfterMs] 后再清空并恢复 `setZOrderOnTop(true)`。
     */
    fun beginNavigationCover(clearAfterMs: Long = 320L, suppressMs: Long = 0L) {
        suppressUntilElapsedMs = System.currentTimeMillis() + suppressMs.coerceAtLeast(0L)
        composeCoverActive = true
        val gen = ++coverGeneration
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            applyDrawnUnderCompose(true)
        }
        val delay = clearAfterMs.coerceAtLeast(0L)
        postDelayed(delay) {
            if (gen != coverGeneration) return@postDelayed
            endComposeCover(clear = true)
        }
    }

    fun endComposeCover(clear: Boolean) {
        coverGeneration++
        suppressUntilElapsedMs = 0L
        if (clear) clearAllForNavigationCover()
        composeCoverActive = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            applyDrawnUnderCompose(false)
        }
    }

    /** 单测 / 重置：取消延迟任务语义并恢复顶层。 */
    fun resetNavigationCoverForTest() {
        postDelayed = { _, _ -> }
        endComposeCover(clear = true)
    }

    fun clearAllForNavigationCover() {
        coordinators.forEach { it.clearForNavigationCover() }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyDrawnUnderCompose(under: Boolean) {
        surfaces.forEach { ref ->
            ref.get()?.setDrawnUnderCompose(under)
        }
        surfaces.removeAll { it.get() == null }
    }
}
