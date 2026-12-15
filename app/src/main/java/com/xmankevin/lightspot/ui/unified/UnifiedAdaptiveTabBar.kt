package com.xmankevin.lightspot.ui.unified
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.ui.adaptive.AdaptiveLayoutTokens
import kotlin.math.roundToInt

import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeHitZonePreviewed
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromePanelHitZone
import com.xmankevin.lightspot.ui.unified.observe.unifiedHit
import com.xmankevin.lightspot.ui.unified.observe.UnifiedObserveHookStore
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
/** 底栏/Rail 纯视觉项；业务路由表在调用方映射。 */
data class UnifiedTabBarItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: String? = null,
    val badgeCount: Int = 0,
)

/**
 * 合并底部栏与侧边 Rail：横竖屏旋转时整块位移/朝向连续过渡；
 * 横屏 Rail 形态对左侧 displayCutout 做「环绕让位」。
 * 点 TAB 当帧 [onItemSelected]（换页不得为光晕再晚 2 帧）；光晕走按钮自身 press/release。
 */
@Composable
fun UnifiedAdaptiveTabBar(
    items: List<UnifiedTabBarItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    useNavigationRail: Boolean,
    modifier: Modifier = Modifier,
    orientationProgress: Float = 1f,
    railLeading: @Composable () -> Unit = {},
    bottomBar: @Composable (visualIndex: Int, onSelect: (Int) -> Unit) -> Unit,
) {
    val morph = orientationProgress.coerceIn(0f, 1f)
    val railWeight = if (useNavigationRail) morph else 1f - morph
    val bottomWeight = 1f - railWeight
    val preferRail = railWeight > bottomWeight
    SideEffect {
        UnifiedObserveHookStore.preferredHitLayer?.invoke(if (preferRail) "rail" else "bar")
    }
    var pendingIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedIndex) {
        if (pendingIndex == selectedIndex) pendingIndex = null
    }
    val visualIndex = pendingIndex ?: selectedIndex
    val selectTab: (Int) -> Unit = { dest ->
        pendingIndex = dest
        UnifiedHostHookStore.tabTrace(
            "tab_visual dest=$dest selected=$selectedIndex rail=$useNavigationRail",
        )
        UnifiedHostHookStore.tabTrace("tab_apply dest=$dest waitedMs=0")
        onItemSelected(dest)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (bottomWeight > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = bottomWeight },
            ) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    bottomBar(visualIndex, selectTab)
                }
            }
        }
        if (railWeight > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = railWeight
                        translationX = -size.width * (1f - morph) * 0.15f
                    },
            ) {
                UnifiedAdaptiveNavigationRail(
                    items = items,
                    selectedIndex = visualIndex,
                    onItemSelected = selectTab,
                    leading = railLeading,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * 横屏左侧 Rail：读取 displayCutout 左边垂直带，TAB 绕开摄像头分布在其上下两侧。
 */
@Composable
fun UnifiedAdaptiveNavigationRail(
    items: List<UnifiedTabBarItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
) {
    UnifiedBottomCapsuleBar(
        slotCount = items.size.coerceAtLeast(1),
        modifier = modifier
            .width(AdaptiveLayoutTokens.NavigationRailWidth)
            .fillMaxHeight(),
        trackVertical = true,
        islandMode = BottomCapsuleIslandMode.Persistent,
        selectedSlotIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        onIslandSlotActivated = onItemSelected,
        islandSlotKeys = items.indices.map { "rail_tab_$it" },
        leadingSibling = { leading() },
        verticalHiddenTint = {
            val cameraDodge = landscapeCameraDodgeEnabled(windowHeightDp())
            items.forEach { item ->
                LandscapeRailTabSlot(
                    modifier = Modifier.weight(1f),
                    dodgeEnabled = cameraDodge,
                ) {
                    Icon(
                        imageVector = item.selectedIcon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = adaptiveTabSelectedColor(),
                    )
                    AdaptiveTabLabel(
                        text = item.label,
                        isSelected = true,
                        isPreviewed = false,
                        color = adaptiveTabSelectedColor(),
                    )
                }
            }
        },
        verticalContent = {
            val cameraDodge = landscapeCameraDodgeEnabled(windowHeightDp())
            items.forEachIndexed { index, item ->
                NavigationRailTabItem(
                    item = item,
                    index = index,
                    onClick = { onItemSelected(index) },
                    testTag = "rail_tab_$index",
                    dodgeEnabled = cameraDodge,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    )
}

@Composable
private fun NavigationRailTabItem(
    item: UnifiedTabBarItem,
    index: Int,
    onClick: () -> Unit,
    testTag: String,
    dodgeEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // 选中色跟底板滑块位置走；滑块不在这一格时按压显示预选色。按压光晕由 PanelHost overlays 叠在图标上
    val selectionAmount = bottomTabSelectionAmount(
        LocalBottomCapsulePlateStore.current.dragIndex,
        index,
    )
    val isSelected = selectionAmount >= 0.5f
    val isPreviewed = unifiedInteractiveChromeHitZonePreviewed(testTag)
    val tabColors = rememberAdaptiveTabItemColors(
        isSelected = isSelected,
        isPreviewed = isPreviewed && selectionAmount <= 0.001f,
        selectionAmount = selectionAmount,
    )
    val cliId = item.route?.let { UnifiedObserveHookStore.tabHitId?.invoke(it) }
    LandscapeRailTabSlot(
        modifier = modifier.testTag(testTag),
        dodgeEnabled = dodgeEnabled,
        hitZoneKey = testTag,
        onActivate = onClick,
        extraModifier = if (cliId != null) Modifier.unifiedHit(cliId, layer = "rail") else Modifier,
    ) {
        Box(
            modifier = Modifier.wrapContentSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                modifier = Modifier.size(24.dp),
                tint = tabColors.iconTint,
            )
            if (item.badgeCount > 0) {
                AdaptiveTabUnreadBadge(
                    count = item.badgeCount,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-3).dp),
                )
            }
        }
        AdaptiveTabLabel(
            text = item.label,
            isSelected = isSelected,
            isPreviewed = isPreviewed,
            color = tabColors.textColor,
        )
    }
}

/**
 * 可见选项和滑块里采样的那一份用同一套位移。
 * 位移只发生在本格内部；矮横屏 [dodgeEnabled] 为 false，两份都留在格子中心。
 */
@Composable
private fun LandscapeRailTabSlot(
    modifier: Modifier,
    dodgeEnabled: Boolean,
    hitZoneKey: String? = null,
    onActivate: (() -> Unit)? = null,
    extraModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val cutout = rememberLeftCutoutBandPx()
    var slotTop by remember { mutableFloatStateOf(0f) }
    var slotHeight by remember { mutableFloatStateOf(0f) }
    var glyphHeight by remember { mutableFloatStateOf(0f) }
    val dodge = tabGlyphDodgePx(
        slotTopPx = slotTop,
        slotHeightPx = slotHeight,
        glyphHeightPx = glyphHeight,
        cutoutTopPx = cutout?.first,
        cutoutBottomPx = cutout?.second,
        dodgeEnabled = dodgeEnabled,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hitZoneKey != null && onActivate != null) {
                    Modifier.unifiedInteractiveChromePanelHitZone(
                        key = hitZoneKey,
                        onActivate = onActivate,
                    )
                } else {
                    Modifier
                },
            )
            .then(extraModifier)
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                slotTop = coords.localToWindowByCoordinateChain(Offset.Zero).y
                slotHeight = coords.size.height.toFloat()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier
                .onSizeChanged { glyphHeight = it.height.toFloat() }
                .offset { IntOffset(0, dodge.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = { content() },
        )
    }
}

/**
 * 响应式读取左边缘 displayCutout 的垂直区间 [topPx, bottomPx]；无左边 cutout 时返回 null。
 *
 * 关键：两种横屏（ROTATION_90 ↔ ROTATION_270）互转时 [Configuration.orientation] 不变、窗口尺寸不变，
 * Compose 不会重组，故必须用 [DisplayManager.DisplayListener] 监听真实旋转来驱动重读；
 * 否则摄像头换边后 TAB 避让样式不刷新。
 */
@Composable
private fun rememberLeftCutoutBandPx(): Pair<Float, Float>? {
    val view = LocalView.current
    val context = LocalContext.current
    var rotation by remember { mutableIntStateOf(currentDisplayRotation(view)) }
    DisposableEffect(context) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                rotation = currentDisplayRotation(view)
            }
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
        }
        dm?.registerDisplayListener(listener, null)
        onDispose { dm?.unregisterDisplayListener(listener) }
    }
    // 旋转后 cutout/insets 异步到位，旋转变化后连续刷新若干帧重读
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(rotation) {
        repeat(8) {
            withFrameNanos { }
            tick++
        }
    }
    return remember(rotation, tick, view) { readLeftCutoutBand(view) }
}

