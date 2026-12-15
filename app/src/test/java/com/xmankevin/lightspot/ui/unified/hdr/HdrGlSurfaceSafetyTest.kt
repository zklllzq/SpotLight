package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HdrGlSurfaceSafetyTest {

    @Test
    fun `识别 SurfaceControl release 竞态 NPE`() {
        assertTrue(
            HdrGlSurfaceSafety.isSurfaceControlReleaseRace(
                NullPointerException(
                    "mNativeObject of Surface(name=<released>)/@0xb15da73 is null. Have you called release() already?",
                ),
            ),
        )
    }

    @Test
    fun `其它 NPE 不吞`() {
        assertFalse(
            HdrGlSurfaceSafety.isSurfaceControlReleaseRace(NullPointerException("something else")),
        )
        assertFalse(
            HdrGlSurfaceSafety.isSurfaceControlReleaseRace(IllegalStateException("Have you called release() already?")),
        )
    }

    @Test
    fun `分割线拖动须推迟 setFixedSize`() {
        assertTrue(HdrGlSurfaceSafety.shouldDeferHdrSurfaceSizeStabilize(true))
        assertFalse(HdrGlSurfaceSafety.shouldDeferHdrSurfaceSizeStabilize(false))
        assertTrue(HdrGlSurfaceSafety.shouldDeferHdrSurfaceSizeStabilize(false, listScrollInProgress = true))
        assertTrue(shouldFreezeHdrSurfaceLayout(true))
        assertFalse(shouldFreezeHdrSurfaceLayout(false))
        val safetySrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlSurfaceSafety.kt",
        ).let { f ->
            if (f.isFile) f.readCode()
            else SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlSurfaceSafety.kt").readCode()
        }
        assertTrue(
            "须读注入的分割线拖动会话（setPaneDragInProgressSource）推迟 SC 重建",
            safetySrc.hasCode("isPaneDragInProgress()") &&
                safetySrc.hasCode("fun setPaneDragInProgressSource(") &&
                safetySrc.hasCode("shouldDeferHdrSurfaceSizeStabilize"),
        )
        assertFalse(
            "View 层禁止直读进程级 AdaptivePaneDragSession（须由 Compose 侧经 LocalAdaptivePaneDrag 注入）",
            safetySrc.hasCode("AdaptivePaneDragSession.inProgress()"),
        )
        assertTrue(
            "列表滑动/回顶须推迟 setFixedSize（本栏 hostListScroll + BackToTopScrollGuard）",
            safetySrc.hasCode("hostListScrollInProgress.get()") &&
                safetySrc.hasCode("BackToTopScrollGuard.isInProgress()"),
        )
        assertFalse(
            "禁止全局 ListScrollSession 误推迟邻栏 Surface",
            safetySrc.hasCode("ListScrollSession.inProgress()"),
        )
        assertFalse(
            "松手不得再 flush setFixedSize（会闪空）",
            safetySrc.hasCode("flushAfterPaneResize"),
        )
        val surfaceSrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrImageSurfaceView.kt",
        ).let { f ->
            if (f.isFile) f.readCode()
            else SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrImageSurfaceView.kt").readCode()
        }
        assertTrue(
            "layout freeze 仅分割线拖动；禁止列表滑动 scale（回顶实况形变）",
            surfaceSrc.hasText("仅分割线拖动冻结") ||
                (surfaceSrc.hasCode("shouldFreezeHdrSurfaceLayout(paneDrag.inProgress())") &&
                    !surfaceSrc.let { KotlinAst.functionTail(it, "hdrImageSurfaceLayoutFreeze") }
                        .hasCode("ListScrollSession")),
        )
        assertFalse(
            "竖屏资讯列表不得空闲占满屏 HardwareBuffer",
            HdrGlSurfaceSafety.shouldIdleWarmupHdrGlowGl(1440, 3168),
        )
        assertTrue(
            "横屏大屏仍可空闲预热（分割线），但不得当作首次消散就绪",
            HdrGlSurfaceSafety.shouldIdleWarmupHdrGlowGl(2520, 1680),
        )
    }

    @Test
    fun `光晕空闲降 headroom 且禁止 idle teardown GL`() {
        val glowSrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowGLSurfaceView.kt",
        ).readCode()
        assertTrue(
            "空闲须降层 headroom + 停 vsync",
            glowSrc.hasCode("applyLayerHdr") &&
                glowSrc.hasCode("HdrGlowLayerHdr") &&
                com.xmankevin.lightspot.test.guard.SourceGuard.read("ui/business/HdrLayerControllerGlowLayerHdr.kt")
                    .hasCode("HdrLayerController()") &&
                glowSrc.hasCode("fun setActive") &&
                com.xmankevin.lightspot.test.guard.SourceGuard.readRaw("ui/unified/hdr/HdrGlowGLSurfaceView.kt").contains("不 teardown GL"),
        )
        assertFalse(
            "光晕 overlay 禁止 View/Window 级 setDesiredHdrHeadroom（按压 4↔1 会整页闪）",
            glowSrc.hasCode("setDesiredHdrHeadroom"),
        )
        assertFalse(
            "光晕 overlay 禁止旧的 View.applyHdrHeadroom",
            glowSrc.hasCode("applyHdrHeadroom"),
        )
        assertFalse(
            "禁止空闲 teardown GL 后再 setup（已导致 HardwareBuffer/系统崩溃）",
            glowSrc.hasCode("idle teardown GL") || glowSrc.hasCode("idleTeardownRunnable"),
        )
        assertTrue(
            "render 前须校验宽高>0",
            glowSrc.hasCode("width <= 0 || height <= 0"),
        )
        assertTrue(
            "keepRendering 续绘时 setGlowPoints 不得再 requestRender（BufferPool 会把光晕卡住）",
            glowSrc.hasCode("if (!keepRendering) requestRenderSafe()"),
        )
        assertTrue(
            "GL render 须 in-flight 合并",
            glowSrc.hasCode("renderInFlight"),
        )
        val drawComplete = KotlinAst.functionTail(glowSrc, "onDrawComplete")
        assertTrue(
            "出帧调度状态只在主线程读写：GL 线程回调只投递完成，不得直接续绘或改 in-flight",
            drawComplete.hasCode("post(renderCompleteRunnable)") &&
                !drawComplete.hasCode("requestRenderSafe()") &&
                !drawComplete.hasCode("renderInFlight = false"),
        )
        assertFalse(
            "光晕禁止 60Hz 隔帧地板（高刷屏会当成掉帧）",
            glowSrc.hasCode("shouldThrottleHdrGlowRender"),
        )
        assertTrue(
            "横屏可空闲预热 GL；首次消散须等可见光晕帧，不得把透明预热当就绪",
            glowSrc.hasCode("ensureGlReady") &&
                glowSrc.hasCode("shouldIdleWarmupHdrGlowGl") &&
                glowSrc.hasCode("onFirstGlowPresented"),
        )
        val physicsSrc = SourceGuard.read("ui/unified/chrome/UnifiedInteractiveChromePhysics.kt")
        assertFalse(
            "禁止按满光晕干等首帧（白耗 headroom/续绘）",
            physicsSrc.hasCode("holdForFirstHdrFrame") ||
                physicsSrc.hasCode("HdrGlowFirstPresentation"),
        )
        assertTrue(
            "首次消散时钟须等可见光晕帧，横竖屏/父子级同一条",
            physicsSrc.hasCode("HdrGlowGlPrepare.shouldDeferReleaseClock") &&
                physicsSrc.hasCode("awaitingFirstGlowPresentation"),
        )
        val chromeSrc = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(
            "全局 overlay：PressGlow 经 LocalHdrGlowOverlayCoordinator 注册 + localToWindow 精确变换 compRect/center",
            chromeSrc.hasCode("LocalHdrGlowOverlayCoordinator") &&
                chromeSrc.hasCode("localToWindow"),
        )
        val overlayRootSrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrGlowOverlayRoot.kt",
        ).readCode()
        val overlayApi34 = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(overlayRootSrc, "HdrGlowOverlayRootApi34")
        assertTrue(
            "全局 overlay 常驻不随 HDR 开关卸载（避免 setup→teardown→setup snapalloc 崩溃）：HDR 门只驱动 setActive",
            !Regex("""if\s*\([^)]*(hdrGate|hdrDisplayEnabled)""").containsMatchIn(overlayApi34) &&
                overlayApi34.hasCode("val active = hdrGate &&") &&
                overlayApi34.hasCode("sv.setActive(active)"),
        )
        val imageSrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrImageSurfaceView.kt",
        ).readCode()
        assertTrue(
            "隐藏窗格须卸 SurfaceView，避免打孔穿到其它 TAB",
            imageSrc.hasCode("shouldAttachHdrImageSurfaceView") &&
                imageSrc.hasCode("LocalPaneActive"),
        )
        assertFalse(shouldAttachHdrImageSurfaceView(paneActive = false, sdkInt = 34))
        assertTrue(shouldAttachHdrImageSurfaceView(paneActive = true, sdkInt = 34))
        assertFalse(shouldAttachHdrImageSurfaceView(paneActive = true, sdkInt = 33))
        assertFalse(
            "面板 / 弹窗背后：页面整体被糊，HDR 图须改软件图随页面一起糊",
            shouldAttachHdrImageSurfaceView(paneActive = true, sdkInt = 34, behindOverlay = true),
        )
        assertFalse(
            "横屏切 TAB 整栏横移期间：表面不跟横移，须软件图，停稳再挂",
            shouldAttachHdrImageSurfaceView(paneActive = true, sdkInt = 34, columnTraveling = true),
        )
        assertTrue(
            "横移状态须读栏目横移信号",
            imageSrc.hasCode("LocalFluxColumnTraveling.current"),
        )
        assertTrue(
            "切走 TAB / 横移 / 进浮层 / 返回上级页收回卸表面：都先停帧等盖图上屏，否则表面先销毁、闪一帧黑底",
            shouldHoldHdrSurfaceForCover(paneActive = false, pageSettled = true, behindOverlay = false, columnTraveling = false) &&
                shouldHoldHdrSurfaceForCover(paneActive = true, pageSettled = true, behindOverlay = false, columnTraveling = true) &&
                shouldHoldHdrSurfaceForCover(paneActive = true, pageSettled = true, behindOverlay = true, columnTraveling = false) &&
                shouldHoldHdrSurfaceForCover(paneActive = true, pageSettled = false, behindOverlay = false, columnTraveling = false),
        )
        assertFalse(
            "贴满且在场时不停帧（本来就挂着表面）",
            shouldHoldHdrSurfaceForCover(paneActive = true, pageSettled = true, behindOverlay = false, columnTraveling = false),
        )
        assertTrue(
            "停帧期间本 View 不画，表面随盖图同一帧撤下，收回时不露未缩放挖洞框",
            imageSrc.hasCode("drawWithContent { if (!forceCover) drawContent() }"),
        )
        assertTrue(
            "背后状态须读浮层会话门闩",
            imageSrc.hasCode("LocalOverlayBackdropHost.current?.overlaySessionActive?.value == true"),
        )
        assertTrue(
            "进浮层：盖图上屏后再卸表面（否则露一帧黑底）；每次挂表面：首帧后盖图渐隐（否则亮度跳变）",
            imageSrc.hasCode("repeat(HdrSurfaceDetachCoverFrames)") &&
                imageSrc.hasCode("forceCover = !attach") &&
                imageSrc.hasCode("coverAlpha.animateTo("),
        )
        assertTrue(
            "HDR 图须本地 UltraHdr 直挂；禁止 softRemount/门控改画质；禁止根级 Overlay；竖屏不得无条件 freeze+scale",
            imageSrc.hasCode("UltraHdrGLSurfaceView") &&
                imageSrc.hasCode("AndroidView") &&
                imageSrc.hasCode("hdrImageSurfaceLayoutFreeze") &&
                imageSrc.hasCode("shouldFreezeHdrSurfaceLayout") &&
                imageSrc.hasCode("LocalAdaptivePaneDrag.current") &&
                imageSrc.hasCode("paneDrag.inProgress()") &&
                imageSrc.hasCode("setPaneDragInProgressSource(paneDrag::inProgress)") &&
                !imageSrc.hasCode("AdaptivePaneDragSession.inProgress()") &&
                !imageSrc.hasCode("HdrOrientationRemountGate") &&
                !imageSrc.hasCode("softRemount") &&
                !imageSrc.hasCode("softRevealFromSdr") &&
                !imageSrc.hasCode("LocalHdrImageSurfaceSlotRegistry"),
        )
        val overlaySrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/HdrImageSurfaceOverlay.kt",
        ).readCode()
        assertTrue(
            "根级 Overlay 渲染路径已撤回（仅透传 content）",
            overlaySrc.hasCode("content()") &&
                !overlaySrc.hasCode("UltraHdrGLSurfaceView"),
        )
        val ultraSrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/unified/hdr/UltraHdrGLSurfaceView.kt",
        ).readCode()
        assertTrue(
            "UltraHdr 画质路径冻结：headroom + extended brightness；禁止 soft/INVISIBLE/SC alpha 淡入",
            ultraSrc.hasCode("setDesiredHdrHeadroom") &&
                ultraSrc.hasCode("setExtendedRangeBrightness") &&
                !ultraSrc.hasCode("softRevealFromSdr") &&
                !ultraSrc.hasCode("startSdrToHdrFade") &&
                !ultraSrc.hasCode("SDR_TO_HDR_FADE_MS") &&
                !ultraSrc.hasCode("trySetupWhenSized"),
        )
        val verifySrc = File(
            "src/main/java/com/xmankevin/lightspot/ui/screens/debug/HdrVerificationScreen.kt",
        ).readCode()
        assertTrue(
            "验证页按压光晕须走 UnifiedInteractiveChromeHost，禁止直调 HdrGlowOverlaySurfaceView",
            verifySrc.hasCode("UnifiedInteractiveChromeHost") &&
                verifySrc.hasCode("HdrVerificationPressGlowChromeTuning") &&
                !verifySrc.hasCode("HdrGlowOverlaySurfaceView"),
        )
        assertTrue(
            "验证页滚动唯一真源为导航所有者进程内 Store：rememberShellColumnScroll(AppShellScrollKeys.HDR_VERIFICATION, navVm.scrollStore)",
            verifySrc.hasCode("rememberShellColumnScroll(AppShellScrollKeys.HDR_VERIFICATION, navVm.scrollStore)") &&
                verifySrc.hasCode("AppShellScrollKeys.HDR_VERIFICATION") &&
                verifySrc.hasCode("AppShellNavigationViewModel = viewModel()") &&
                !verifySrc.hasCode("scrollContentReady") &&
                !verifySrc.hasCode("HdrVerificationScrollKey"),
        )
        assertFalse(
            "验证页不得再走进程级 Preserver 双轨（SyncScrollStateWithRotationPreserver / rememberPreserverBackedScrollState / rememberSaveable）",
            verifySrc.hasCode("SyncScrollStateWithRotationPreserver") ||
                verifySrc.hasCode("rememberPreserverBackedScrollState") ||
                verifySrc.hasCode("rememberSaveable") ||
                verifySrc.hasCode("scrollPx"),
        )
        assertFalse(
            "整页 alpha=0 滚动对齐会连带 HDR SurfaceView 显隐闪黑",
            verifySrc.hasCode("alpha = 0f") || verifySrc.hasCode("alpha=0"),
        )
        assertTrue(
            "验证卡须 peek HD 缓存，避免横竖 remount 重解码闪",
            verifySrc.hasCode("peekArticleImageHdBitmap"),
        )
        assertFalse(
            "Preserver 滚动双轨 helper 已删除，不得回归",
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/adaptive/SyncScrollStateWithRotationPreserver.kt").exists() ||
                SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/adaptive/SyncScrollStateWithRotationPreserver.kt").exists(),
        )
        val scrollStatesSrc = SourceGuard.read("ui/adaptive/AdaptivePaneScrollStates.kt")
        assertTrue(
            "栏目 ScrollState / LazyListState 由 AppShellScrollStore 恢复并 snapshotFlow 回写",
            scrollStatesSrc.hasCode("fun rememberShellColumnScroll") &&
                scrollStatesSrc.hasCode("fun rememberShellLazyScroll") &&
                scrollStatesSrc.hasCode("store.putColumnPx(key, it, epoch)"),
        )
    }
}
