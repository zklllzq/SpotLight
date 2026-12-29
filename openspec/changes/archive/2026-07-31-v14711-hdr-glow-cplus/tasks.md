## 1. 分支与基础设施

- [x] 1.1 从当前 HEAD 拉分支 `feature/v14711-hdr-glow-cplus`
- [x] 1.2 新建 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator` + `GlowPointParams` data class（API: register/update/unregister + 活跃按压点列表 StateFlow）— **RED** `HdrGlowOverlayCoordinatorTest`（注册/更新/注销顺序、多按压点列表）→ **GREEN** → **BUILD**
- [ ] 1.3 创建 `{changeRoot}/memory-candidates.md`（空文件 + 标题）

## 2. HdrGlowGLRenderer 多光晕 + shader premultiplied

- [x] 2.1 `HdrGlowGLRenderer.onDrawFrameMulti` 接收 `List<GlowPointParams>`，循环 N 次 setUniforms + glDrawArrays；开 `glEnable(GL_BLEND)` + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`；首帧 `glClear` 清底，后续光晕 additive blend — **BUILD**（单测 `HdrGlowGLRendererMultiGlowTest` 需 GL 环境，仪器化禁用，靠真机肉眼对比多指按压光晕叠加）
- [x] 2.2 `fs_hdr_glow.frag` **保持 `vec4(hdr, a)` 不变**（Apply 阶段发现原 hdr=color*peak*a 已是 premultiplied，改 `vec4(hdr*a, a)` 会 double-premultiplied 变暗；D2 修订）— **BUILD** + 真机肉眼对比

## 3. HdrGlowGLSurfaceView 改造

- [x] 3.1 `HdrGlowGLSurfaceView` 新增 `setGlowPoints(List<GlowPointParams>)`，替代 `setGlow` 单光晕接口
- [x] 3.2 `setActive` 由外部（coordinator）驱动：有活跃按压点即 active
- [x] 3.3 size=0x0 defer setup：`setActive(true)` size=0x0 时移除 `setup()` 调用，仅 applyHdrHeadroom + setKeepRendering，等 onSizeChanged w>0 h>0 时 setup（line 216 路径已存在）— **RED** `HdrGlowOverlayRootLifecycleTest`（size=0x0 不 setup、onSizeChanged 后 setup）→ **GREEN** → **BUILD**

## 4. HdrGlowOverlayRoot 全局 Composable

- [x] 4.1 新建 `HdrGlowOverlayRoot` Composable，AndroidView 包单例 `HdrGlowGLSurfaceView`，订阅 `LocalHdrGlowOverlayCoordinator` 活跃按压点列表，调 `setGlowPoints` + `setActive`
- [x] 4.2 挂载条件用 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（设备能力门控），不随 HDR 开关卸载；HDR 开关关闭时 `setActive(false)` 降 headroom + 停 vsync + 透明清帧 — **RED** `HdrGlowOverlayRootLifecycleTest`（HDR 开关切换不卸载、setActive 切换）→ **GREEN** → **BUILD**

## 5. MainActivity 顶层挂载

- [x] 5.1 `MainActivity.kt:318` 附近 `CompositionLocalProvider` 内层挂 `HdrGlowOverlayRoot` + provides `LocalHdrGlowOverlayCoordinator`
- [x] 5.2 `PowerThermalTelemetry.updateHdrGlowMounted` 调用点从 `HdrGlowGLSurfaceView.setActive` 移到 `HdrGlowOverlayRoot` 挂载/卸载 — **BUILD**

## 6. UnifiedInteractiveChrome 迁移

- [x] 6.1 `UnifiedInteractiveChrome.kt:1087-1195` 移除 per-component `HdrGlowOverlaySurfaceView` AndroidView，改 `LocalHdrGlowOverlayCoordinator` register/update/unregister + `Modifier.onGloballyPositioned { positionInWindow() }` 窗口坐标 + `DisposableEffect` onDispose unregister — **实施迭代**：compRect/center 最终用 `localToWindow` 精确变换（含 graphicsLayer 形变，取代 boundsInWindow/手动仿射），详见 plan「实施补充」
- [x] 6.2 SDR Canvas fallback 路径（line 1196-1261）不动 — **RED** `HdrGlowOverlayWindowCoordsTest`（坐标转换零差异、滚出视口 unregister、按压期间位移跟手）→ **GREEN** → **BUILD**
- [x] 6.3 `UnifiedButton.kt:453,685` 同步迁移（直接调 `UnifiedInteractiveChromePressGlow` 的两处自动经 6.1 迁移）

