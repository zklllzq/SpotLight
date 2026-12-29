# hdr-display

## Purpose

Local HDR display architecture for LightSpot: master HDR display switch, device capability detection, per-layer HDR control, press-glow HDR overlay, Ultra HDR image rendering (inline + fullscreen), and HDR video (inline SurfaceView + fullscreen window colorMode), with SDR fallback when switch is off or device is not capable.

## Requirements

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

### Requirement: HDR 显示开关纳入个人配置导入导出

系统 SHALL 将 `hdr_display_enabled` 纳入个人配置导入导出，范式对齐 `liquidGlassEnabled`：`ExportedConfig` 新增可空字段 `@SerializedName("hdr_display_enabled")`，导出时收集 `HdrDisplaySettingsDataStore.hdrDisplayEnabled.first()`，导入时 `?.let` 写回；`CONFIG_VERSION` 保持不变。

#### Scenario: 导出配置包含 HDR 开关值

- **WHEN** 用户导出个人配置且 HDR 开关为开启
- **THEN** 导出 JSON SHALL 含 `hdr_display_enabled: true`

#### Scenario: 导入配置写回 HDR 开关值

- **WHEN** 用户导入含 `hdr_display_enabled: false` 的配置
- **THEN** `HdrDisplaySettingsDataStore` SHALL 写入 `false`，UI 开关同步反映关闭态

### Requirement: HDR 能力检测

系统 SHALL 通过 `HdrCapabilitiesRepository` 检测设备 HDR 能力：API 34+ 用 `Display.Mode.supportedHdrTypes`，降级 `Display.getHdrCapabilities().supportedHdrTypes`；API 34+ 可查 `Display.getHdrSdrRatio()` / `isHdrSdrRatioAvailable()`。HDR 能力与 HDR 开关是两层独立门控，任一为否即走 SDR。

#### Scenario: 非 HDR 设备一切走 SDR

- **WHEN** 设备 `supportedHdrTypes` 为空
- **THEN** 光晕/HDR 图片/HDR 视频 SHALL 全部走 SDR，无论 HDR 开关状态

### Requirement: per-layer HDR 控制

系统 SHALL 通过 `HdrLayerController` 封装 per-layer HDR API：API 35 用 `SurfaceView.setDesiredHdrHeadroom` / `SurfaceControl.Transaction.setDesiredHdrHeadroom`，API 34 用 `setExtendedRangeBrightness`，低版本无 per-layer API 则依赖 SurfaceView buffer dataspace（PQ/HLG）由 SurfaceFlinger 自动 HDR 合成。调用前 SHALL 先查 `LocalHdrDisplayEnabled.current` 与 `HdrCapabilitiesRepository`，关闭或不 capable 则跳过。

#### Scenario: API 35 设备内联 HDR 视频走 per-layer headroom

- **WHEN** API 35+ HDR capable 设备且 HDR 开关开且内联播放 HDR 视频
- **THEN** `HdrLayerController` SHALL 对视频 SurfaceView 调 `setDesiredHdrHeadroom`，主窗口保持 SDR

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

### Requirement: HDR 图片全屏切窗口 colorMode

系统 SHALL 在全屏图片屏检测 `Bitmap.hasGainmap()`，有 gainmap 时切 `window.colorMode = COLOR_MODE_HDR`，退出切回 `COLOR_MODE_DEFAULT`。Coil 解码 SHALL 保留 Gainmap（禁用 RGB_565 对 HDR 源，避免 `toBitmap().copy()` 丢 gainmap），`ImageCacheMime` SHALL 扩展 heic/avif/jpeg_r MIME 嗅探。

#### Scenario: 全屏打开 Ultra HDR 图片切窗口 HDR

- **WHEN** 用户全屏打开带 gainmap 的 Ultra HDR JPEG 且设备 HDR capable 且 HDR 开关开
- **THEN** 窗口 SHALL 切 `COLOR_MODE_HDR`，图片按 HDR 显示 gainmap

#### Scenario: 退出全屏切回 SDR

- **WHEN** 用户退出全屏图片屏
- **THEN** 窗口 SHALL 切回 `COLOR_MODE_DEFAULT`

### Requirement: HDR 图片正文内联局部 HDR

