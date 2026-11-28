package com.xmankevin.lightspot.ui.unified.hdr

import android.graphics.Bitmap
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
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
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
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

    var structuralGeneration by mutableIntStateOf(0)
        private set

    val slots: List<HdrGlassSampleSlot> get() = _slots

    fun layoutSlot(key: Any): HdrGlassSampleSlot? {
        val bmp = layoutBitmap[key] ?: return null
        if (bmp.isRecycled) return null
        val (offset, size) = layoutGeometry[key] ?: return null
        val scale = layoutContentScale[key] ?: ContentScale.Fit
        return HdrGlassSampleSlot(key, bmp, offset, size, scale)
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
        if (isNew) return
        // 几何/位图变：只更 layout 缓存；_slots[i]=slot 已触发订阅方（兼容路径）
    }

    fun remove(key: Any) {
        val removed = _slots.removeAll { it.key == key }
        layoutGeometry.remove(key)
        layoutBitmap.remove(key)
        layoutContentScale.remove(key)
        if (removed) structuralGeneration++
    }
}

val LocalHdrGlassSampleSlotRegistry =
    compositionLocalOf<HdrGlassSampleSlotRegistry?> { null }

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

@Immutable
private class HdrAugmentedBackdrop(
    private val base: Backdrop?,
    private val registry: HdrGlassSampleSlotRegistry,
) : Backdrop, HdrBackdropSamplingUnwrap {
    override val hdrSamplingBase: Backdrop? get() = base

    override val isCoordinatesDependent: Boolean =
        base?.isCoordinatesDependent == true || registry.slots.isNotEmpty()

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        if (base != null) {
            with(base) { drawBackdrop(density, coordinates, layerBlock) }
        }
        val glass = coordinates ?: return
        if (!glass.isAttached) return
        val glassRoot = try {
            glass.positionInRootByCoordinateChain()
        } catch (_: Throwable) {
            return
        }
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
}

@Composable
internal fun withHdrGlassSampleBackdrops(base: Backdrop?): Backdrop? {
    val registry = LocalHdrGlassSampleSlotRegistry.current ?: return base
    // 订阅结构变化；槽位在 drawBackdrop 内读 live，禁止 remember(structuralGeneration) 换身份引爆全树 invalidate。
    if (registry.slots.isEmpty()) return base
    return remember(base, registry) {
        HdrAugmentedBackdrop(base = base, registry = registry)
    }
}

@Composable
internal fun HdrGlassSampleSiblingHost(
    modifier: Modifier = Modifier,
) {
    val slotRegistry = LocalHdrGlassSampleSlotRegistry.current
    val structuralGen = slotRegistry?.structuralGeneration ?: 0
    var hostRoot by remember { mutableStateOf(Offset.Zero) }
    if (slotRegistry == null || slotRegistry.slots.isEmpty()) return
    val keys = remember(slotRegistry, structuralGen) {
        slotRegistry.slots.map { it.key }
    }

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
