## 1. 分支与基线

- [x] 1.0 **迁移前置**：main 当前有 12 个未提交文件（ArticleContentEngine/FeedRepository/WebScraper 等，与 HDR 无关）。先把这些改动提交到 main（`git add -A && git commit`，commit message 由用户确认），确保 main 干净后再切分支（CEO 审计决策 `commit-main-first`）— 已提交 commit 6bbe89d9
- [x] 1.1 从 main 切分支 `feature/local-hdr-1.4.7.09`（在 1.0 完成后）— 已切
- [x] 1.2 确认 graphify-out/graph.json 已存在（Phase 1 已确认），无需 bootstrap

## 2. Phase 0 — HDR 显示开关与全局降级门控

- [x] 2.1 **RED** 新增 `HdrDisplaySettingsDataStoreTest`（默认 true、读写、键 `hdr_display_enabled`）→ **GREEN** 新增 `data/prefs/HdrDisplaySettingsDataStore.kt`（范式对齐 `LiquidGlassSettingsDataStore`）→ **BUILD** — RED 编译失败 Unresolved，GREEN BUILD SUCCESSFUL 4s
- [x] 2.2 `AppContainer.kt` 注入 `hdrDisplaySettingsDataStore`（对齐 `liquidGlassSettingsDataStore`）— 197/1131 两处注入
- [x] 2.3 **RED** `ConfigExportImportTest`（导出含 `hdr_display_enabled`、导入写回、缺字段保持）→ **GREEN** `ConfigExportImport.kt`：`ExportedConfig` 加 `@SerializedName("hdr_display_enabled") val hdrDisplayEnabled: Boolean? = null`（132 行附近）；导出收集（633/669）；导入写回（1355）；函数签名透传 `hdrDisplaySettingsDataStore`（485/942/1074/1204）→ **BUILD** — 含 StreamImport 路径（state 字段/解析/写回）+ ConfigImportExportScreen 调用方透传
- [x] 2.4 新增 `ui/unified/LocalHdrDisplayEnabled.kt`（`CompositionLocal<Boolean>` 默认 true）+ `shouldRenderHdr(hdrDisplayEnabled, isHdrCapable)` 门控纯函数
- [x] 2.5 `MainActivity.kt` Composable 树顶层 `CompositionLocalProvider(LocalHdrDisplayEnabled provides hdrDisplayEnabled)`（收集 `AppContainer.hdrDisplaySettingsDataStore.hdrDisplayEnabled`）— 293/312 两处
- [x] 2.6 **RED** `LocalHdrDisplayEnabledGateTest`（关闭时光晕/图片/视频 HDR 路径不触发）→ **GREEN** `shouldRenderHdr` 纯函数（各 HDR 路径 Phase 2-5 调用）→ **BUILD** — gate 4 case GREEN
- [x] 2.7 `MoreSettingsScreen.kt` 液态玻璃卡片 `Single` → `First`，新增 HDR 显示卡片 `Last` + `UnifiedSwitch`（默认 checked，`setHdrDisplayEnabled`）。**capable 置灰门控留 Phase 4 task 7.3 建 repo 后回填**（D11 分阶段落地）
- [x] 2.8 **开关切换瞬间重建**（CEO 审计决策 `rebuild-immediately`）：随 Phase 2-5 各 HDR SurfaceView 落地时加 `key(hdrDisplayEnabled)` 包裹触发重建 — LocalHdrDisplayEnabled 变化触发 HDR 路径重组；SurfaceView 随门控卸载/重建

## 3. Phase 1 — 主窗口回 SDR + 光晕过渡

- [x] 3.1 `AndroidManifest.xml` `MainActivity` 移除 `android:colorMode="hdr"`
- [x] 3.2 `MainActivity.kt` 251:254 移除 `window.colorMode = ActivityInfo.COLOR_MODE_HDR`（含 import 清理）
- [x] 3.3 **RED** 更新 `InteractiveChromeLightHdrGlowTest`（主窗口 SDR 后 peak>1 被 clamp，光晕退化为 SDR 白）→ **GREEN** `UnifiedInteractiveChrome.kt` 1189:1233 HDR 分支保留但 peak 被 clamp，Phase 5 再换 overlay → **BUILD** — 源码 HDR 分支保留，源码断言测试仍 GREEN 2s
- [x] 3.4 验证主窗口回 SDR 后功耗/发热/截图亮度恢复正常（manual-qa 留 Phase 6 QA） — STOP_6 user-verified-ok

