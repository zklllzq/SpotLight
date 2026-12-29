## MODIFIED Requirements

### Requirement: HDR 显示总开关

系统 SHALL 提供 HDR 显示总开关（`HdrDisplaySettingsDataStore`，键 `hdr_display_enabled`，默认 `true`），通过 `LocalHdrDisplayEnabled` 在 Compose 树顶层提供。关闭后一切 HDR 展示（按压光晕、HDR 图片、HDR 视频）SHALL 回落 SDR 渲染：不激活任何 HDR 渲染（不调 per-layer HDR API、不切任何窗口 colorMode）；全局按压光晕 overlay SurfaceView（`HdrGlowOverlayRoot`）SHALL 常驻不卸载（避免 setup→teardown→setup snapalloc 崩溃路径），但 SHALL `setActive(false)` 降 headroom + 停 vsync + 透明清帧，视觉上无 HDR 光晕。

#### Scenario: 用户关闭 HDR 开关后光晕走 SDR

- **WHEN** 用户在设置页关闭「HDR 显示」开关且设备 HDR capable
- **THEN** 按压光晕 SHALL 走 SDR 白（peak=1 + BlendMode.Plus），全局 overlay SurfaceView 常驻但 `setActive(false)` 停 HDR 渲染，不调 per-layer HDR API

#### Scenario: 用户关闭 HDR 开关后 HDR 图片回落 SDR

- **WHEN** HDR 开关关闭且文章正文/全屏出现 Ultra HDR 图片
- **THEN** 图片 SHALL 按 SDR 显示（gainmap 不应用），不切窗口 colorMode、不走 `HdrImageSurfaceView`

#### Scenario: 用户关闭 HDR 开关后 HDR 视频回落 SDR

- **WHEN** HDR 开关关闭且播放 HDR 视频（全屏或内联）
- **THEN** 视频 SHALL 按 SDR tone-map 显示，不切窗口 colorMode、不调 per-layer HDR API

### Requirement: 按压光晕局部 HDR 三态门控

系统 SHALL 对按压光晕实现三态门控：设备不 capable → SDR 光晕（原 Compose 绘制 peak=1 + Plus）；设备 capable + HDR 开关开 → 全局单例 `HdrGlowOverlayRoot` 自渲染 HDR 光晕（多光晕 additive blend）；设备 capable + HDR 开关关 → SDR 光晕。光晕 overlay SHALL 复用 `UnifiedInteractiveChromeState` / `UnifiedInteractiveChromePhysics`（mem-070/079），不得旁路 duplicate。按压组件 SHALL 通过 `LocalHdrGlowOverlayCoordinator` register/update/unregister 按压点（含窗口坐标），不得各自挂 per-component `HdrGlowOverlaySurfaceView` AndroidView。

#### Scenario: capable 设备开关开走全局 overlay HDR

- **WHEN** HDR capable 设备且 HDR 开关开且用户按压组件
- **THEN** 全局 `HdrGlowOverlayRoot` SHALL 自渲染 HDR 光晕，peak>1 超白，多光晕 additive blend 叠加

#### Scenario: 多指同时按压多组件

- **WHEN** HDR capable 设备且 HDR 开关开且用户多指同时按压多个组件
- **THEN** 全局 overlay SHALL 在单 GL 上下文循环画 N 个 glow quad（N≤设备最大触摸点数），帧时间 < 16ms，无 jank

#### Scenario: 按压组件滚出视口

- **WHEN** 按压组件在 LazyColumn 中滚出视口
- **THEN** `DisposableEffect` onDispose SHALL 调 `coordinator.unregister(pressPointId)`，避免 stale 坐标

#### Scenario: 按压期间组件位移

- **WHEN** 按压期间组件因动画/滚动位移
- **THEN** `onGloballyPositioned` SHALL 实时回调新窗口坐标，coordinator.update 更新，光晕跟手

### Requirement: HDR glow idle telemetry

`HdrGlowOverlayRoot` SHALL emit a `LightSpot/Power` event when `setActive` transitions between active and idle. Idle state (`keepRendering=false`, `setDesiredHdrHeadroom(1)`) SHALL be confirmed and logged; GL context SHALL NOT be torn down on idle (teardown is forbidden due to known system crash). `PowerThermalTelemetry.updateHdrGlowMounted` SHALL 反映全局 overlay 挂载状态（单布尔，因全局只一个）。