private fun currentDisplayRotation(view: View): Int = view.display?.rotation ?: 0

// boundingRects（API 28）仅在下方 cutout 取得后调用，而 cutout 仅在 SDK >= P/Q 分支下非空，
// 运行期已完全受 Build.VERSION.SDK_INT 守卫，故抑制 lint 的 NewApi 误报。
@android.annotation.SuppressLint("NewApi")
private fun readLeftCutoutBand(view: View): Pair<Float, Float>? {
    // 优先用 Display.getCutout()（API 29+）：按当前旋转返回挖孔位置，不依赖 window insets 派发，
    // 兼容部分 OEM 横屏不通过 insets 上报长边挖孔的情况；回退到 rootWindowInsets。
    val cutout: android.view.DisplayCutout = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q ->
            view.display?.cutout ?: view.rootWindowInsets?.displayCutout
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P ->
            view.rootWindowInsets?.displayCutout
        else -> null
    } ?: return null
    val leftRect = cutout.boundingRects
        .filter { it.left <= 8 && it.height() > 0 && it.width() > 0 }
        .maxByOrNull { it.height() }
        ?: return null
    return leftRect.top.toFloat() to leftRect.bottom.toFloat()
}

@Composable
private fun AdaptiveTabUnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .height(18.dp)
            .width(18.dp)
            .unifiedAntiAliasedClip(RoundedCornerShape(9.dp))
            .background(Color(0xFFFA5151)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/** 当前窗口高度（dp）。 */
@Composable
private fun windowHeightDp(): Dp =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
