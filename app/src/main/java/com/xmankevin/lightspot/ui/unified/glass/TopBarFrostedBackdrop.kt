package com.xmankevin.lightspot.ui.unified.glass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import android.content.res.Configuration
import android.os.SystemClock
import com.xmankevin.lightspot.ui.adaptive.extendListViewportUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.insetStartUnderNavigationRail
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.LocalFluxGrowSettled
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSiblingHost
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleOwner
import com.xmankevin.lightspot.ui.unified.hdr.reportHdrSampleBackdropOrigin
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlassSampleSlotRegistry
import com.xmankevin.lightspot.ui.unified.hdr.LocalHdrGlassSampleSlotRegistry
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

import com.xmankevin.lightspot.ui.unified.LocalFrostedBackplateAlpha
import com.xmankevin.lightspot.ui.unified.chrome.FrostedChromeBlurRadius
import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.fade.LocalPageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.fade.LocalPageBottomEdgeFadeStore
import com.xmankevin.lightspot.ui.unified.fade.PageBottomEdgeFadeHeight
import com.xmankevin.lightspot.ui.unified.fade.PageBottomEdgeFadeOverlay
import com.xmankevin.lightspot.ui.unified.fade.PageBottomEdgeFadeStore
import com.xmankevin.lightspot.ui.unified.observe.unifiedChromeOcclusion
/** 跨旋转/重挂保留顶栏测量高度，避免重挂首帧归 0 导致内容区闪上移。按 orientation 缓存历史值。 */
private val topBarHeightByOrientation = mutableStateMapOf<Int, Dp>()
/** 最近一次顶栏测量值（不分方向），用于某方向首次旋转无历史时的兜底。 */
private var lastMeasuredTopBarHeight: Dp = 0.dp

/** 设置子页 / 播客列表：顶栏底至首项内容间距。 */
val SettingsSubpageFirstContentTopGap = 16.dp

/** 标记当前 Composable 位于 Dialog / Panel overlay 内（供 chrome 回退与采样链判定）。 */
val LocalOverlayChromeHost = compositionLocalOf { false }

/**
 * 浮层背板方案 C 风格（Panel / Dialog）：纵向渐隐 scrim 须与 [UnifiedOverlayGlassBackground] 同源缩放。
 * 由 [UnifiedOverlayChromeScope] / 面板注入；默认 Dialog。
 */
internal val LocalOverlayGlassStyle =
    compositionLocalOf { LiquidGlassSolutionCStyle.Dialog }

/**
 * 标记当前 Composable 位于页内 [layerBackdrop] 子树内。
 * 此区域内禁止对同源 Backdrop 自采样；标签占位层仅 scrim，blur 走根级按压浮层。
 */
val LocalInsidePageHazeSource = compositionLocalOf { false }

internal val LocalTopBarChipEdgeFadeColor = compositionLocalOf<androidx.compose.ui.graphics.Color?> { null }

/** 非 null 时表示位于 [UnifiedTopBar] 内；Unified*Button frosted 底色读此 alpha。 */
internal val LocalTopBarButtonFrostedScrim = compositionLocalOf<Float?> { null }

/**
 * 标记当前 Composable 位于 [UnifiedCard] / [UnifiedCardContainer] 内。
 * 卡内按钮走方案 C 材质、不 live 采样。
 */
internal val LocalOnUnifiedCard = compositionLocalOf { false }

/**
 * 卡片点击闸：子级统一按钮消费点击后短暂抑制卡片 [onClick]，
 * 防止 pointer 未及时 consume 时卡片与按钮双响。
 *
 * @param nowMs 可注入时钟（JVM 单测用 [System.currentTimeMillis]；运行时默认 [SystemClock.uptimeMillis]）。
 */
@Stable
class UnifiedCardClickGate(
    private val nowMs: () -> Long = { SystemClock.uptimeMillis() },
) {
    @Volatile
    private var suppressUntilUptimeMs: Long = 0L

    fun suppress(durationMs: Long = UnifiedCardChildClickSuppressMs) {
        suppressUntilUptimeMs = nowMs() + durationMs
    }

    fun shouldAllowClick(): Boolean = nowMs() >= suppressUntilUptimeMs
}

/** 子控件点击后抑制父卡片 onClick 的默认窗口（覆盖按钮/卡片各自 ~28ms 延迟）。 */
const val UnifiedCardChildClickSuppressMs = 80L

