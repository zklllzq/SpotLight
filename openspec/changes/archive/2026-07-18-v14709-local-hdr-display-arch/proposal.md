## Why

当前 `MainActivity` 整窗 `COLOR_MODE_HDR`（仅服务按压光晕的 Compose 超白绘制）导致整窗 SDR 内容被系统 dimming 压暗、屏幕功耗升高、设备发热、截图亮度异常。HDR 资源（Ultra HDR 图片、HDR 视频）当前完全按 SDR 显示，无 HDR 能力。需要一个 HDR 显示总开关 + 真正的局部 HDR 架构：主窗口回 SDR，仅光晕/HDR 图片/HDR 视频在出现 HDR 内容时走局部 HDR（SurfaceView 载体 + per-layer API），以大幅降低功耗与发热，并让界面与截图亮度恢复正常。

## What Changes

- **主窗口回 SDR**：移除 `MainActivity` Manifest `android:colorMode="hdr"` 与运行时 `window.colorMode = COLOR_MODE_HDR`，整窗回到 `COLOR_MODE_DEFAULT`，解决功耗/发热/变暗/截图。
- **HDR 显示总开关**：新增 `HdrDisplaySettingsDataStore`（键 `hdr_display_enabled`，默认 `true`），通过 `LocalHdrDisplayEnabled` 在 Compose 树顶层提供；关闭后一切 HDR 回落 SDR 渲染。纳入个人配置导入导出（对齐 `liquidGlassEnabled` 范式）。
- **设置页 UI**：`MoreSettingsScreen` 液态玻璃卡片组新增「HDR 显示」开关卡片（液态玻璃 `Single`→`First`，HDR 卡片 `Last`）。
- **HDR 能力检测**：新增 `HdrCapabilitiesRepository`（封装 `Display.Mode.supportedHdrTypes` / `getHdrSdrRatio`，API 34+ 降级）。
- **per-layer HDR 控制**：新增 `HdrLayerController`（封装 `SurfaceView.setDesiredHdrHeadroom` API 35 / `SurfaceControl.Transaction.setExtendedRangeBrightness` API 34 降级）。
- **按压光晕局部 HDR**：`UnifiedInteractiveChromePressGlow` 三态门控（设备不 capable→SDR / capable+开关开→SurfaceView overlay HDR / capable+开关关→SDR）。
- **HDR 图片全屏**：全屏图片屏检测 `hasGainmap()` → 临时切 `window.colorMode = COLOR_MODE_HDR`，退出切回；Coil 保留 Gainmap，HDR 源禁用 RGB_565，扩展 heic/avif/jpeg_r MIME。
- **HDR 图片正文内联局部 HDR**：新增 `HdrImageSurfaceView`（`AndroidView{SurfaceView}` + AGSL gainmap 合成），`ArticleImageBlockContent` HDR 源走该路径。
- **HDR 视频全屏**：`VideoPlayerActivity` Manifest 加 `colorMode=hdr` + 运行时切；`PlayerView` 改 `surface_view`。
- **HDR 视频正文内联**：`VideoBlockView` 内联改 SurfaceView + per-layer HDR；叠层重构（封面独立 SurfaceView 或视频 `setZOrderOnTop` + 蒙层下沉 Compose）；ExoPlayer `Format.colorInfo` 检测 HDR。
- **版本号**：1.4.7.08 → 1.4.7.09（versionCode 14708→14709）。
- **文档**：README 新增「局部 HDR」章节；UPGRADE 新增 1.4.7.09 条目。

## Capabilities

### New Capabilities
- `hdr-display`: HDR 显示总开关、HDR 能力检测、per-layer HDR 控制、局部 HDR 渲染载体（光晕 overlay / HDR 图片 SurfaceView / HDR 视频 SurfaceView）。

