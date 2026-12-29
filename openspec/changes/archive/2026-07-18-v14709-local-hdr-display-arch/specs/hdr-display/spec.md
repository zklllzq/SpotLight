## ADDED Requirements

### Requirement: HDR 显示总开关

系统 SHALL 提供 HDR 显示总开关（`HdrDisplaySettingsDataStore`，键 `hdr_display_enabled`，默认 `true`），通过 `LocalHdrDisplayEnabled` 在 Compose 树顶层提供。关闭后一切 HDR 展示（按压光晕、HDR 图片、HDR 视频）SHALL 回落 SDR 渲染：不创建任何 HDR overlay SurfaceView、不切任何窗口 colorMode、不调任何 per-layer HDR API。

#### Scenario: 用户关闭 HDR 开关后光晕走 SDR

- **WHEN** 用户在设置页关闭「HDR 显示」开关且设备 HDR capable
- **THEN** 按压光晕 SHALL 走 SDR 白（peak=1 + BlendMode.Plus），不创建 `HdrGlowOverlaySurfaceView`、不调 per-layer HDR API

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

系统 SHALL 对按压光晕实现三态门控：设备不 capable → SDR 光晕（原 Compose 绘制 peak=1 + Plus）；设备 capable + HDR 开关开 → `HdrGlowOverlaySurfaceView` 自渲染 HDR 光晕；设备 capable + HDR 开关关 → SDR 光晕。光晕 overlay SHALL 复用 `UnifiedInteractiveChromeState` / `UnifiedInteractiveChromePhysics`（mem-070/079），不得旁路 duplicate。

#### Scenario: capable 设备开关开走 HDR overlay

- **WHEN** HDR capable 设备且 HDR 开关开且用户按压组件
- **THEN** 光晕 SHALL 走 `HdrGlowOverlaySurfaceView` 自渲染 HDR，peak>1 超白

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
