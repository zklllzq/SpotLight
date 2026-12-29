---
type: Review Report
title: Critic — v14711-hdr-glow-cplus
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-26T22:54:00+08:00
change: v14711-hdr-glow-cplus
---

## 需求挑战报告：HDR glow C+ 全局 overlay 根治

### 核心假设（需验证）

- **「全局 overlay 视觉零差异」**：假设 `onGloballyPositioned.positionInWindow()` 亚像素精度且实时。挑战：Compose 重组期 `onGloballyPositioned` 回调可能滞后一帧；滚动/动画/旋转期组件位置变化与 GL 渲染帧之间存在时序窗口，光晕可能短暂偏离触点。per-component 路径光晕与组件同 Box 同帧，无此问题。
- **「additive blending 可交换，多光晕叠加顺序无关」**：假设 premultiplied alpha 下多光晕叠加结果与 per-component 一致。挑战：当多个光晕 alpha 边缘重叠时，blend 顺序在非 premultiplied 路径下不可交换；当前 shader 是否 premultiplied 未在 plan 中确认。
- **「全局 overlay 生命周期跟 Activity，Compose 重组不反复 setup/teardown」**：假设 `AndroidView factory` 只调一次。挑战：`LocalHdrDisplayEnabled` 变化时若用 `key(hdrDisplayEnabled)` 包裹会重建 AndroidView，触发 setup→teardown→setup 循环（正是 mem 已警告的 snapalloc 崩溃路径）。plan 未明确是否 `key` 包裹。
- **「size=0x0 defer setup 不触发 snapalloc bug」**：方案 A 假设延后 setup 安全。挑战：全局 overlay 首次 setup 仍可能在 Activity 窗口尺寸未就绪时触发；`HdrGlowOverlayRoot` 挂在 MainActivity 顶层，窗口尺寸就绪时机需确认。
- **「单 GL 线程画 N 个光晕不会成瓶颈」**：假设多光晕循环 draw 性能等价 per-component 并行。挑战：per-component 各自 GL 上下文可并行渲染；全局单 GL 线程串行 N 次 draw，N 较大时可能引入 jank。

### 缺失场景

- **Activity 转场期**：冷启动/旋转期全局 overlay 坐标系是否一致？旋转期 `onGloballyPositioned` 报告的窗口坐标是否随旋转瞬时更新？
- **多 Activity**：HDR 图片全屏 Activity / VideoPlayerActivity 是否各自需要 overlay？还是全局 overlay 跨 Activity 共享？plan 只说挂 MainActivity 顶层，未覆盖其他 Activity 的按压光晕。
- **LazyColumn 滚出视口**：按压组件滚出视口时 `onGloballyPositioned` 报告的坐标是否仍有效？是否需 unregister？per-component 路径组件销毁自然 teardown，C+ 需显式管理。
- **按压期间组件位置变化**：按压期间组件因动画/滚动位移，`onGloballyPositioned` 是否实时更新 coordinator？还是光晕停在旧坐标？
- **同组件快速重复按压**：debounce 期 coordinator 是否正确处理 register/unregister 顺序？
- **HDR 开关切换瞬间**：`LocalHdrDisplayEnabled` 变化时全局 overlay 重建期正在按压的光晕如何处理？是否丢失松手外扩消散动画？
- **多指同时按压**：多指同时按多个按钮，coordinator 多按压点列表的插入/移除顺序与 GL draw 顺序是否稳定？
- **全局 overlay 与 Compose 层级冲突**：`ZOrderOnTop` 的 SurfaceView 是否遮挡 Dialog/Panel/Popup？per-component 路径光晕只在组件 Box 内，全局 overlay 覆盖全窗口，可能遮挡弹窗。

### 优先级疑问

- **P0 理由是否充分**：降耗/降发热是 P0，但当前是否有用户投诉发热的量化数据？还是预防性优化？若是预防性，是否应降优先级？
- **被低估功能**：多按压点同时按（多指）当前 per-component 天然支持，C+ 需额外验证。若多指场景罕见，是否可接受 C+ 在多指时降级为单光晕？

### 用户故事矛盾