#### Scenario: Glow active event

- **WHEN** `HdrGlowOverlayRoot` 挂载且有活跃按压点
- **THEN** a `Log.i` line `hdrGlowMounted=true active=true` is emitted

#### Scenario: Glow idle event

- **WHEN** `HdrGlowOverlayRoot` 挂载但无活跃按压点
- **THEN** a `Log.i` line `hdrGlowMounted=true active=false` is emitted; GL context is retained, not destroyed

## ADDED Requirements

### Requirement: 全局按压光晕 overlay 单例

系统 SHALL 提供全局单例 `HdrGlowOverlayRoot` Composable，AndroidView 包一个 `HdrGlowGLSurfaceView`，挂载于每个有按压光晕的 Activity 顶层（`MainActivity` 等），覆盖全窗口。挂载条件用 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（设备能力门控），不随 HDR 开关卸载。每个 Activity 各挂一个（per-Activity 单例，非跨 Activity 共享）。

#### Scenario: MainActivity 顶层挂载全局 overlay

- **WHEN** Activity 且 API >= 34
- **THEN** `HdrGlowOverlayRoot` SHALL 挂载于 Activity 顶层 Composable 树，覆盖全窗口

#### Scenario: 多 Activity 各自挂载

- **WHEN** 多个有按压光晕的 Activity 共存（已核查：`MainActivity` 与 `VideoPlayerActivity`）
- **THEN** 每个 Activity SHALL 各挂一个 `HdrGlowOverlayRoot`，SurfaceView 不跨 Activity 共享；`VideoPlayerActivity` SHALL 补 provides `LocalHdrDisplayEnabled` + `LocalHdrGlowOverlayCoordinator`（当前缺失）

### Requirement: 按压光晕 coordinator 窗口坐标注册

