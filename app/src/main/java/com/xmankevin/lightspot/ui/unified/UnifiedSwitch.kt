package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp as lerpFloat
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import kotlinx.coroutines.flow.collectLatest

import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedSwitchToggleHaptic
import com.xmankevin.lightspot.ui.unified.glass.CatalogLiquidCapsuleShape
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
import com.xmankevin.lightspot.ui.unified.glass.SolutionCMaterialBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidTrackIdleColor
import com.xmankevin.lightspot.ui.unified.glass.rememberCatalogScaledBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidToggleThumb
import com.xmankevin.lightspot.ui.unified.observe.unifiedHit
private val LiquidToggleTrackWidth = 64.dp
private val LiquidToggleTrackHeight = 28.dp
private val LiquidToggleThumbWidth = 40.dp
private val LiquidToggleThumbHeight = 24.dp
/** Material3 Switch 默认约 52×32；液态开关 64×28。槽位取并集，右对齐垂直居中，B↔C 只做 alpha。 */
private val UnifiedSwitchSlotWidth = 64.dp
private val UnifiedSwitchSlotHeight = 32.dp

/**
 * 统一开关：Catalog LiquidToggle。每颗开关 1 份轨道小采源；
 * 拇指 Combined(卡片色, 轨道缩放层)。开态着色走主题 [colorScheme.primary]。
 */
@Composable
fun UnifiedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cliId: String? = null,
) {
    val context = LocalContext.current
    val onChangeState = rememberUpdatedState(onCheckedChange)
    val emitCheckedChange: (Boolean) -> Unit = { next ->
        if (next != checked) {
            performUnifiedSwitchToggleHaptic(context)
        }
        onChangeState.value(next)
    }
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val mode = LiquidGlassDispatch.resolveMode()
    val useLiquid = mode == LiquidGlassRenderMode.SolutionC
    val liquidAlpha by animateFloatAsState(
        targetValue = if (useLiquid) 1f else 0f,
        animationSpec = tween(
            durationMillis = UnifiedContentFadeDurationMs,
            easing = LinearOutSlowInEasing,
        ),
        label = "unifiedSwitchLiquidAlpha",
    )
    val materialAlpha = 1f - liquidAlpha
    Box(
        modifier.size(UnifiedSwitchSlotWidth, UnifiedSwitchSlotHeight),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (materialAlpha > 0f) {
            Switch(
                checked = checked,
                onCheckedChange = emitCheckedChange,
                modifier = Modifier
                    .graphicsLayer { alpha = materialAlpha }
                    .then(if (useLiquid) Modifier.clearAndSetSemantics { } else Modifier)
                    .then(if (!useLiquid && !cliId.isNullOrBlank()) Modifier.unifiedHit(cliId) else Modifier),
                enabled = enabled && !useLiquid,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = onPrimary,
                    checkedTrackColor = primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outlineVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
        }
        if (liquidAlpha > 0f) {
            LiquidToggleSwitch(
                checked = checked,
                onCheckedChange = emitCheckedChange,
                modifier = Modifier
                    .graphicsLayer { alpha = liquidAlpha }
                    .then(if (!useLiquid) Modifier.clearAndSetSemantics { } else Modifier),
                enabled = enabled && useLiquid,
                primary = primary,
                cliId = if (useLiquid) cliId else null,
            )
        }
    }
}

@Composable
private fun LiquidToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    primary: androidx.compose.ui.graphics.Color,
    cliId: String? = null,
) {
    val trackIdle = catalogLiquidTrackIdleColor()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 20f.dp.toPx() }
    val scope = rememberCoroutineScope()
    val selectedState = rememberUpdatedState(checked)
    val onChangeState = rememberUpdatedState(onCheckedChange)
    val enabledState = rememberUpdatedState(enabled)
    val touchSlopState = rememberUpdatedState(LocalViewConfiguration.current.touchSlop)
    var didDrag by remember { mutableStateOf(false) }
    var dragTravel by remember { mutableStateOf(Offset.Zero) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    val animation = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.5f,
            onDragStarted = {
                didDrag = false
                dragTravel = Offset.Zero
            },
            onDragStopped = {
                if (!enabledState.value) return@DampedDragAnimation
                if (didDrag) {
                    fraction = if (targetValue >= 0.5f) 1f else 0f
                    onChangeState.value(fraction == 1f)
                    didDrag = false
                } else {
                    fraction = if (selectedState.value) 0f else 1f
                    onChangeState.value(fraction == 1f)
                }
                dragTravel = Offset.Zero
            },
            onDrag = { _, dragAmount ->
                if (!enabledState.value) return@DampedDragAnimation
                dragTravel += dragAmount
                if (!didDrag && liquidToggleTreatAsDrag(dragTravel.getDistance(), touchSlopState.value)) {
                    didDrag = true
                }
                val delta = dragAmount.x / dragWidth
                fraction = if (isLtr) {
                    (fraction + delta).fastCoerceIn(0f, 1f)
                } else {
                    (fraction - delta).fastCoerceIn(0f, 1f)
                }
            },
        )
    }
    LaunchedEffect(animation) {
        snapshotFlow { fraction }.collectLatest { animation.updateValue(it) }
    }
    LaunchedEffect(checked) {
        snapshotFlow { checked }.collectLatest { isSelected ->
            val target = if (isSelected) 1f else 0f
            if (target != fraction) {
                fraction = target
                animation.animateToValue(target)
            }
        }
    }
    val trackBackdrop = rememberLayerBackdrop()
    val scaledTrack = rememberCatalogScaledBackdrop(
        backdrop = trackBackdrop,
        animation = animation,
        restScaleX = 2f / 3f,
        pressedScaleX = 0.75f,
        restScaleY = 0f,
        pressedScaleY = 0.75f,
    )
    val cardColor = LocalCardPanelBackground.current
    val behind = remember(cardColor) { SolutionCMaterialBackdrop(cardColor) }
    val thumbBackdrop = rememberCombinedBackdrop(behind, scaledTrack)
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(CatalogLiquidCapsuleShape)
                .drawBehind {
                    drawRect(lerpColor(trackIdle, primary, animation.value))
                }
                .size(LiquidToggleTrackWidth, LiquidToggleTrackHeight),
        )
        Box(
            Modifier
                .graphicsLayer {
                    val padding = 2f.dp.toPx()
                    translationX = if (isLtr) {
                        lerpFloat(padding, padding + dragWidth, animation.value)
                    } else {
                        lerpFloat(-padding, -(padding + dragWidth), animation.value)
                    }
                }
                .semantics { role = Role.Switch }
                .then(if (!cliId.isNullOrBlank()) Modifier.unifiedHit(cliId) else Modifier)
                .then(if (enabled) animation.modifier else Modifier)
                .catalogLiquidToggleThumb(thumbBackdrop, animation)
                .size(LiquidToggleThumbWidth, LiquidToggleThumbHeight),
        )
    }
}

/** 位移不超过系统点击阈值时仍按点击切换；超过才按拖动落点。 */
internal fun liquidToggleTreatAsDrag(travelPx: Float, touchSlopPx: Float): Boolean =
    travelPx > touchSlopPx
