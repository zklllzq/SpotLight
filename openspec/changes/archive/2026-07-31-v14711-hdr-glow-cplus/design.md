---
surface: android-native
req-deliver-change: v14711-hdr-glow-cplus
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

当前按压 HDR 光晕是 per-component `HdrGlowOverlaySurfaceView`（`ui/unified/hdr/HdrGlowOverlaySurfaceView.kt`），每个按压组件实例（UnifiedButton 圆形/胶囊、UnifiedTag、UnifiedCircleButton 等）各挂一个 `HdrGlowGLSurfaceView`。每个实例首次按压 `setActive(true)` → `setup()` 创建 `GLRenderer` + `GLFrameBufferRenderer` + EGL context + HardwareBuffer。`hdrGlowSurfaceMounted` 置 true 后永不重置（`UnifiedInteractiveChrome.kt:1102-1106`），View 壳常驻；idle 不 teardown GL（`HdrGlowGLSurfaceView.kt:20-27`，避免空闲 teardown→再 setup 触发 snapalloc bug 拖垮 vendor display allocator → 系统崩溃）。size=0x0 时仍 setup（`HdrGlowGLSurfaceView.kt:95-102`），`pickHdrHeadBufferFormat` 用 `coerceAtLeast(1)` 兜底成 1x1 废品 buffer，onSizeChanged 来时 line 216 跳过重建，实际渲染走 1x1 废品 frame buffer。

约束（mem）：mem-070 不旁路 UnifiedInteractiveChromePhysics/State；mem-076 禁降视觉/动效；mem-079 Tag 必须接 UnifiedInteractiveChrome；mem-084 按压态层级高于相邻；mem-098 须有 RegressionTest 死断言；mem-114 per-layer HDR GLES；mem-117 主窗口 SDR；mem-106/112 旋转不延长 beginFreeze、禁 key(orientation) 重建；mem-042 禁擅自回滚。

## Goals / Non-Goals

**Goals:**
- 把 N 份 GL 资源（GLRenderer + EGL context + HardwareBuffer）收敛为 1 份全局单例 overlay。
- 多光晕渲染：单 GL 上下文画 N 个 glow quad，additive blend 自然叠加。
- 视觉/动效零差异：光晕位置/大小/动画/松手外扩弥散/淡化与 per-component 像素级一致。
- 大幅降耗、降发热：GPU 资源 N→1，idle 常驻成本 N→1。
- 不触发 snapalloc 崩溃路径：HDR 开关切换、旋转、Dialog/Panel 打开时不 setup→teardown→setup 循环。
- 多 Activity 覆盖：每个有按压光晕的 Activity 各挂全局 overlay。
- size=0x0 defer setup：避免 1x1 废品 frame buffer。

**Non-Goals:**
- 不动 SDR Canvas fallback 路径（`UnifiedInteractiveChrome.kt:1196-1261`）。
- 不动 HDR 图片 / HDR 视频路径。
- 不动 `HdrLayerController`。
- 不动 `HdrGlowGLSurfaceView` 的 stabilizer / safety 机制。
- 不动 `UnifiedInteractiveChromePhysics` / `UnifiedInteractiveChromeState` 字段与物理。
- 不动 chip 边距铁律值、Tag 形变/回弹、colorMode、GlassSampleSession。
- 不改公开 API。

## Decisions

### D1: 全局单例 overlay 而非共享 GLRenderer 或 per-component defer

**选择**：全局单例 `HdrGlowOverlayRoot`（AndroidView 包一个 `HdrGlowGLSurfaceView`）挂 Activity 顶层，覆盖全窗口。

**Alternatives**：
- 方案 A（size=0x0 defer setup）：治标，不解决多实例根因。
- 方案 B（共享 GLRenderer + per-component GLFrameBufferRenderer）：HardwareBuffer 仍 N 个，性价比最差。

**Rationale**：SurfaceView 是重资源，per-component 挂 N 个是架构错误。全局单例真正根治 N→1，且当前 HDR 路径 `UnifiedInteractiveChrome.kt:1180-1195` 无 clip，光晕可溢出组件边界，全局 overlay + 窗口坐标 + 不 clip = 像素级一致。