系统 SHALL 提供 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator`（CompositionLocal），API：`register(id, params)` / `update(id, params)` / `unregister(id)`，`params` 含 color(RGBA)/centerX-Y(窗口坐标)/radiusPx/peak/featherMul/cornerRadiusPx。按压组件 SHALL 用 `Modifier.onGloballyPositioned { positionInWindow() }` 实时更新窗口坐标 + `DisposableEffect` onDispose unregister。

#### Scenario: 按压注册与注销

- **WHEN** 用户按压组件
- **THEN** 组件 SHALL `coordinator.register(id, params)` 注册按压点；松手或组件离开 composition SHALL `coordinator.unregister(id)`

#### Scenario: 窗口坐标实时更新

- **WHEN** 组件位置变化（滚动/动画/旋转）
- **THEN** `onGloballyPositioned` SHALL 回调新 `positionInWindow()`，coordinator.update 更新坐标，光晕跟手

### Requirement: 多光晕 GL 渲染 premultiplied blend

`HdrGlowGLRenderer.onDrawFrame` SHALL 接收 `List<GlowPointParams>` 循环 N 次 setUniforms + glDrawArrays；SHALL 开 `glEnable(GL_BLEND)` + `glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)`；shader `fs_hdr_glow.frag` SHALL 输出 premultiplied `gl_FragColor = vec4(hdr * a, a)`；首帧 `glClear` 清底，后续光晕 additive blend 叠加。多光晕叠加顺序 SHALL 与 per-component 视觉一致。

#### Scenario: 多光晕 additive blend

- **WHEN** 多个按压点同时活跃
- **THEN** GL SHALL 开 blend + premultiplied 输出，多光晕 additive 叠加，视觉与 per-component 一致

#### Scenario: 单光晕 premultiplied 输出

- **WHEN** 单个按压点活跃
- **THEN** shader SHALL 输出 premultiplied，与原 non-premultiplied 单光晕视觉一致（经 blend 合成）

### Requirement: 全局 overlay 与 Dialog/Panel 共存（保持 ZOrderOnTop 不停渲染）

全局 overlay SHALL 保持 `setZOrderOnTop(true)`，Dialog/Panel 打开时**SHALL NOT** 停渲染。弹窗内按钮/标签（如 `UnifiedDialog` 内 `UnifiedCapsuleButton`）SHALL 通过 `onGloballyPositioned` 注册 glow point，光晕正常渲染，与 per-component 视觉等价（per-component `HdrGlowGLSurfaceView` 同样 `setZOrderOnTop(true)`，光晕盖在弹窗之上，因 SurfaceView 是 window 级 Surface 与 Compose Dialog 层级独立）。

**NOT**：SHALL NOT 在 Dialog 打开时 `setActive(false)`（会丢失弹窗内按钮按压光晕，与 per-component 不等价，违反视觉零差异核心约束）；SHALL NOT 改 `setZOrderMediaOverlay`（无必要，且 Compose Dialog 非 PopupWindow，行为未定）。

#### Scenario: Dialog 内按钮按压光晕正常渲染

- **WHEN** Dialog/Panel 打开且弹窗内按钮/标签被按压
- **THEN** 全局 overlay SHALL 保持 `setActive(true)` 渲染，弹窗内按钮通过 `onGloballyPositioned` 拿窗口坐标注册 glow point，光晕位置/大小/动画与 per-component 一致

#### Scenario: Dialog 外按钮按压光晕正常渲染

- **WHEN** Dialog/Panel 打开且 Dialog 外（底层）按钮被按压
- **THEN** 全局 overlay SHALL 保持渲染，底层按钮光晕正常显示（与 per-component 一致，光晕盖在 Dialog 之上）

### Requirement: 全局 overlay 旋转期停渲染

旋转期全局 overlay SHALL `setActive(false)` 停渲染，旋转 settled 后恢复。SHALL 不延长 `beginFreeze`（mem-106），不 `key(orientation)` 包裹全局 overlay（mem-112）。

#### Scenario: 旋转期光晕停渲染

- **WHEN** 设备旋转中
- **THEN** 全局 overlay SHALL `setActive(false)` 停渲染，避免光晕短暂偏离

#### Scenario: 旋转 settled 后恢复

- **WHEN** 旋转 settled
- **THEN** 全局 overlay SHALL `setActive(true)` 恢复渲染，光晕跟手新坐标

### Requirement: 全局 overlay size=0x0 defer setup

`HdrGlowGLSurfaceView.setActive(true)` 在 width<=0 || height<=0 时 SHALL 不 setup()，仅 applyHdrHeadroom + setKeepRendering；onSizeChanged w>0 h>0 时 SHALL setup（line 216 路径）。避免 1x1 废品 frame buffer。

#### Scenario: size=0x0 时不 setup

- **WHEN** `setActive(true)` 且 size=0x0
- **THEN** SHALL 仅 applyHdrHeadroom + setKeepRendering，不 setup

#### Scenario: onSizeChanged 后 setup

- **WHEN** size=0x0 后 onSizeChanged w>0 h>0
- **THEN** SHALL setup 创建 GLRenderer + GLFrameBufferRenderer + EGL context + HardwareBuffer

### Requirement: 全局 overlay 空按压点清屏

`HdrGlowGLRenderer.onDrawFrameMulti` 在 `points.isEmpty()` 时 SHALL 仍执行 `glClear(GL_DEPTH_BUFFER_BIT or GL_COLOR_BUFFER_BIT)` 清屏后再 return，不得直接 return 留下上一帧光晕。组件消失/切换时 coordinator unregister 后 SurfaceView 触发渲染收到空列表，SHALL 清屏避免光晕冻结残留。

#### Scenario: 空按压点清屏

- **WHEN** `onDrawFrameMulti` 收到空 `points` 列表
- **THEN** SHALL `glViewport` + `glClearColor(0,0,0,0)` + `glClear` 清屏后 return，不残留上一帧光晕

#### Scenario: 组件消失光晕清理

- **WHEN** 按压组件离开 composition（弹窗关闭/切换/收起）
- **THEN** `DisposableEffect` onDispose SHALL `coordinator.unregister(id)`，coordinator 清空后 `HdrGlowOverlayRoot` SHALL `setActive(false)` + `setGlowPoints(emptyList())`，SurfaceView 渲染空列表清屏，无光晕冻结