### Modified Capabilities
- `article-content-rendering`: 正文内联 HDR 图片与 HDR 视频局部 HDR 渲染（`ArticleImageBlockContent` HDR 分支、`VideoBlockView` SurfaceView + per-layer HDR）。
- `unified-image-crossfade`: HDR 图片全屏切窗口 colorMode + Coil 保留 Gainmap + HDR 源禁用 RGB_565 + MIME 扩展。
- `config-import-export`: 新增 `hdr_display_enabled` 字段导入导出（对齐 `liquidGlassEnabled` 范式）。
- `image-cache-repository`: HDR 图片原字节保留 Gainmap 元数据（缓存层不改，展示层保留）。

## Impact

- **代码**：`MainActivity`、`AndroidManifest.xml`、`UnifiedInteractiveChrome.kt`、`UnifiedImage.kt`、`ArticleBodyImage.kt`、`ArticleScreen.kt`、`VideoPlayerActivity.kt`、`VideoPlayerView.kt`、`VideoBlockView.kt`、`MoreSettingsScreen.kt`、`ConfigExportImport.kt`、`AppContainer.kt`、`ImageCacheMime.kt`、`ActiveVideoPlayerCoordinator.kt`；新增 `HdrDisplaySettingsDataStore`、`HdrCapabilitiesRepository`、`HdrLayerController`、`HdrImageDetector`、`LocalHdrDisplayEnabled`、`HdrImageSurfaceView`、`HdrGlowOverlaySurfaceView`、`exo_player_surface_view.xml`。
- **依赖**：Media3 1.5.1（已有）、Coil 3.4（已有）；AGSL（API 33+，已有液态玻璃用）；无新依赖。
- **API baseline**：Gainmap API 34+、per-layer headroom API 35、`setExtendedRangeBrightness` API 34；低版本降级 SDR。
- **测试**：ANR 四册回归 + `InteractiveChromeLightHdrGlowTest` 更新 + 新增 `HdrDisplaySettingsDataStoreTest`、`HdrImageDetectorTest`、`HdrLayerControllerTest`、`HdrImageSurfaceViewTest`、`LocalHdrDisplayEnabledGateTest`。
- **风险**：SurfaceView 在 LazyColumn 打洞/叠层；AGSL gainmap 一致性；光晕 overlay 跨 Surface 同步；内联视频叠层重构 ANR 风险（POC 验证）。

## 项目记忆合规

- **mem-039**（液态玻璃开关顶层注入）：`LocalHdrDisplayEnabled` 同范式，在 `MainActivity` Composable 树顶层 `CompositionLocalProvider`，子树禁止覆盖 provides。
- **mem-070**（UnifiedInteractiveChromePhysics）：Phase 5 光晕 overlay 复用 `UnifiedInteractiveChromeState` / `UnifiedInteractiveChromePhysics`，不得旁路 duplicate。
- **mem-031**（ArticleImageBlockContent 统一入口）：Phase 4 HDR 图片在 `ArticleImageBlockContent` 内分支，不分叉 `ImageBlockView`。
- **mem-053**（全屏 hero 容器四角插值）：Phase 3 切窗口 colorMode 不得破坏现有 hero 容器形变。
- **mem-076**（ANR 禁止降视觉/动效）：本次 HDR→SDR 降级是用户开关，非为 ANR 降视觉；Phase 5 overlay 引入 SurfaceView 若 ANR 须架构修，不为 ANR 降光晕形变。
- **mem-079**（UnifiedTag 接 UnifiedInteractiveChrome）：Tag 光晕走同 chrome 体系，Phase 5 不分叉。
- **mem-056**（TDD 同步单测）：Phase 5 RED→GREEN→BUILD，改行为同 task 同步改单测。
- **mem-083**（UPGRADE/README 覆盖全部主题）：doc_refresh 已纳入独立 Task。
- **mem-005**（图片缓存以 Repository 为准）：HDR 图片缓存仍走 Repository，原字节保留 gainmap。
- **mem-043**（installDebug 验证 debug 包名）：QA 阶段用 `com.xmankevin.lightspot.debug`。
