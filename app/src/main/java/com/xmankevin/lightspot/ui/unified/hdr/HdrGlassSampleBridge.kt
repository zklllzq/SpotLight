package com.xmankevin.lightspot.ui.unified.hdr

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.positionInRootByCoordinateChain
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.chrome.FullyVisibleHostAlpha
import com.xmankevin.lightspot.ui.unified.chrome.LocalUnifiedInteractiveChromeHostAlpha
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * HDR SurfaceView 挖洞会抹掉「同一棵 layerBackdrop 树」里的 underlay。
 */
data class HdrGlassSampleSlot(
    val key: Any,
    val bitmap: Bitmap,
    val rootOffset: Offset,
    val size: IntSize,
    val contentScale: ContentScale = ContentScale.Fit,
    /** 图所在页（最近一层 [TopBarFrostedBackdrop] 的页记号）；页底替身只画本页的图。 */
    val owner: Any? = null,
)

/**
 * 槽位登记：兼容 [slots] 快照列表；布局/绘制约读 [layoutGeometry]（每 upsert 更新，不走 Composition 订阅）。
 *
 * 掉帧/冻结分工：
 * - **禁止** `remember(slots)` 把槽位冻在 [HdrAugmentedBackdrop] 构造里 → 页采样冻住。
 * - **禁止** 停 publish；[ReportHdrGlassSampleSlot] 滚动期仍 upsert。
 * - 方案 C：backdrop 对象稳定，[drawBackdrop] 内读 [slots] live。
 * - SiblingHost 用 `offset { }` 读 [layoutGeometry]，布局期跟手、不订阅整表 slots。
 */
class HdrGlassSampleSlotRegistry {
    private val _slots: SnapshotStateList<HdrGlassSampleSlot> = mutableStateListOf()
    private val layoutGeometry = ConcurrentHashMap<Any, Pair<Offset, IntSize>>()
    private val layoutBitmap = ConcurrentHashMap<Any, Bitmap>()
    private val layoutContentScale = ConcurrentHashMap<Any, ContentScale>()
    private val layoutOwner = ConcurrentHashMap<Any, Any>()

    var structuralGeneration by mutableIntStateOf(0)
        private set

    val slots: List<HdrGlassSampleSlot> get() = _slots

    fun layoutSlot(key: Any): HdrGlassSampleSlot? {
        val bmp = layoutBitmap[key] ?: return null
        if (bmp.isRecycled) return null
        val (offset, size) = layoutGeometry[key] ?: return null
        val scale = layoutContentScale[key] ?: ContentScale.Fit
        return HdrGlassSampleSlot(key, bmp, offset, size, scale, layoutOwner[key])
    }

    fun upsert(slot: HdrGlassSampleSlot) {
        if (slot.bitmap.isRecycled) return
        val i = _slots.indexOfFirst { it.key == slot.key }
        val isNew = i < 0
        if (i >= 0) {
            _slots[i] = slot
        } else {
            _slots.add(slot)
            structuralGeneration++
        }
        layoutGeometry[slot.key] = slot.rootOffset to slot.size
        layoutBitmap[slot.key] = slot.bitmap
        layoutContentScale[slot.key] = slot.contentScale
        val owner = slot.owner
        if (owner != null) layoutOwner[slot.key] = owner else layoutOwner.remove(slot.key)
        if (isNew) return
        // 几何/位图变：只更 layout 缓存；_slots[i]=slot 已触发订阅方（兼容路径）
    }

    fun remove(key: Any) {
        val removed = _slots.removeAll { it.key == key }
        layoutGeometry.remove(key)
        layoutBitmap.remove(key)
        layoutContentScale.remove(key)
        layoutOwner.remove(key)
        if (removed) structuralGeneration++
    }
}

val LocalHdrGlassSampleSlotRegistry =
    compositionLocalOf<HdrGlassSampleSlotRegistry?> { null }

/**
 * 当前页记号：由 [TopBarFrostedBackdrop] 按页提供。登记表在脚手架层多页共用，
 * 页底替身若不按页过滤，别的页（含切栏时滑入的新栏）会在自己层里按根坐标重画这张图，
 * 切走带 HDR 的页时在栏与栏之间闪出一张错位的图。
 */
val LocalHdrGlassSampleOwner = staticCompositionLocalOf<Any?> { null }

/**
 * HDR 包装层暴露的采样根，供 [backdropSamplingIdentity] 穿透 `===` 自采样熔断。
 */
internal interface HdrBackdropSamplingUnwrap {
    val hdrSamplingBase: Backdrop?
}

/** 自采样比较用：剥掉 [HdrAugmentedBackdrop] 等包装，回到真实 LayerBackdrop 身份。 */
internal fun Backdrop.backdropSamplingIdentity(): Backdrop {
    var current: Backdrop = this
    while (current is HdrBackdropSamplingUnwrap) {
        val base = current.hdrSamplingBase ?: return this
        current = base
    }
    return current
}

/**
 * 页采样源（[LayerBackdrop]）在根坐标里的原点。Kyant 不公开采样源坐标，由录制采样源的宿主经
 * [reportHdrSampleBackdropOrigin] 上报，供浮层淡入淡出期按根坐标摆放页快照。
 */