系统 SHALL 对正文内联 HDR 图片走 `HdrImageSurfaceView`（`AndroidView{SurfaceView}` + AGSL gainmap 合成），SDR 源走原 Compose Image。HDR 分支 SHALL 在 `ArticleImageBlockContent` 统一入口内（mem-031），不分叉 `ImageBlockView`。API < 34 或非 HDR 屏或 HDR 开关关 SHALL 降级 SDR Compose Image。

#### Scenario: 正文内联 Ultra HDR 图片局部 HDR 显示

- **WHEN** 文章正文出现 Ultra HDR 图片且设备 HDR capable 且 HDR 开关开且 API >= 34
- **THEN** `ArticleImageBlockContent` SHALL 渲染 `HdrImageSurfaceView`，图片按 HDR 显示

### Requirement: HDR 视频全屏 SurfaceView + 窗口 HDR

系统 SHALL 对 `VideoPlayerActivity` 全屏视频用 SurfaceView PlayerView（`surface_type=surface_view`），Manifest 声明 `android:colorMode="hdr"` + 运行时切 `window.colorMode = COLOR_MODE_HDR`（仅 capable 设备）。ExoPlayer 默认 `HDR_MODE_KEEP_HDR` 自动 passthrough。

#### Scenario: 全屏播放 HDR 视频

- **WHEN** 用户全屏播放 HDR 视频且设备 HDR capable 且 HDR 开关开
- **THEN** `VideoPlayerActivity` SHALL 切窗口 HDR，PlayerView SurfaceView 走 HDR passthrough

### Requirement: HDR 视频正文内联 SurfaceView + per-layer HDR

系统 SHALL 对 `VideoBlockView` 内联视频改用 SurfaceView，通过 `HdrLayerController` 调 per-layer HDR API（主窗口保持 SDR）。叠层 SHALL 重构：封面用独立 SurfaceView（`setZOrderMediaOverlay`）或视频 `setZOrderOnTop` + 蒙层下沉 Compose。ExoPlayer SHALL 通过 `Format.colorInfo` 检测 HDR（HLG/ST2086）决定是否调 per-layer HDR API。`ActiveVideoPlayerCoordinator` SHALL 协调内联↔全屏切换时 Surface 类型与 per-layer HDR 生命周期。

#### Scenario: 内联播放 HDR 视频

- **WHEN** 文章正文内联播放 HDR 视频且设备 HDR capable 且 HDR 开关开
- **THEN** `VideoBlockView` SHALL 用 SurfaceView + per-layer HDR，主窗口保持 SDR

#### Scenario: 内联 SDR 视频不调 per-layer HDR

- **WHEN** 内联播放 SDR 视频
- **THEN** `HdrLayerController` SHALL 不调 per-layer HDR API，视频按 SDR 显示

### Requirement: HDR glow idle telemetry

`HdrGlowOverlayRoot` SHALL emit a `LightSpot/Power` event when `setActive` transitions between active and idle. Idle state (`keepRendering=false`, `setDesiredHdrHeadroom(1)`) SHALL be confirmed and logged; GL context SHALL NOT be torn down on idle (teardown is forbidden due to known system crash). `PowerThermalTelemetry.updateHdrGlowMounted` SHALL 反映全局 overlay 挂载状态（单布尔，因全局只一个）。

#### Scenario: Glow active event

- **WHEN** `HdrGlowOverlayRoot` 挂载且有活跃按压点
- **THEN** a `Log.i` line `hdrGlowMounted=true active=true` is emitted

#### Scenario: Glow idle event

- **WHEN** `HdrGlowOverlayRoot` 挂载但无活跃按压点
- **THEN** a `Log.i` line `hdrGlowMounted=true active=false` is emitted; GL context is retained, not destroyed

### Requirement: Ultra HDR viewport recycling

`HdrImageSurfaceView` / `UltraHdrGLSurfaceView` instances SHALL NOT remain composed when off-viewport in a lazy list. Visible items SHALL retain full HDR quality (headroom, gainmap). Idle teardown of GL is forbidden.

#### Scenario: Off-viewport UltraHdr not composed

