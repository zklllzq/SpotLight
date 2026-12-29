## Why

按压 HDR 光晕当前是 per-component `HdrGlowOverlaySurfaceView`（每个按压组件实例各挂一个 `HdrGlowGLSurfaceView`），每个实例首次按压各自 `setup()` 创建 `GLRenderer` + `GLFrameBufferRenderer` + EGL context + HardwareBuffer，N 份 GL 资源累积；`hdrGlowSurfaceMounted` 永不重置致 View 壳常驻；size=0x0 仍 setup 产生 1x1 废品 frame buffer。多按钮按压场景 GPU 资源与发热累积。本 change 把 N 份 GL 资源收敛为 1 份全局单例 overlay + 多光晕渲染，视觉/动效零差异，大幅降耗、降发热。

## What Changes

- 新增全局单例 `HdrGlowOverlayRoot` Composable，AndroidView 包一个 `HdrGlowGLSurfaceView`，挂 MainActivity 等有按压光晕的 Activity 顶层，覆盖全窗口。
- 新增 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator`：按压组件经 `onGloballyPositioned` 拿窗口坐标 register/update/unregister 按压点；`DisposableEffect` onDispose unregister（滚出视口清理）。
- `HdrGlowGLRenderer.onDrawFrame` 改为接收 `List<GlowPointParams>` 循环 N 次 draw；开 `GL_BLEND` + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`；shader 输出改 premultiplied `vec4(hdr*a, a)`；多光晕 additive blend 自然叠加。
- `HdrGlowGLSurfaceView` 改 `setGlowPoints(List<GlowPointParams>)`；`setActive` 由 coordinator 驱动（有活跃按压点即 active）；size=0x0 defer setup（方案 A 并入，移除 size=0x0 分支的 setup 调用，仅 applyHdrHeadroom + setKeepRendering，onSizeChanged 路径已存在）。
- `UnifiedInteractiveChrome.kt:1087-1195` 移除 per-component `HdrGlowOverlaySurfaceView` AndroidView，改 coordinator register/update/unregister + `onGloballyPositioned` 窗口坐标；SDR Canvas fallback 路径不动。
- `MainActivity.kt:318` 附近 + 其他有按压光晕的 Activity 顶层挂 `HdrGlowOverlayRoot` + provides `LocalHdrGlowOverlayCoordinator`。
- `PowerThermalTelemetry.updateHdrGlowMounted` 调用点从 `HdrGlowGLSurfaceView.setActive` 移到 `HdrGlowOverlayRoot` 挂载/卸载。
- 删除 per-component `HdrGlowOverlaySurfaceView` Composable。
- HDR 开关切换时全局 overlay **不卸载**（避免 setup→teardown→setup snapalloc 崩溃路径），`setActive(false)` 降 headroom + 停 vsync + 透明清帧。
- Dialog/Panel 打开时全局 overlay `setActive(false)` 停渲染 + 透明清帧（避免 ZOrderOnTop 遮挡弹窗），或改 `setZOrderMediaOverlay`（真机验证选定）。
- 旋转期全局 overlay `setActive(false)` 停渲染，旋转 settled 后恢复，不延长 `beginFreeze`（mem-106/112）。
- 版本号 1.4.7.10 → 1.4.7.11（versionCode 14710 → 14711，用户本轮明示授权）。
- README + UPGRADE 同步刷新。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `hdr-display`: 按压光晕从 per-component `HdrGlowOverlaySurfaceView` 改全局单例 `HdrGlowOverlayRoot` + 多光晕渲染；HDR 开关关闭时全局 overlay View 常驻但停渲染（spec "不创建任何 HDR overlay SurfaceView" 解读为"不激活 HDR 渲染"非"不挂 View"）；HDR glow idle telemetry 从 per-instance setActive 改全局 overlay 挂载/卸载；多 Activity 各自挂全局 overlay。

## Impact

- 代码：
  - 新建 `ui/unified/hdr/HdrGlowOverlayCoordinator.kt`、`ui/unified/hdr/HdrGlowOverlayRoot.kt`
  - 改 `ui/unified/hdr/HdrGlowGLRenderer.kt`（多光晕 + premultiplied）
  - 改 `ui/unified/hdr/HdrGlowGLSurfaceView.kt`（setGlowPoints + setActive 外部驱动 + size=0x0 defer setup）
  - 改 `ui/unified/UnifiedInteractiveChrome.kt:1087-1195`（移除 AndroidView，改 coordinator）
  - 改 `MainActivity.kt:318` 附近 + 其他有按压光晕的 Activity（Phase 3 tasks 逐 Activity 核查）
  - 改 `util/PowerThermalTelemetry.kt:113`（调用点迁移）
  - 改 `app/src/main/assets/shaders/fs_hdr_glow.frag`（premultiplied 输出）
  - 删 `ui/unified/hdr/HdrGlowOverlaySurfaceView.kt`
  - 改 `app/build.gradle.kts:217-218`（versionCode 14711 / versionName 1.4.7.11）
  - 改 `UPGRADE.md`、`README.md`
- API：无公开 API 变更（内部 Composable + CompositionLocal）
- 依赖：无新增依赖
- 系统：GPU 资源 N→1，发热/功耗改善；不触发 snapalloc 崩溃路径

## 项目记忆合规

- **mem-070**（按压形变/光晕物理须 UnifiedInteractiveChromePhysics + State，禁旁路）：本 change 不动 Physics/State，仅改光晕渲染载体（AndroidView→全局 overlay），state 字段（isFingerDown/glowCenterNormalized/releaseRippleOrigin/releaseAnimProgress/contentSizePx）全保留。
- **mem-076**（ANR 禁止降视觉/降动效）：C+ 保留完整 HDR 光晕 + 形变 + 松手外扩弥散 + 淡化，仅改 GL 资源数 N→1，不降任何视觉效果；多光晕渲染须与 per-component 像素级一致；单 GL 线程 N 光晕帧预算保护（N≤10，1-3ms < 16ms）。
- **mem-079**（可交互 UnifiedTag 必须接 UnifiedInteractiveChrome，禁 Popup 双图层）：C+ 不动 Tag 与 chrome 接线，仅改 PressGlow 内部载体。
- **mem-084**（按压态层级须高于相邻组件）：全局 overlay ZOrderOnTop 须验证仍高于相邻组件，且不遮挡 Dialog/Panel（Dialog/Panel 打开时 setActive(false) 或 setZOrderMediaOverlay）。
- **mem-086**（Tag 按压回归）：C+ 不动 Tag 形变/回弹/边距，回归测试覆盖。
- **mem-098**（须有 *RegressionTest 死断言）：plan 已列 4 现有 + 4 新增测试。
- **mem-114**（per-layer HDR GLES）：C+ 全局 overlay 仍走 `SurfaceView.setDesiredHdrHeadroom` + GLES peak>1，不降级。
- **mem-117**（主窗口保持 SDR）：C+ 不动 MainActivity 窗口 colorMode，全局 overlay 仍是局部 SurfaceView。
- **mem-106/112**（旋转不延长 beginFreeze、禁 key(orientation) 重建 Haze）：旋转期 setActive(false) 停渲染，settled 后恢复，不延长 beginFreeze，不 key 包裹全局 overlay。
- **mem-004/116/118**（chip 边距铁律 / 禁擅自 colorMode 黑遮罩 / glass-on-glass 采样角色矩阵）：不触犯。
- **mem-042**（禁止擅自回滚）：本 change 实施遵守，不擅自 git restore。