/**
 * 子控件按下后抑制父卡长按的余量：须盖住 [ViewConfiguration.longPressTimeoutMillis]，
 * 否则「前往」等按钮长按会在 ~400ms 时误触发卡片编辑模式（仅 80ms 门闩不够）。
 */
const val UnifiedCardChildLongPressSuppressPaddingMs = 120L

val LocalUnifiedCardClickGate = compositionLocalOf<UnifiedCardClickGate?> { null }

@Composable
fun topBarChipEdgeFadeBackgroundColor(
    barColor: androidx.compose.ui.graphics.Color? = null,
    backgroundColorOverride: androidx.compose.ui.graphics.Color? = null,
): androidx.compose.ui.graphics.Color {
    backgroundColorOverride?.let { return it }
    LocalTopBarChipEdgeFadeColor.current?.let { return it }
    return barColor ?: frostedChromeBarColor()
}

/** 顶栏第二行：Menu 已采全页 Backdrop（含筛选行），无需再挂采样源。 */
@Composable
internal fun TopBarSecondaryRowHazeCapture(content: @Composable () -> Unit) {
    content()
}

@Composable
internal fun ReportAdaptiveShellChrome(
    blendWithNavigationRail: Boolean,
    measuredTopBarHeight: Dp,
    enabled: Boolean = true,
) {
    val shellChrome = LocalAdaptiveShellChromeState.current ?: return
    val orientation = LocalConfiguration.current.orientation
    SideEffect {
        if (!enabled) return@SideEffect
        shellChrome.blendTopBarWithNavigationRail = blendWithNavigationRail
        shellChrome.measuredTopBarHeight = measuredTopBarHeight
        shellChrome.chromeOrientation = orientation
    }
    // 旋转离开横屏时须清掉 blend 标记，避免其它 chrome 仍按父子级布局读残留状态
    DisposableEffect(enabled, blendWithNavigationRail, shellChrome) {
        onDispose {
            if (!enabled) return@onDispose
            if (shellChrome.blendTopBarWithNavigationRail == blendWithNavigationRail) {
                shellChrome.blendTopBarWithNavigationRail = false
            }
        }
    }
}

/**
 * 可滚内容 + 浮层顶栏。
 * - 顶栏玻璃源挂在**列表节点** [layerBackdrop]。
 * - 双 Backdrop：
 *   - [LocalTopBarBackdrop]：列表节点 → 顶栏玻璃采样（无自采样）
 *   - [LocalTopBarMenuSampleBackdrop] / shell.activeTopBarBackdrop：列表 + **顶栏 chrome**
 *     （不含回到顶部等浮动按压层）。须常挂 [layerBackdrop]，禁止按菜单开合增删
 *     （页树读 overlay entry 会与 [UnifiedMenu] publish 互踢，外面点不收菜单）。
 * - 顶栏条在 [overlayContent]（与 Tab/子页 slide 同步）；回顶等浮动层在 [floatingOverlayContent] portal。
 * - 浮动 overlay（回顶等 OuterTransform）必须在 menuSample [layerBackdrop] **外**，
 *   禁止与列表内 HDR SurfaceView 同树按压重录导致 Surface 内容跟手形变。
 * - 禁止整栏/玻璃层水平 frostedDrawExtend（会跨分割线 / 侧栏）。
 * - 采样源仅在**顶边**加不透明垫条（[offset] 上移，不改内容布局），供状态栏上沿 blur。
 * - 贴侧栏 / 分割线：顶栏**只采本栏** [LocalTopBarBackdrop]；blur 用 Mirror（不越界）。
 * - 横屏父栏顶板伸进 Rail 时，list 采样源同步伸进 Rail（内层 start padding 保住内容原点），
 *   避免伸板在内容左缘吃到 pageBg 垫色竖条。
 * - 1.4.7.02：移除 L 形 chrome；顶栏与 NavigationRail 独立 frosted。
 */