internal object HdrSampleBackdropOriginStore {
    private val origins = java.util.WeakHashMap<LayerBackdrop, Offset>()

    fun put(backdrop: LayerBackdrop, origin: Offset) {
        origins[backdrop] = origin
    }

    fun get(backdrop: LayerBackdrop): Offset? = origins[backdrop]
}

/** 挂在 `.layerBackdrop(backdrop)` 同一节点上：上报采样源根坐标原点。 */
internal fun Modifier.reportHdrSampleBackdropOrigin(backdrop: LayerBackdrop): Modifier =
    onGloballyPositioned { HdrSampleBackdropOriginStore.put(backdrop, it.positionInRootByCoordinateChain()) }

/**
 * 页内 HDR SurfaceView 的挖洞会跟着页采样进入玻璃采样层。渲染器合成该采样层时把挖洞重放到下层：
 * 浮层不透明时被玻璃盖住；浮层半透明（菜单 / 弹窗淡入淡出）时整块玻璃被擦空，只剩直角框。
 * 所以宿主透明度 < 1 时，底图改画淡入淡出开始时拍下的页快照（普通位图，不带挖洞），
 * 槽位区仍由替身补画；宿主完全可见后回到实时页采样。
 */
@Immutable
private class HdrAugmentedBackdrop(
    private val base: Backdrop?,
    private val registry: HdrGlassSampleSlotRegistry,
    /** 宿主可见度；null = 常驻 chrome（不淡入淡出）。 */
    private val hostAlpha: () -> Float?,
    private val scope: CoroutineScope,
) : Backdrop, HdrBackdropSamplingUnwrap {
    override val hdrSamplingBase: Backdrop? get() = base

    override val isCoordinatesDependent: Boolean =
        base?.isCoordinatesDependent == true || registry.slots.isNotEmpty()

    @Volatile private var fadeSnapshot: ImageBitmap? = null
    private var fadeSnapshotJob: Job? = null
    private var snapshotTakenWhileVisible = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val glass = coordinates?.takeIf { it.isAttached }
        val glassRoot = glass?.let {
            try {
                it.positionInRootByCoordinateChain()
            } catch (_: Throwable) {
                null
            }
        }
        if (base != null) {
            val alpha = hostAlpha()
            if (alpha == null) {
                with(base) { drawBackdrop(density, coordinates, layerBlock) }
            } else if (alpha >= 1f) {
                // 页里挂着 HDR SurfaceView 时，实时页采样带着挖洞：玻璃层合成时按玻璃外接矩形重放挖洞，
                // 圆角外露出直角框。浮层完全可见时同样画页快照，槽位区仍由替身补画。
                val livePageHasHdrHole = registry.slots.isNotEmpty()
                if (livePageHasHdrHole && fadeSnapshot != null) {
                    drawFadeSnapshotBase(glassRoot, layerBlock)
                } else {
                    with(base) { drawBackdrop(density, coordinates, layerBlock) }
                }
                // 完全展开后重拍一张，收起首帧（几乎不透明）就有底图可用。
                if (!snapshotTakenWhileVisible) {
                    snapshotTakenWhileVisible = true
                    fadeSnapshotJob?.cancel()
                    fadeSnapshotJob = null
                    (base.backdropSamplingIdentity() as? LayerBackdrop)?.let(::requestFadeSnapshot)
                }
            } else {
                snapshotTakenWhileVisible = false
                drawFadeSnapshotBase(glassRoot, layerBlock)
            }
        }
        if (glass == null || glassRoot == null) return
        drawSlots(glassRoot)
    }

    private fun DrawScope.drawSlots(glassRoot: Offset) {
        // 绘时读 live：页 glass 采样跟滚动，禁止构造期冻结 slots 快照。
        for (slot in registry.slots) {
            if (slot.bitmap.isRecycled) continue
            val imageBitmap = try {
                slot.bitmap.asImageBitmap()
            } catch (_: Throwable) {
                continue
            }
            val dx = slot.rootOffset.x - glassRoot.x
            val dy = slot.rootOffset.y - glassRoot.y
            val draw = computeHdrGlassSlotDrawRect(
                srcWidth = imageBitmap.width,
                srcHeight = imageBitmap.height,
                slotWidth = slot.size.width,
                slotHeight = slot.size.height,
                mode = hdrSurfaceScaleMode(slot.contentScale),
            )
            translate(left = dx, top = dy) {
                clipRect(0f, 0f, slot.size.width.toFloat(), slot.size.height.toFloat()) {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = androidx.compose.ui.unit.IntOffset(draw.dstOffsetX, draw.dstOffsetY),
                        dstSize = IntSize(draw.dstWidth, draw.dstHeight),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }
    }

    private fun DrawScope.drawFadeSnapshotBase(
        glassRoot: Offset?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val pageBackdrop = base?.backdropSamplingIdentity() as? LayerBackdrop
        val origin = pageBackdrop?.let(HdrSampleBackdropOriginStore::get)
        if (pageBackdrop == null || origin == null || glassRoot == null || layerBlock != null) {
            logFadeSnapshotUnavailable(pageBackdrop != null, origin != null, glassRoot != null, layerBlock != null)
            return
        }
        val snapshot = fadeSnapshot
        if (snapshot == null) {
            requestFadeSnapshot(pageBackdrop)
            return
        }
        drawImage(snapshot, topLeft = origin - glassRoot)
    }

    private fun requestFadeSnapshot(pageBackdrop: LayerBackdrop) {
        if (fadeSnapshotJob?.isActive == true) return
        fadeSnapshotJob = scope.launch {
            fadeSnapshot = try {
                pageBackdrop.graphicsLayer.toImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(FadeSnapshotTag, "页快照失败，淡入淡出期只画 HDR 替身", e)
                return@launch
            }
        }
    }

    private fun logFadeSnapshotUnavailable(page: Boolean, origin: Boolean, glass: Boolean, layerBlock: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (now - lastUnavailableLogMs < 1_000L) return
        lastUnavailableLogMs = now
        Log.w(
            FadeSnapshotTag,
            "淡入淡出期无法拍页快照，只画 HDR 替身：page=$page origin=$origin glass=$glass layerBlock=$layerBlock",
        )
    }

    private var lastUnavailableLogMs = 0L
}

@Composable
internal fun withHdrGlassSampleBackdrops(
    base: Backdrop?,
): Backdrop? {
    val registry = LocalHdrGlassSampleSlotRegistry.current ?: return base
    // 订阅结构变化；槽位在 drawBackdrop 内读 live，禁止 remember(structuralGeneration) 换身份引爆全树 invalidate。
    if (registry.slots.isEmpty()) return base
    // 只有会淡入淡出的宿主（菜单、弹窗等）才需要页快照；常驻 chrome 恒为完全可见。
    val hostAlpha = rememberUpdatedState(
        LocalUnifiedInteractiveChromeHostAlpha.current.takeUnless { it === FullyVisibleHostAlpha },
    )
    val scope = rememberCoroutineScope()
    return remember(base, registry) {
        HdrAugmentedBackdrop(
            base = base,
            registry = registry,
            hostAlpha = { hostAlpha.value?.invoke() },
            scope = scope,
        )
    }
}

private const val FadeSnapshotTag = "HdrGlassSample"

@Composable
internal fun HdrGlassSampleSiblingHost(
    owner: Any,
    modifier: Modifier = Modifier,
) {
    val slotRegistry = LocalHdrGlassSampleSlotRegistry.current
    val structuralGen = slotRegistry?.structuralGeneration ?: 0
    var hostRoot by remember { mutableStateOf(Offset.Zero) }
    if (slotRegistry == null || slotRegistry.slots.isEmpty()) return
    // 只画本页的图：别的页的图由那一页自己的替身层画
    val keys = remember(slotRegistry, structuralGen, owner) {
        slotRegistry.slots.filter { it.owner === owner }.map { it.key }
    }
    if (keys.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { hostRoot = it.positionInRootByCoordinateChain() },
    ) {
        keys.forEach { key ->
            val initial = slotRegistry.layoutSlot(key) ?: return@forEach
            Image(
                bitmap = initial.bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = initial.contentScale,
                modifier = Modifier
                    .offset {
                        val slot = slotRegistry.layoutSlot(key) ?: return@offset IntOffset.Zero
                        IntOffset(
                            (slot.rootOffset.x - hostRoot.x).roundToInt(),
                            (slot.rootOffset.y - hostRoot.y).roundToInt(),
                        )
                    }
                    .layout { measurable, constraints ->
                        val slot = slotRegistry.layoutSlot(key)
                        if (slot == null) {
                            layout(0, 0) {}
                        } else {
                            val w = slot.size.width
                            val h = slot.size.height
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(w, h) { placeable.place(0, 0) }
                        }
                    },
            )
        }
    }
}

@Composable
internal fun ReportHdrGlassSampleSlot(
    key: Any,
    bitmap: Bitmap,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    content: @Composable () -> Unit,
) {
    val slotRegistry = LocalHdrGlassSampleSlotRegistry.current
    val owner = LocalHdrGlassSampleOwner.current
    val listScrolling = LocalListScrollInProgress.current
    var lastCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun publish(coords: LayoutCoordinates, bmp: Bitmap) {
        if (slotRegistry == null || bmp.isRecycled || !coords.isAttached) return
        slotRegistry.upsert(
            HdrGlassSampleSlot(
                key = key,
                bitmap = bmp,
                rootOffset = coords.positionInRootByCoordinateChain(),
                size = coords.size,
                contentScale = contentScale,
                owner = owner,
            ),
        )
    }
    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            lastCoords = coords
            publish(coords, bitmap)
        },
    ) {
        content()
    }
    SideEffect {
        if (listScrolling) return@SideEffect
        lastCoords?.let { publish(it, bitmap) }
    }
    DisposableEffect(key, slotRegistry) {
        onDispose { slotRegistry?.remove(key) }
    }
}