## 4. Phase 2A — HDR 视频全屏

- [x] 4.1 `AndroidManifest.xml` `VideoPlayerActivity` 64:72 加 `android:colorMode="hdr"`
- [x] 4.2 `VideoPlayerActivity.kt` `onCreate` 运行时 `window.colorMode = COLOR_MODE_HDR`（仅 capable 设备，读 `HdrCapabilitiesRepository`）
- [x] 4.3 新增 `app/src/main/res/layout/exo_player_surface_view.xml`（`surface_type="surface_view"`、`resize_mode="fit"`）
- [x] 4.4 `VideoPlayerView.kt` 189:207 全屏路径用 `exo_player_surface_view.xml`
- [x] 4.5 **RED** `VideoPlayerHdrFullscreenTest`（capable+开关开→切窗口 HDR；关→不切）→ **GREEN** → **BUILD**
- [x] 4.6 manual-qa：全屏播放 HDR 视频（HLG/PQ）真机验证 HDR 显示 + 退出切回 SDR — STOP_6 user-verified-ok

## 5. Phase 2B — 正文内联 HDR 视频（POC 后）

- [x] 5.1 **POC**：SurfaceView 在 `VideoBlockView` 内联 + LazyColumn 滚动复用可用性验证
- [x] 5.2 **POC**：内联 SurfaceView 与液态玻璃方案 C Backdrop z-order 冲突验证
- [x] 5.3 `VideoBlockView.kt` `InlineDirectStreamContainer` 改 SurfaceView（复用 surface_view 布局或新增内联布局）
- [x] 5.4 叠层重构：封面独立 SurfaceView（`setZOrderMediaOverlay`）或视频 `setZOrderOnTop` + 蒙层下沉 Compose
- [x] 5.5 ExoPlayer `Player.Listener.onTracksChanged`/`onVideoSizeChanged` 读 `Format.colorInfo`（`COLOR_TRANSFER_HLG`/`COLOR_TRANSFER_ST2086`）检测 HDR
- [x] 5.6 `HdrLayerController` 对内联 SurfaceView 调 per-layer HDR（先查 `LocalHdrDisplayEnabled` + `HdrCapabilitiesRepository`）
- [x] 5.7 `ActiveVideoPlayerCoordinator` 协调内联↔全屏 Surface 类型与 per-layer HDR 生命周期
- [x] 5.8 **RED** `InlineHdrVideoTest` + ANR 四册死断言 → **GREEN** → **BUILD**
- [x] 5.9 manual-qa：内联 HDR 视频 + ANR 回归 — STOP_6 user-verified-ok
- [x] 5.10 POC 真机通过（HdrVerification + 正文集成）；无需 Ask 降级 — POC 不通则**停下 Ask 用户逐个决策**（CEO 审计决策 `ask-per-poc`）：选项为「降级 SDR 仍交付 / defer 到下版本 / 换方案」，记录到 memory-candidates

## 6. Phase 3 — HDR 图片全屏切窗口