- **WHEN** an UltraHdr image scrolls off-viewport in a lazy list
- **THEN** its `HdrImageSurfaceView` is recycled by the lazy list and not kept composed off-viewport

#### Scenario: Visible UltraHdr keeps full HDR

- **WHEN** an UltraHdr image is visible
- **THEN** its GL + HDR headroom is retained; quality is not reduced

#### Scenario: No idle GL teardown

- **WHEN** any HDR surface goes idle
- **THEN** GL context is not torn down (mem-117 local HDR architecture; teardown causes system crash)

### Requirement: No unauthorized color mode flash

HDR audit SHALL NOT introduce unauthorized black-overlay fade or `window.colorMode` flash transitions (mem-116). Only user-authorized visual transitions are allowed.

#### Scenario: No black overlay added for audit

- **WHEN** HDR idle/viewport audit is implemented
- **THEN** no unauthorized black-overlay fade or colorMode flash is added; existing local HDR behavior is preserved

### Requirement: 全局按压光晕 overlay 单例

系统 SHALL 提供全局单例 `HdrGlowOverlayRoot` Composable，AndroidView 包一个 `HdrGlowGLSurfaceView`，挂载于每个有按压光晕的 Activity 顶层（`MainActivity` 等），覆盖全窗口。挂载条件用 `Build.VERSION.SDK_INT >= UPSIDE_DOWN_CAKE`（设备能力门控），不随 HDR 开关卸载。每个 Activity 各挂一个（per-Activity 单例，非跨 Activity 共享）。

#### Scenario: MainActivity 顶层挂载全局 overlay

- **WHEN** Activity 且 API >= 34
- **THEN** `HdrGlowOverlayRoot` SHALL 挂载于 Activity 顶层 Composable 树，覆盖全窗口

#### Scenario: 多 Activity 各自挂载

- **WHEN** 多个有按压光晕的 Activity 共存（已核查：`MainActivity` 与 `VideoPlayerActivity`）
- **THEN** 每个 Activity SHALL 各挂一个 `HdrGlowOverlayRoot`，SurfaceView 不跨 Activity 共享；`VideoPlayerActivity` SHALL 补 provides `LocalHdrDisplayEnabled` + `LocalHdrGlowOverlayCoordinator`（当前缺失）

### Requirement: 按压光晕 coordinator 窗口坐标注册

系统 SHALL 提供 `HdrGlowOverlayCoordinator` + `LocalHdrGlowOverlayCoordinator`（CompositionLocal），API：`register(id, params)` / `update(id, params)` / `unregister(id)`，`params` 含 color(RGBA)/centerX-Y(窗口坐标)/radiusPx/peak/featherMul/cornerRadiusPx，并 SHALL 通过**可空子对象** `GlowNeighborhood?` 仅承载运动方向与拖尾强度。无运动时该字段 SHALL 为 `null` 且 SHALL NOT 构造新对象。MUST NOT 将邻域矩形 / 融球伙伴平铺进 `GlowPointParams`。MUST NOT 改用可变对象池复用 `GlowPointParams`——`glowPoints` 为 `SnapshotStateMap`，可变对象改字段不触发 Snapshot 失效会导致 overlay 读旧值不重绘。

布局回调 SHALL 只登记 `LayoutCoordinates` 引用（非 Snapshot）；窗口四角变换 SHALL 在查询/注册时刻由 `computeInteractiveChromeWindowQuad` 现算。composition 函数体内 MUST NOT 执行 `localToWindow` / `shape.createOutline` 或直写 `SnapshotStateMap`。组件离开 composition 时 SHALL 由 `DisposableEffect` onDispose unregister。

#### Scenario: 按压注册与注销

- **WHEN** 用户按压组件
- **THEN** 组件 SHALL `coordinator.register(id, params)` 注册按压点；松手或组件离开 composition SHALL `coordinator.unregister(id)`

#### Scenario: 窗口坐标实时更新

- **WHEN** 组件位置变化（滚动/动画/旋转）
- **THEN** 光晕中心 SHALL 跟手更新为当刻窗口坐标

#### Scenario: 无运动时零邻域分配

- **WHEN** `GlowNeighborhood` 为 `null`（静止按压）
- **THEN** shader 运动 uniform SHALL 清零，渲染与无拖尾路径等价
- **AND** SHALL NOT 为本光点构造邻域对象