### D2: 多光晕渲染 — GL_BLEND + premultiplied blend（shader 输出不变）

**选择**：`HdrGlowGLRenderer.onDrawFrame` 改为接收 `List<GlowPointParams>`，循环 N 次 setUniforms + glDrawArrays；开 `glEnable(GL_BLEND)` + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`（premultiplied blend）；**shader 输出保持 `vec4(hdr, a)` 不变**；首帧 `glClear` 清底，后续光晕 additive blend 叠加。

**Rationale（Apply 阶段修订）**：原 shader `vec3 hdr = uGlowColor * (uPeak * a); gl_FragColor = vec4(hdr, a);` 中 `hdr = color*peak*a` 已含 `a` 因子，即 premultiplied 形式（`rgb=peakColor*a, alpha=a`）。SurfaceFlinger 默认按 premultiplied 合成 `screen = rgb + bg*(1-alpha) = color*peak*a + bg*(1-a)`，单光晕视觉正确。多光晕用 `GL_ONE, GL_ONE_MINUS_SRC_ALPHA`（premultiplied additive blend）：`result = src + dst*(1-src.a)`，与 per-component 视觉一致。**Phase 3 假设"原 shader non-premultiplied"错误**——若改成 `vec4(hdr*a, a)` 会 double-premultiplied（rgb 多乘一次 a），单光晕变暗 a 倍，视觉回归。故 Apply 阶段回滚 shader 改动，保持 `vec4(hdr, a)`。

**NOT in scope 修订**：shader 源码不动（原 D2 "改 premultiplied 输出" 撤销）。

### D3: HdrGlowOverlayCoordinator + onGloballyPositioned 窗口坐标

**选择**：新建 `HdrGlowOverlayCoordinator`（活跃按压点列表 StateFlow）+ `LocalHdrGlowOverlayCoordinator`（CompositionLocal）。按压组件用 `Modifier.onGloballyPositioned { state.updateWindowPosition(it.positionInWindow()) }` 实时更新窗口坐标 + `DisposableEffect(Unit) { onDispose { coordinator.unregister(pressPointId) } }` 组件离开 composition 时注销。

**API**：`register(id, params)` / `update(id, params)` / `unregister(id)`，`params` 含 color(RGBA)/centerX/Y(窗口坐标)/radiusPx/peak/featherMul/cornerRadiusPx。

**Rationale**：`onGloballyPositioned.positionInWindow()` 是 Compose 官方 API，亚像素精度，组件位移/滚动实时回调。`DisposableEffect` onDispose 在组件离开 composition（滚出视口）时注销，避免 stale 坐标。时序差一帧（onGloballyPositioned 回调与 GL 渲染帧）可接受，人眼难辨。

### D4: HDR 开关切换不卸载全局 overlay

**选择**：`HdrGlowOverlayRoot` 挂载条件用 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（设备能力门控，不变），HDR 开关关闭时 View 常驻但 `setActive(false)` 降 headroom + 停 vsync + 透明清帧（沿用 idle 路径 `HdrGlowGLSurfaceView.kt:109-117`）。

**Rationale**：当前 per-component 路径 `UnifiedInteractiveChrome.kt:1103-1105` 用条件挂载，开关关闭时 AndroidView 移除 → onRelease → teardown；再次开启重新 factory → setup。**这正是 snapalloc 崩溃路径**。C+ 全局 overlay 不卸载，避免循环。spec §hdr-display "关闭不创建任何 HDR overlay SurfaceView" 需在 delta spec 明确解读为"不激活 HDR 渲染"非"不挂 View"。

### D5: ZOrderOnTop 与 Dialog/Panel — 保持 ZOrderOnTop 不停渲染

**选择**：全局 overlay 保持 `setZOrderOnTop(true)`，Dialog/Panel 打开时**不停渲染**。弹窗内按钮/标签通过 `onGloballyPositioned` 注册 glow point，光晕正常渲染。

**Rationale**：现状 per-component `HdrGlowGLSurfaceView` 也是 `setZOrderOnTop(true)`（`HdrGlowGLSurfaceView.kt:37`），弹窗内按钮（如 `UnifiedDialog.kt:251,271` 的 `UnifiedCapsuleButton`）的光晕同样盖在弹窗之上——SurfaceView 是 window 级 Surface，与 Compose Dialog 层级独立。C+ 全局 overlay 与 per-component 视觉等价。弹窗内按钮 `onGloballyPositioned` 拿到的是窗口坐标（屏幕实际位置），全局 overlay 用此坐标渲染，位置/大小/动画与 per-component 一致。

**NOT**：不在 Dialog 打开时 `setActive(false)`（会丢失弹窗内按钮按压光晕，与 per-component **不等价**，违反视觉零差异核心约束）；不改 `setZOrderMediaOverlay`（无必要，且 Compose Dialog 非 PopupWindow，行为未定）。

**撤销**：原 D5 "setActive(false) 或 setZOrderMediaOverlay" 方案错误（用户指出弹窗内也有按钮/标签按压光晕），本修订改为保持 ZOrderOnTop 不停渲染。

### D6: 旋转期 setActive(false) 停渲染

**选择**：旋转期全局 overlay `setActive(false)` 停渲染（沿用 mem-112 旋转顶栏 flash 处理思路），旋转 settled 后恢复。`onGloballyPositioned` 在旋转重组时回调新坐标，coordinator 更新，旋转 settled 后 `setActive(true)` 重启渲染。

**Rationale**：旋转期组件位置变化与 GL 渲染帧时序差可能致光晕短暂偏离。停渲染避免 flash。不延长 `beginFreeze`（mem-106），不 `key(orientation)` 包裹全局 overlay（mem-112）。

### D7: 多 Activity 各挂全局 overlay

**选择**：每个有按压光晕的 Activity 各挂一个 `HdrGlowOverlayRoot`（per-Activity 单例，非跨 Activity 共享）。`LocalHdrGlowOverlayCoordinator` 在每个 Activity 顶层 provides。

**Rationale**：SurfaceView 与窗口绑定不可跨 Activity 共享。Phase 5 逐 Activity 核查是否有按压组件，无则不挂（如 HdrVerificationActivity 是验收页可能无按压光晕）。

### D8: size=0x0 defer setup（方案 A 并入）

**选择**：`HdrGlowGLSurfaceView.setActive(true)` size=0x0 时不 setup()，仅 applyHdrHeadroom + setKeepRendering，等 onSizeChanged w>0 h>0 时 setup（line 216 路径已存在）。

**Rationale**：全局 overlay 只一个实例，0x0 浪费从 N 次→0 次。defer 是延后非反复，onSizeChanged size>0 时 setup，不触发 snapalloc bug。

### D9: 多指 jank 帧预算保护

**选择**：限制最大同时光晕数 = 设备最大触摸点数（通常 5-10）。单 GL 线程 N 次 draw（N≤10）帧预算：每次 draw ~0.1-0.3ms，10 次 ~1-3ms，远低于 16ms 帧预算。

**降级**：若真机测得 jank，合并多光晕为单 draw（多光晕 shader 一次画 N 个 quad）。单测 `HdrGlowGLRendererMultiGlowTest` 锁 N=10 帧时间。

### D10: 面板（ModalBottomSheet）独立 window 挂面板自己的 overlay（实施迭代）

**选择**：统一面板经 `ModalBottomSheet` 走**独立 Dialog window**，其 surface 盖在 MainActivity window 之上，MainActivity 全局 overlay（ZOrderOnTop SurfaceView）被压在下面，面板内组件光晕不显示。**面板 content 内挂面板自己的 `HdrGlowOverlayRoot` + `LocalHdrGlowOverlayCoordinator`**（面板 window 坐标系），面板内组件注册到面板 coordinator；主内容组件仍注册到 MainActivity coordinator。统一弹窗 `UnifiedDialog` 是同 window Compose overlay，共享 MainActivity 全局 overlay，无需额外处理。

### D11: compRect/center 用 `localToWindow` 精确变换（实施迭代，取代 D3 的 positionInWindow）

**选择**：组件按压/拖拽有形变（`graphicsLayer` scale/translation/TransformOrigin），compRect/center 须跟随。经多轮迭代（`boundsInWindow` 不含 translation 且 pivot 语义不一致；手动仿射 pivot 基准层/translation 比例难匹配），最终用 **`LayoutCoordinates.localToWindow`**：对 PressGlow content box 四角 + 按压点做本地→window 精确变换（Compose 内部含全部形变 matrix，天然准确跟随，与 pivot/仿射/设备无关）。`compRect` = 四角 `localToWindow` 后 min/max；`center` = `localToWindow(touchPx)`。配套：`UnifiedInteractiveChromeState` 增 `currentAnimatedPressScale`/`currentAnimatedDeform` 共享形变字段（OuterTransform 每帧写入，PressGlow 读 glowScale）；shader 用 `uComponentRect` + `roundedRectSDF` + `smoothstep` 裁切到组件圆角矩形边界。

**验证**：真机三场景（主内容/统一弹窗/统一面板）静止 + 按压拖拽，光晕边界与组件边界全部对齐、跟随形变与位移（含突破弹窗边界 ClipEscape）。

## Risks / Trade-offs

- [多光晕 additive blend 与 per-component 像素级一致] → 单测 `HdrGlowGLRendererMultiGlowTest` 锁 blend 状态与 premultiplied 输出；真机肉眼对比多指按压光晕叠加。
- [onGloballyPositioned 重组期滞后一帧] → 可接受折中，人眼难辨；若真机可见滞后，改 `derivedStateOf` + `snapshotFlow` 压缩时序差。
- [全局 overlay ZOrderOnTop 与 Dialog/Panel 共存] → D5 保持 ZOrderOnTop 不停渲染，弹窗内按钮 onGloballyPositioned 注册 glow point，与 per-component 视觉等价。
- [HDR 开关切换时 View 常驻不卸载与 spec "不创建"冲突] → delta spec 明确解读为"不激活 HDR 渲染"非"不挂 View"。
- [多 Activity 范围] → 已核查：仅 `MainActivity` 与 `VideoPlayerActivity` 两个。`VideoPlayerActivity` 当前无 `LocalHdrDisplayEnabled` provider，需补挂 `HdrGlowOverlayRoot` + provides `LocalHdrDisplayEnabled` + `LocalHdrGlowOverlayCoordinator`。
- [shader 改 premultiplied 影响 SDR 路径] → SDR 路径用 Canvas 不走 shader，无影响；HDR 单光晕路径改 premultiplied 后须验证与原视觉一致。
- [setup 时序崩溃] → D8 defer 是延后非反复，onSizeChanged size>0 时 setup，不触发 snapalloc bug。

## Migration Plan

1. 拉 `feature/v14711-hdr-glow-cplus` 分支。
2. 新建 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator` + `GlowPointParams`。
3. `HdrGlowGLRenderer.onDrawFrame` 改多光晕 + premultiplied；shader `fs_hdr_glow.frag` 改输出。
4. `HdrGlowGLSurfaceView` 改 `setGlowPoints` + setActive 外部驱动 + size=0x0 defer setup。
5. 新建 `HdrGlowOverlayRoot` Composable，订阅 coordinator。
6. `MainActivity` 顶层挂 `HdrGlowOverlayRoot` + provides `LocalHdrGlowOverlayCoordinator`。
7. `UnifiedInteractiveChrome.kt:1087-1195` 迁移到 coordinator + onGloballyPositioned。
8. 逐 Activity 核查并挂载（VideoPlayerActivity 等）。
9. `PowerThermalTelemetry.updateHdrGlowMounted` 调用点迁移。
10. 删除 `HdrGlowOverlaySurfaceView` Composable。
11. 版本号 1.4.7.11 + README/UPGRADE 刷新。
12. 全量回归 + 真机验证。

**Rollback**：若真机验证视觉差异或崩溃，按 mem-042 不擅自 git restore，须用户授权回滚范围后执行。

## Open Questions

- 无（D5 已定：保持 ZOrderOnTop 不停渲染；多 Activity 已定：MainActivity + VideoPlayerActivity）。

## 项目记忆合规

本 design 遵守 mem-070/076/079/084/086/098/114/117/106/112/004/116/118/042，详见 proposal `## 项目记忆合规`。无 override。