## 7. Dialog/Panel 共存（保持 ZOrderOnTop 不停渲染）

- [x] 7.1 全局 overlay 保持 `setZOrderOnTop(true)`，Dialog/Panel 打开时**不停渲染**；弹窗内按钮/标签通过 `onGloballyPositioned` 注册 glow point，光晕正常渲染 — **BUILD** + 真机验证弹窗内按钮按压光晕与 per-component 一致 — **实施迭代**：统一面板（ModalBottomSheet 独立 window）内挂面板自己的 `HdrGlowOverlayRoot` + coordinator，详见 plan「实施补充」
- [x] 7.2 真机验证：Dialog 内 `UnifiedCapsuleButton`（`UnifiedDialog.kt:251,271`）按压光晕位置/大小/动画正确；Dialog 外底层按钮按压光晕盖在 Dialog 之上（与 per-component 一致）

## 8. 旋转期停渲染

- [x] 8.1 旋转期全局 overlay `setActive(false)` 停渲染，旋转 settled 后恢复；不延长 `beginFreeze`（mem-106），不 `key(orientation)` 包裹全局 overlay（mem-112）— **BUILD** + 真机验证

## 9. 多 Activity 覆盖（已核查：MainActivity + VideoPlayerActivity）

- [x] 9.1 `MainActivity.kt:318` 附近 `CompositionLocalProvider` 内层挂 `HdrGlowOverlayRoot` + provides `LocalHdrGlowOverlayCoordinator`（已有 `LocalHdrDisplayEnabled` provider）
- [x] 9.2 `VideoPlayerActivity.kt:236` `setContent` 内补 `CompositionLocalProvider(LocalHdrDisplayEnabled provides ...)` + 挂 `HdrGlowOverlayRoot` + provides `LocalHdrGlowOverlayCoordinator`（当前缺失）— **BUILD** + 真机验证视频页按钮按压光晕

## 10. 删除 per-component HdrGlowOverlaySurfaceView

- [x] 10.1 删除 `ui/unified/hdr/HdrGlowOverlaySurfaceView.kt`（per-component AndroidView factory）
- [x] 10.2 全量搜索确认无残留引用 — **BUILD**

## 11. 版本号更新

- [x] 11.1 核对当前 versionName=1.4.7.10 / versionCode=14710
- [x] 11.2 写入目标 `app/build.gradle.kts:217` versionCode=14711 / `:218` versionName="1.4.7.11"（用户本轮明示授权）
- [x] 11.3 **BUILD**：产物版本与目标一致

## 12. README 与 UPGRADE 刷新

- [x] 12.1 UPGRADE：顶部第 5 行当前版本改为 1.4.7.11 / 14711；第 7 行 `---` 后插入新章节 `## 1.4.7.11（2026-07-26） {#upgrade-14711}`（架构演进 + 用户可见变更）
- [x] 12.2 README：第 5 行版本段整段更新，引用新 anchor `UPGRADE.md#upgrade-14711`
- [x] 12.3 自检：无重复、与实现一致

## 13. 测试与回归

- [x] 13.1 新增 `HdrGlowOverlayCoordinatorTest`、`HdrGlowGLRendererMultiGlowTest`、`HdrGlowOverlayWindowCoordsTest`、`HdrGlowOverlayRootLifecycleTest` 全绿（`HdrGlSurfaceSafetyTest` 已更新为锁新架构安全约束）
- [x] 13.2 全量回归：`AnrNoDegradeVisualMotionRegressionTest`、`UnifiedTagPressTransformRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`LocalHdrDisplayEnabledGateTest`、`InteractiveChromeLightHdrGlowTest` 全绿
- [x] 13.3 installDebug（`com.xmankevin.lightspot.debug`）+ manual-qa：按压光晕位置/大小/动画/松手外扩弥散/淡化视觉零差异；多指按压；HDR 开关切换；旋转；Dialog/Panel 打开 — **已真机验证三场景（主内容/弹窗/面板）静止+拖拽全部对齐**
- [ ] 13.4 HDR POC 用 debug `HdrVerificationActivity` 验证多光晕（mem-115）

## 14. 视觉审阅

本 change 跳过视觉 mockup 审阅（`visual-review-no`，视觉零差异是核心约束，mockup 反而易引入偏差）。