#### Scenario: composition 内无矩阵变换

- **WHEN** 检查按压光晕几何上报实现
- **THEN** 四角 `localToWindow` SHALL 只出现在 `computeInteractiveChromeWindowQuad` 纯函数内
- **AND** composable 函数体内 MUST NOT 把 `LayoutCoordinates` 写入 Snapshot state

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

### Requirement: 光晕包络柔化且不下调既有下限

按压光晕的包络 SHALL 在既有窄核基础上叠加次级 halo、极角方向扰动与沿运动方向的拖尾，并用距离场域 `glowSmoothMin` 将主核与偏心柔球取并集。系统 MUST NOT 下调任何既有 `peak` / `alpha` / `feather` / `scale` 下限值。HDR 与 SDR 两条路径 SHALL 同步同一包络几何，仅峰值上限不同。光晕可见像素 SHALL 乘自身圆角矩形 `shapeMask`，MUST NOT 向邻居 SDF 外扩。

三项柔化量 SHALL 以相对比例表达：极角扰动幅度 `±0.06 – ±0.10`（相对光晕半径）；次级 halo 半径 `1.8×` 主层半径且其 alpha `0.28×` 主层（盖亮核边对比，不得摊宽主包络或加大 `SmoothUnionK`）；运动拖尾上限 `1.6×` 光晕半径。按住期间无论是否移动，SHALL 以瓣心距脉冲与柔球慢旋做呼吸，MUST NOT 抬峰值。叠加后整体峰值 SHALL NOT 高于既有峰值。

`shapeMask` SHALL 与背板共用同一条 SDF 覆盖率（`1 - smoothstep(-aa, 0, sdf)`，`GlowShapeMaskAaPx` 对齐 `UnifiedShapeAaFeatherPx`）。圆边内侧 MAY 只收 HDR 峰值（`GlowShapeHdrPeakSoftPx`），MUST NOT 用 `arcW`、额外弧线、keepout 或每帧 SDR `RuntimeShader` DstIn 冒充圆边 AA。

已登记 id 的光晕点更新 SHALL 直推 SurfaceView（`onPointsChanged`），MUST NOT 再写 Snapshot。

**NOT**：MUST NOT 以「更柔和」为由降低光晕强度、缩小半径或减弱可见度（mem-076）。MUST NOT 把两条路径统一到宽核。

#### Scenario: 边缘非正圆且核贴触点

- **WHEN** 用户按压组件产生光晕
- **THEN** 亮核 SHALL 贴在触点附近，MUST NOT 铺满整颗组件
- **AND** 边缘 SHALL 呈非正圆轮廓，扰动幅度落在半径的 ±0.06 – ±0.10

#### Scenario: 按住静止也呼吸

- **WHEN** 用户按住组件且指尖不移动
- **THEN** 光晕 SHALL 仍有瓣心距涨缩与柔球慢旋
- **AND** 中心峰值 SHALL NOT 高于既有峰值

#### Scenario: 移动时拖尾

- **WHEN** 用户按住并移动指尖
- **THEN** 光晕 SHALL 沿运动方向拉伸拖尾，长度 SHALL NOT 超过半径的 1.6 倍

#### Scenario: 柔化不变相提亮

- **WHEN** 次级 halo 与主层叠加完成
- **THEN** 叠加后整体峰值 SHALL NOT 高于既有峰值

#### Scenario: HDR 与 SDR 几何一致

- **WHEN** 分别在 HDR 开关开与关的状态下按压同一组件
- **THEN** 两者的光晕包络几何 SHALL 一致，仅峰值上限不同

### Requirement: 光晕 GL quad 缩至影响范围

`HdrGlowGLRenderer` 的 `drawQuad` SHALL 覆盖该光点影响范围的局部矩形（非全屏）。影响范围 SHALL 由纯函数按中心、半径、羽化、拖尾算出，并由单测断言包住全部可见像素且留余量。MUST NOT 因缩 quad 裁掉光晕边缘。

#### Scenario: quad 不裁可见像素