@Composable
fun TopBarFrostedBackdropHost(
    modifier: Modifier = Modifier,
    blendWithNavigationRail: Boolean = false,
    measuredTopBarHeight: Dp = 0.dp,
    reportShellChrome: Boolean = true,
    backgroundContent: @Composable () -> Unit,
    /**
     * 顶栏等须进入 Menu 采样源的 chrome（仍在 menuSample [layerBackdrop] 内）。
     * 兼容旧调用：若 [floatingOverlayContent] 为 null，则整段 [overlayContent] 作 chrome。
     */
    overlayContent: @Composable BoxScope.() -> Unit,
    /**
     * 回到顶部等按压形变浮动层：挂在 menuSample [layerBackdrop] **外**。
     * null = 不拆分。
     */
    floatingOverlayContent: (@Composable BoxScope.() -> Unit)? = null,
    backplateAlpha: Float = 1f,
) {
    ReportAdaptiveShellChrome(
        blendWithNavigationRail = blendWithNavigationRail,
        measuredTopBarHeight = measuredTopBarHeight,
        enabled = reportShellChrome,
    )
    val orientation = LocalConfiguration.current.orientation
    // configChanges 旋转不重建 Activity：Backdrop 跨旋转保留（旧实例已就绪），
    // 旋转后下一帧自动采新布局坐标；避免 key(orientation) 重建导致的「首帧空底板」。
    val pageBg = contentAreaBackground()
    val pageBottomFade = remember { PageBottomEdgeFadeStore() }
    val pageBottomClearance = if (pageBottomFade.overflows) PageBottomEdgeFadeHeight else 0.dp
    // 列表区：供顶栏玻璃（顶栏在本源外，不自采样）。
    // **物理必需**：顶栏不能采含自身的源，故无法与脚手架全页 Backdrop 合并。
    val listBackdrop = rememberLayerBackdrop {
        drawRect(pageBg)
        drawContent()
    }
    // Menu 采样源 = 脚手架全页 [LocalPageContentBackdrop]（已含列表 + 顶栏 chrome）。
    // Menu 在 Activity overlay 层、位于全页源之外 → 可直采，无需每屏再录一份 menuSampleBackdrop。
    val pageContentBackdrop = LocalPageContentBackdrop.current
    val shellChrome = LocalAdaptiveShellChromeState.current

    SideEffect {
        if (reportShellChrome) {
            shellChrome?.activeTopBarBackdrop = pageContentBackdrop
            shellChrome?.chromeOrientation = orientation
        }
    }
    DisposableEffect(pageContentBackdrop, shellChrome) {
        onDispose {
            if (shellChrome != null && shellChrome.activeTopBarBackdrop === pageContentBackdrop) {
                shellChrome.activeTopBarBackdrop = null
            }
        }
    }

    // 优先用页级 registry（AdaptiveScaffold / Portrait Host），使层外回顶玻璃能 withHdrGlassSampleBackdrops
    val hdrSlotRegistry = LocalHdrGlassSampleSlotRegistry.current
        ?: remember { HdrGlassSampleSlotRegistry() }
    // 本页记号：页内 HDR 图登记时带上，页底替身只画本页的图（登记表多页共用）
    val hdrSampleOwner = remember { Any() }
    CompositionLocalProvider(
        LocalHdrGlassSampleOwner provides hdrSampleOwner,
        LocalTopBarBackdrop provides listBackdrop,
        LocalTopBarMenuSampleBackdrop provides pageContentBackdrop,
        LocalFrostedBackplateAlpha provides backplateAlpha,
        LocalHdrGlassSampleSlotRegistry provides hdrSlotRegistry,
        LocalPageBottomEdgeFadeStore provides pageBottomFade,
        LocalPageBottomEdgeClearance provides pageBottomClearance,
    ) {
        val growSettled = LocalFluxGrowSettled.current
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { clip = !growSettled() },
        ) {
            // 列表 + 顶栏 chrome 容器：不再自建 Menu 采样源（改采脚手架全页 Backdrop）；
            // 浮动按压层仍在本容器外（见 floatingOverlayContent）。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = false },
            ) {
                // HDR 采样兄弟层（挖洞树外），须在列表 layerBackdrop 之下
                HdrGlassSampleSiblingHost(
                    owner = hdrSampleOwner,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(0f),
                )
                CompositionLocalProvider(
                    LocalInsidePageHazeSource provides true,
                    // 列表区：禁止自采 listBackdrop（同源环）；overlay 顶栏不在此标记下
                    LocalInsideTopBarBackdropSource provides true,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { clip = false },
                    ) {
                        // 顶边不透明垫条：仅 offset 画出 layout，**禁止** padding/加高撑内容区。
                        // 供顶栏玻璃在状态栏上沿采样；须盖住伸进 Rail 的整宽。
                        val density = LocalDensity.current
                        val statusBarTopDp = with(density) {
                            WindowInsets.statusBars.getTop(this).toDp()
                        }
                        val topSamplePad = statusBarTopDp + FrostedChromeBlurRadius
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1f)
                                .graphicsLayer { clip = false }
                                // 顶板伸进 Rail 时采样源必须同宽同原点，否则内容左缘会吃 pageBg 垫色竖条。
                                .extendListViewportUnderNavigationRail(blendWithNavigationRail)
                                .background(pageBg)
                                .reportHdrSampleBackdropOrigin(listBackdrop)
                                .layerBackdrop(listBackdrop),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(topSamplePad)
                                    .offset(y = -topSamplePad)
                                    .background(glassSampleEdgeColor()),
                            )
                            // 子树仍按内容栏宽测，原点与未伸板时一致；
                            // 列表自己的 under-rail 伸视口画进外层左侧，被 listBackdrop 录到。
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .insetStartUnderNavigationRail(blendWithNavigationRail),
                            ) {
                                backgroundContent()
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { clip = false }
                        .zIndex(2f),
                ) {
                    // 顶栏在列表 layerBackdrop 外，采 [LocalTopBarBackdrop]（list 源）。
                    // 脚手架虽把整页标 InsidePage，此处必须 false，否则顶栏/筛选标签
                    // 被 UnifiedChromeGlassBackground 掐成自采样熔断。
                    CompositionLocalProvider(LocalInsidePageHazeSource provides false) {
                        overlayContent()
                        if (pageBottomFade.overflows) {
                            PageBottomEdgeFadeOverlay(
                                color = pageBg,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
            if (floatingOverlayContent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { clip = false }
                        .zIndex(3f),
                ) {
                    CompositionLocalProvider(LocalInsidePageHazeSource provides false) {
                        floatingOverlayContent()
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedTopBarPageShell(
    modifier: Modifier = Modifier,
    blendWithNavigationRail: Boolean = false,
    reportShellChrome: Boolean = true,
    /** false 时不绘制顶栏（下级全屏盖住列表时须 false，避免双层顶栏）。 */
    topBarVisible: Boolean = true,
    onTopBarHeightMeasured: (Dp) -> Unit = {},
    topBar: @Composable () -> Unit,
    overlay: @Composable BoxScope.(topBarHeight: Dp) -> Unit = {},
    /** 铺在顶栏后面的整页层，和顶栏同一采样外的盒子里，顶栏按钮盖在它上面。 */
    behindChrome: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable (topBarHeight: Dp) -> Unit,
    backplateAlpha: Float = 1f,
) {
    // 跨旋转/重挂保留顶栏高度：按 orientation 缓存历史值，无历史时取最近一次测量值兜底，
    // 避免重挂首帧 topBarHeight 归 0 导致内容区闪上移。
    val orientation = LocalConfiguration.current.orientation
    val initialHeight = topBarHeightByOrientation[orientation] ?: lastMeasuredTopBarHeight
    var topBarHeight by remember { mutableStateOf(initialHeight) }
    val density = LocalDensity.current
    TopBarFrostedBackdropHost(
        modifier = modifier,
        blendWithNavigationRail = blendWithNavigationRail,
        measuredTopBarHeight = topBarHeight,
        reportShellChrome = reportShellChrome,
        backplateAlpha = backplateAlpha,
        backgroundContent = { content(topBarHeight) },
        overlayContent = {
            if (behindChrome != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(0f),
                    content = behindChrome,
                )
            }
            if (topBarVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer { clip = false }
                        .zIndex(1f)
                        .unifiedChromeOcclusion("top_bar")
                        .onGloballyPositioned { coordinates ->
                            val h = with(density) { coordinates.size.height.toDp() }
                            if (h > 0.dp) {
                                topBarHeight = h
                                topBarHeightByOrientation[orientation] = h
                                lastMeasuredTopBarHeight = h
                                onTopBarHeightMeasured(h)
                            }
                        },
                ) {
                    topBar()
                }
            }
        },
        floatingOverlayContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f),
            ) {
                overlay(topBarHeight)
            }
        },
    )
}

/**
 * 顶栏背板 alpha：1.4.7.04 起底板常显（不再随内容上划 16dp 阈值淡入）；保留签名以兼容调用点。
 */
@Composable
fun topBarBackplateAlpha(contentOffsetPx: Int, thresholdPx: Int): Float = 1f

/** 16dp 阈值转 px（配合 [topBarBackplateAlpha]）。 */
@Composable
fun topBarBackplateThresholdPx(): Int = with(LocalDensity.current) { 16.dp.roundToPx() }