- **「视觉零差异」vs「N→1 GL 资源」**：视觉零差异要求光晕位置/大小/动画/松手外扩完全一致；但全局单 GL 线程串行渲染 N 光晕，N 较大时帧时间可能拉长，反而引入 jank（视觉差异的另一形态）。
- **「全局 overlay 覆盖全窗口」vs「光晕只在组件区域」**：per-component 路径 SurfaceView `matchParentSize` 只覆盖组件区域，光晕虽不 clip 但 SurfaceView 本身有边界；全局 overlay 覆盖全窗口，光晕在窗口任意位置绘制，ZOrderOnTop 是否遮挡其他 UI 元素需验证。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] 确认 shader 是否 premultiplied alpha，多光晕叠加顺序是否真无关
- [ ] 确认 `LocalHdrDisplayEnabled` 变化时是否 `key` 包裹触发 AndroidView 重建
- [ ] 确认全局 overlay 是否覆盖 HDR 图片全屏 Activity / VideoPlayerActivity 的按压光晕
- [ ] 确认 LazyColumn 滚出视口时 coordinator unregister 时机
- [ ] 确认按压期间组件位移时光晕是否跟手
- [ ] 确认全局 overlay ZOrderOnTop 是否遮挡 Dialog/Panel/Popup
- [ ] 确认多指同时按压场景是否真实存在，C+ 是否需支持
- [ ] 确认旋转期 `onGloballyPositioned` 坐标更新时序

### 记忆回归检查

- **mem-076** ANR 禁止降视觉/降动效 → **must-fix-before-propose**：C+ 须在 proposal 明确保证不降任何视觉/动效；多光晕渲染须与 per-component 像素级一致；单 GL 线程 N 光晕的 jank 风险须有架构缓解（如帧时间预算保护）
- **mem-079** 可交互 UnifiedTag 必须接 UnifiedInteractiveChrome → accept-risk：C+ 不动 Tag 与 chrome 接线，仅改 PressGlow 内部载体
- **mem-084** 按压态层级须高于相邻组件 → **must-fix-before-propose**：全局 overlay ZOrderOnTop 须验证仍高于相邻组件，且不遮挡 Dialog/Panel
- **mem-086** Tag 按压回归 → accept-risk：C+ 不动 Tag 形变/回弹/边距，但迁移载体可能间接影响，须回归测试
- **mem-098** 须有 *RegressionTest 死断言 → accept-risk：plan 已列 4 现有 + 4 新增测试
- **mem-114** per-layer HDR GLES → **must-fix-before-propose**：C+ 须验证全局 overlay 仍走 `SurfaceView.setDesiredHdrHeadroom` + GLES peak>1，不降级
- **mem-117** 主窗口保持 SDR → accept-risk：C+ 不动 MainActivity colorMode
- **mem-118** glass-on-glass 采样角色矩阵 → accept-risk：C+ 不动 GlassSampleSession
- **mem-042/066/071/004/116** → 不触犯

## must-fix 解决方案（Phase 3 proposal 须明确写入）

### 1. shader premultiplied alpha + 多光晕叠加顺序

**核查**：`fs_hdr_glow.frag` 输出 `gl_FragColor = vec4(hdr, a)`，`hdr = uGlowColor * (uPeak * a)`，即 non-premultiplied。当前单光晕路径未见 `glBlendFunc`，依赖 `glClear` 清底后单次 draw + SurfaceView TRANSLUCENT 由 SurfaceFlinger 合成。