- **WHEN** 渲染任一 glow point
- **THEN** 覆盖矩形 SHALL 包住羽化外缘与最长拖尾
- **AND** 单测 MUST NOT 允许裁掉光晕边缘

### Requirement: HDR badge on in-scope still images only

The system SHALL draw an HDR label at the top-start of in-scope still images (article body, fullscreen, table cells) when HDR will actually render. Video blocks and video covers MUST NOT show an HDR badge. Badge copy MUST go through DisplayCopyGateway / Display text components.

#### Scenario: HDR still shows badge

- **WHEN** an article body image is Ultra HDR and HDR display is on and capable
- **THEN** an HDR badge MUST appear at the top-start of the image

#### Scenario: Video cover has no HDR badge

- **WHEN** an in-article video cover is shown
- **THEN** no HDR badge MUST be drawn on the video component

### Requirement: 界面显示组与横屏开关 release 化

设置页 HDR 显示开关所在组 SHALL 更名为「界面显示」；直板机横屏开关 SHALL 仅在直板机显示并移入该组，且在 release 构建同样生效（存储读取不再被 debug 条件清零）。平板与折叠大屏默认已支持横屏父子级，MUST NOT 再显示该开关。

#### Scenario: release 横屏开关生效

- **WHEN** release 构建直板机用户在「界面显示」组打开直板机横屏开关
- **THEN** 直板机可旋转进入横屏双栏布局，行为与 debug 一致

#### Scenario: 大屏不显示直板机横屏开关

- **WHEN** 平板或折叠大屏（短边 ≥ 600dp，或铰链分隔）用户打开更多设置
- **THEN** 「界面显示」组 MUST NOT 出现直板机横屏分栏开关；若本机支持 HDR，组内仅保留 HDR 显示

#### Scenario: 组标签更新

- **WHEN** 直板机用户查看该设置组
- **THEN** 组标签显示「界面显示」，组内含 HDR 显示与直板机横屏开关（HDR 在上、横屏在下），设置横屏 L2 与竖屏 overlay 两种形态一致；开关行保持 `UnifiedSwitch` 原实现不动

### Requirement: Mini-player progress stays off the HDR layer

迷你播放器进度环里，还没播放的部分 MUST 比改动前更淡。已经播放的部分 MUST 使用普通主题色，MUST NOT 画进高动态层。真机看过之后，进度环的高动态效果已拿掉。系统 MUST NOT 为进度环再加一层高动态，也 MUST NOT 把主窗口改成高动态。未播放部分的减淡 MUST 仍然减淡。

停止后的 3 秒倒计时，进度环 MUST 改用错误色（与播客全页停止按钮同一类颜色）。圆内的停止图标 MUST 保持与播放、暂停相同的前景色，MUST NOT 改成红色。

#### Scenario: Played arc is ordinary theme color

- **WHEN** 迷你播放器正在显示播放进度
- **THEN** 已播放弧 MUST 为普通主题色
- **AND** 未播放弧 MUST 更淡
- **AND** 画面上 MUST NOT 因此多出高动态绘制

#### Scenario: Stop countdown ring uses the stop color

- **WHEN** 双击停止后的 3 秒倒计时正在走
- **THEN** 进度环 MUST 使用错误色
- **AND** 圆内图标 MUST 仍是与播放、暂停相同的前景色

#### Scenario: The existing HDR layer is not used for the ring

- **WHEN** 迷你播放器画出进度环或停止倒计时环
- **THEN** 它 MUST NOT 登记到高动态光晕层
- **AND** 系统 MUST NOT 新增高动态表面、采样源或常驻绘制层

### Requirement: Mini-player chrome adds no glass sample

迷你播放器的按压、缘光和进度环 MUST NOT 新增模糊或液态玻璃的采样层。圆 MUST 继续留在底岛玻璃层外面，并继续使用底岛现有的采样。上下缘光 MUST 只作为现有外条缘光的附加装饰，MUST NOT 自建着色器或新的采样源。

#### Scenario: No new sample source

- **WHEN** 迷你播放器显示按压光晕、上下缘光或进度环
- **THEN** 模糊和液态玻璃的采样层数量 MUST 与改动前相同
- **AND** 高动态绘制层数量 MUST 仍是现有的一层