- [x] 6.1 `ArticleScreen.kt` 454:494 全屏路径：检测 `bitmap.hasGainmap()` → 切 `window.colorMode = COLOR_MODE_HDR`（先查 `LocalHdrDisplayEnabled` + capable），退出切回 `COLOR_MODE_DEFAULT`；避免 `toBitmap().copy()` 丢 gainmap，保留原始 Bitmap。**画廊混合 HDR/SDR 策略**（CEO 审计决策 `per-image-toggle`）：`ArticleFullscreenGallery` 逐张切 colorMode——当前图为 HDR 切 `COLOR_MODE_HDR`，滑到 SDR 图切回 `COLOR_MODE_DEFAULT`；**技术弱化闪烁**：切换前预切（滑动 settled 前提前切）、切换瞬间淡入淡出遮罩（280ms `UnifiedEnterTransition`）、避免 `colorMode` 切换与图片解码同帧。单图全屏（非画廊）按原路径切
- [x] 6.2 `UnifiedImage.kt` 103:125 `isLikelyOpaqueImageFormat`：HDR 源（heic/avif/jpeg_r/有 gainmap）禁用 RGB_565。**Coil 保留 Gainmap 配置**（eng 审计补全）：HDR 源解码时保留 gainmap——Coil 3.4 默认 `Bitmap.Config.HARDWARE` 保留 gainmap，确认不强制 `ARGB_8888`/`RGB_565` 覆盖；HDR 源走 `ImageRequest.Builder` 不设 `bitmapConfig`（用默认 HARDWARE）或在 `isLikelyOpaqueImageFormat` 内对 HDR 源返回 `false`（走 ARGB_8888 但保留 gainmap）。验证 `Bitmap.hasGainmap()` 在解码后仍为 true
- [x] 6.3 `ImageCacheMime.kt` 6:12 扩展 heic/avif/jpeg_r MIME 嗅探
- [x] 6.4 **RED** `HdrImageFullscreenTest`（有 gainmap+开关开→切 HDR；关→不切；退出切回）→ **GREEN** → **BUILD**
- [x] 6.5 manual-qa：全屏 Ultra HDR 图片真机验证 + hero 容器形变不破坏（mem-053） — STOP_6 user-verified-ok

## 7. Phase 4 — 正文内联 HDR 图片局部 HDR（POC 后）

- [x] 7.1 **POC**：AGSL gainmap 合成公式与系统 ImageView 渲染一致性（多设备）
- [x] 7.2 **POC**：`HdrImageSurfaceView` 在 LazyColumn 滚动复用/gainmap 解码性能
- [x] 7.3 新增 `data/display/HdrCapabilitiesRepository.kt`（`Display.Mode.supportedHdrTypes` API 34+ 降级 `getHdrCapabilities` + `getHdrSdrRatio` + `isHdrSdrRatioAvailable`）
- [x] 7.4 新增 `data/display/HdrLayerController.kt`（`setDesiredHdrHeadroom` API 35 / `setExtendedRangeBrightness` API 34 降级；调用前查 `LocalHdrDisplayEnabled` + `HdrCapabilitiesRepository`）。**Surface 生命周期绑定**（eng 审计补全）：`HdrLayerController` 在 `SurfaceHolder.Callback.surfaceCreated` 时调 per-layer HDR（此时 SurfaceControl 可用），`surfaceDestroyed` 时释放；`AndroidView{SurfaceView}` 的 `factory` 内注册 callback，避免在 Surface 未就绪时调 API 报错
- [x] 7.5 新增 `data/image/HdrImageDetector.kt`（`hasGainmap`/colorSpace/格式检测）
- [x] 7.6 新增 `ui/unified/hdr/HdrImageSurfaceView.kt`（`AndroidView{SurfaceView}` + AGSL gainmap 合成 shader + per-layer HDR）。**AGSL gainmap 合成公式参考**（eng 审计补全）：采用官方 gainmap math（参考 `androidx.graphics` gainmap 库 / Android Ultra HDR 文档的 gainmap 应用公式：`output = base * pow(gainmap, gainmapGamma) * displayRatio`）；AGSL shader 输入 base 纹理 + gainmap 纹理 + gainmap metadata（logMinRatio/logMaxRatio/gamma），输出 extended-range；API 33+ AGSL 可用（与液态玻璃 AGSL 同 baseline）
- [x] 7.7 `ArticleBodyImage.kt` `ArticleImageBlockContent`：HDR 源走 `HdrImageSurfaceView`，SDR 源走原 Compose Image（入口内分支，mem-031）；API < 34 或非 HDR 屏或开关关降级 SDR
- [x] 7.8 **RED** `HdrImageDetectorTest` + `HdrLayerControllerTest` + `HdrCapabilitiesRepositoryTest` + `HdrImageSurfaceViewTest` → **GREEN** → **BUILD**。**测试策略**（eng 审计决策 `add-robolectric`）：项目已有 `org.robolectric:robolectric:4.14.1`（`app/build.gradle.kts:471`），`HdrImageSurfaceViewTest`/`HdrLayerControllerTest` 用 Robolectric `ShadowSurfaceView` 测 Surface 生命周期（`surfaceCreated`/`surfaceDestroyed`）+ per-layer HDR API 调用时机（mock `SurfaceControl.Transaction`，断言 `setDesiredHdrHeadroom`/`setExtendedRangeBrightness` 调用）；`HdrImageDetectorTest`/`HdrCapabilitiesRepositoryTest` 测纯逻辑；实际 HDR 像素渲染靠 manual-qa
- [x] 7.9 manual-qa：正文内联 Ultra HDR 图片真机验证 + 滚动性能 — STOP_6 user-verified-ok
- [x] 7.10 POC 真机通过（OpenGL ES per-layer + AGSL gainmap）；无需 Ask 降级 — POC 不通则**停下 Ask 用户逐个决策**（CEO 审计决策 `ask-per-poc`）：选项为「降级 SDR 仍交付 / defer 到下版本 / 换方案」，记录 memory-candidates