**解决方案**：多光晕路径开 `glEnable(GL_BLEND)` + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`（premultiplied 合成），shader 输出改 premultiplied：`gl_FragColor = vec4(hdr * a, a)`。每个光晕 draw 前不清底（仅首帧 `glClear`），让多光晕正确叠加。Phase 3 design 写明 blend func 与 shader 输出变更，单测 `HdrGlowGLRendererMultiGlowTest` 锁 blend 状态与输出格式。**NOT in scope 须移除"shader 不动"项**。

### 2. LocalHdrDisplayEnabled 变化时 AndroidView 重建（snapalloc 崩溃路径）

**核查**：`MainActivity.kt:312-320` `CompositionLocalProvider` 未用 `key(hdrDisplayEnabled)` 包裹。当前 per-component 路径 `UnifiedInteractiveChrome.kt:1103-1105` 用条件挂载，开关关闭时 AndroidView 移除 → onRelease → teardown；再次开启重新 factory → setup。**这正是 snapalloc 崩溃路径**。

**解决方案**：C+ 全局 overlay **不随 HDR 开关卸载**。`HdrGlowOverlayRoot` 挂载条件用 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（设备能力门控），HDR 开关关闭时 View 常驻但 `setActive(false)` 降 headroom + 停 vsync + 透明清帧（沿用 idle 路径 `HdrGlowGLSurfaceView.kt:109-117`）。spec §hdr-display "关闭不创建任何 HDR overlay SurfaceView" 需在 proposal 明确解读为"不激活 HDR 渲染"而非"不挂 View"，并同步更新 spec。

### 3. 多 Activity 覆盖（已核查：MainActivity + VideoPlayerActivity）

**核查**：全仓搜索 `: ComponentActivity` 仅 `MainActivity` 与 `VideoPlayerActivity` 两个 Activity。`VideoPlayerActivity.kt:236` 有 `setContent` 但当前**无** `CompositionLocalProvider(LocalHdrDisplayEnabled)`，其内 `VideoPlayerView` 用 `UnifiedButton` 等按压组件，当前按压光晕可能不工作（`LocalHdrDisplayEnabled` 默认 false）。`HdrVerificationActivity` / `ArticleFullscreenGallery` 不存在（仅为 critic 阶段假设）。

**解决方案**：`MainActivity` 与 `VideoPlayerActivity` 各挂一个 `HdrGlowOverlayRoot`（per-Activity 单例）。`VideoPlayerActivity` 补 provides `LocalHdrDisplayEnabled` + `LocalHdrGlowOverlayCoordinator`。SurfaceView 与窗口绑定不跨 Activity 共享。

### 4. LazyColumn 滚出视口 unregister + 按压期间组件位移跟手

**解决方案**：按压组件用 `DisposableEffect` + `onGloballyPositioned` 双驱动 coordinator：
- `onGloballyPositioned { state.updateWindowPosition(it.positionInWindow()) }` 实时更新窗口坐标
- `DisposableEffect(Unit) { onDispose { coordinator.unregister(pressPointId) } }` 组件离开 composition 时注销
- 时序差一帧可接受（人眼难辨）

Phase 3 design 写明 coordinator API：`register(id, params)` / `update(id, params)` / `unregister(id)`。

### 5. 全局 overlay ZOrderOnTop 与 Dialog/Panel/Popup 共存

**核查**：`HdrGlowGLSurfaceView.kt:37` `setZOrderOnTop(true)`。现状 per-component 路径同样 `setZOrderOnTop(true)`，弹窗内按钮（如 `UnifiedDialog.kt:251,271` 的 `UnifiedCapsuleButton`）的光晕也盖在弹窗之上——SurfaceView 是 window 级 Surface，与 Compose Dialog 层级独立。

**解决方案（修订）**：全局 overlay **保持 `setZOrderOnTop(true)` 不停渲染**。弹窗内按钮/标签通过 `onGloballyPositioned` 注册 glow point，光晕正常渲染，与 per-component 视觉等价。

**撤销原方案**：原"Dialog 打开时 setActive(false) 停渲染"方案错误——会丢失弹窗内按钮按压光晕，与 per-component **不等价**，违反视觉零差异核心约束（用户指出弹窗内也有按钮/标签按压光晕）。不改 `setZOrderMediaOverlay`（无必要，且 Compose Dialog 非 PopupWindow，行为未定）。

### 6. 多指同时按压（用户选 must-fix 保证零 jank）

**解决方案**：限制最大同时光晕数 = 设备最大触摸点数（通常 5-10）。单 GL 线程 N 次 draw（N≤10）帧时间预算：每次 draw ~0.1-0.3ms，10 次 ~1-3ms，远低于 16ms 帧预算。Phase 3 design 写明帧时间预算保护 + 单测 `HdrGlowGLRendererMultiGlowTest` 锁 N=10 帧时间。若真机测得 jank，降级为合并多光晕为单 draw（多光晕 shader 一次画 N 个 quad）。

### 7. 旋转期 onGloballyPositioned 坐标更新时序

**解决方案**：旋转期全局 overlay `setActive(false)` 停渲染（沿用 mem-112 旋转顶栏 flash 处理思路），旋转 settled 后恢复。`onGloballyPositioned` 在旋转重组时回调新坐标，coordinator 更新，旋转 settled 后 `setActive(true)` 重启渲染。Phase 3 design 写明旋转门控，不延长 `beginFreeze`（mem-106）。

## NOT in scope 修订

- 移除"shader 源码不动"（多光晕 blend 须改 shader 输出格式）
- 保留其余 NOT in scope 项（SDR Canvas / HDR 图片视频 / HdrLayerController / HdrGlowGLSurfaceView stabilizer-safety）