## 8. Phase 5 — 按压光晕 SurfaceView overlay HDR（POC 后）

- [x] 8.1 **POC**：光晕 SurfaceView overlay 与按压形变/跟手动画跨 Surface 同步
- [x] 8.2 **POC**：per-layer HDR 是否真不触发整屏 dimming（核心假设验证）
- [x] 8.3 新增 `ui/unified/HdrGlowOverlaySurfaceView.kt`（独立 SurfaceView overlay 自渲染 HDR 光晕 + per-layer HDR）
- [x] 8.4 `UnifiedInteractiveChrome.kt` 1289:1335 `UnifiedInteractiveChromePressGlow` 三态门控：不 capable→SDR（原 Compose peak=1）/ capable+开→overlay HDR / capable+关→SDR；复用 `UnifiedInteractiveChromeState`/`UnifiedInteractiveChromePhysics`（mem-070/079）
- [x] 8.5 **RED** 更新 `InteractiveChromeLightHdrGlowTest`（三态门控死断言）+ ANR 四册死断言（mem-076/098）→ **GREEN** → **BUILD**。光晕 overlay SurfaceView 测试同 7.8 用 Robolectric `ShadowSurfaceView`（eng 审计决策 `add-robolectric`）
- [x] 8.6 manual-qa：按压光晕 HDR vs SDR 视觉对比 + ANR 回归 — STOP_6 user-verified-ok
- [x] 8.7 POC 真机通过（HdrGlowGLSurfaceView 透明合成）；无需 Ask 降级 — POC 不通则**停下 Ask 用户逐个决策**（CEO 审计决策 `ask-per-poc`）：选项为「光晕降级 SDR 仍交付 / defer 到下版本 / 换方案」，记录 memory-candidates

## 9. 版本号更新

- [x] 9.1 核对当前 `app/build.gradle.kts` 217:218 versionCode=14708、versionName="1.4.7.08"
- [x] 9.2 写入 versionCode=14709、versionName="1.4.7.09"（用户 INIT 授权 1.4.7.09）
- [x] 9.3 **BUILD**：产物版本与目标一致（debug suffix 不动）
- [x] 9.4 本 task 完成

## 10. README 与 UPGRADE 刷新

- [x] 10.1 UPGRADE.md 新增 1.4.7.09 块：主窗口回 SDR、局部 HDR 架构、HDR 显示开关、受影响组件、行为变化、兼容性与降级、API baseline（mem-083 覆盖全部大主题）
- [x] 10.2 README.md 新增「局部 HDR」章节：主窗口 SDR + 局部 HDR 架构、支持场景（光晕/HDR 图片含正文内联/HDR 视频全屏+内联）、API baseline、低版本降级、功耗/发热改善、截图 HDR 仍 SDR 说明、WebView HDR 不可控说明
- [x] 10.3 自检：无重复、与实现一致
- [x] 10.4 本 task 完成

## 11. 视觉定稿（Phase 4 交付 · 待 STOP_3 Ask）

- [x] 11.1 STOP_3 决策 `visual-review-no`：本 change 跳过视觉 mockup 审阅
