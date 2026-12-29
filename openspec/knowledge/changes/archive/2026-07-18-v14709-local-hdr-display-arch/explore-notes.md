---
type: Explore Notes
title: Explore — v14709-local-hdr-display-arch
description: Phase 1 探索结论（req-to-deliver）。局部 HDR 架构改造。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-17T16:35:00+08:00
change: v14709-local-hdr-display-arch
---

## 探索元数据

- `investigator`: skipped — plan 阶段已用 3 个 explore 子agent 完整探索 HDR/图片/视频三条链路，plan 已列明全部改动点与文件路径，主线程 Read/grep 即可，符合"用户已指明文件/模块"跳过条件。
- `graphify_bootstrap`: exists — `graphify-out/graph.json` 115.7M 已存在，query 返回 183 节点但收敛到通用 Screen/media3（HDR 为本次新增能力，图节点尚不存在），依赖 plan 阶段探索结论。
- `version_bump`: 1.4.7.08 → 1.4.7.09（versionCode 14708→14709），INIT 已确认记入。
- `doc_refresh`: README.md 新增「局部 HDR」章节 + UPGRADE.md 新增 1.4.7.09 条目。

## 需求边界

### 目标

主窗口回 SDR，解决整窗 HDR 导致的功耗↑/发热/非 HDR 资源变暗/截图亮度异常；光晕、HDR 图片（含正文内联）、HDR 视频（全屏+正文内联）走真正的局部 HDR（SurfaceView 载体 + per-layer API）。新增 HDR 显示开关（默认开，关闭后一切 HDR 回落 SDR），纳入个人配置导入导出。

### 关键事实（官方文档）

- Android 没有 `setLayerHdrProperties`，真正 per-layer HDR API 是 `SurfaceControl.Transaction.setDesiredHdrHeadroom`（API 35）和 `setExtendedRangeBrightness`（API 34）。
- 局部 HDR 载体必须是 `SurfaceView`（或自建 `SurfaceControl` 子 layer），不是 Compose Composable。Compose subtree 内 HDR 颜色 / AGSL shader 在 SDR 窗口里做不到。
- TextureView 强制 tone-map HDR→SDR，不能做 HDR 视频/图片。
- Ultra HDR 静图（Gainmap）官方路径要求窗口切 `COLOR_MODE_HDR`；per-layer 需自己用 SurfaceView + AGSL 解 gainmap。Gainmap API 34+。
- 窗口 HDR mode 副作用：SDR 内容被 dim、功耗上升、截图变 SDR —— 正是当前问题根因。

### 当前状态（来自 plan 阶段 explore 子agent）

- `MainActivity` 整窗 `COLOR_MODE_HDR`（Manifest `android:colorMode="hdr"` + 运行时 `window.colorMode`）→ 整窗 SDR 被压暗、功耗↑、发热、截图变 SDR。
- 按压光晕用 Compose `ExtendedSrgb` peak=3.4/3.6 + `BlendMode.Plus`，依赖整窗 HDR。
- 图片：Coil 3.4 全 SDR，无 Gainmap/Ultra HDR 处理，正文 jpg 走 RGB_565，`toBitmap().copy()` 丢 gainmap。
- 视频：Media3 ExoPlayer 1.5.1 + TextureView（强制 SDR），`VideoPlayerActivity` 无 colorMode=hdr。
- 无任何 per-layer HDR 机制。

## 架构锚点（来自 memory §架构锚点 + plan）

- **mem-039** 液态玻璃开关 `LocalLiquidGlassEnabled` 须在应用根 Composable 树顶层注入；unified 组件只读 CompositionLocal，子树禁止覆盖 provides。→ 本次 `LocalHdrDisplayEnabled` 同范式，顶层注入。
- **mem-070** 按压形变/缩放/光晕物理须 `UnifiedInteractiveChromePhysics` + `UnifiedInteractiveChromeState`；禁止复活 `UnifiedButtonPressEffect.kt` 或旁路 duplicate。→ Phase 5 光晕 overlay 须复用现有 state/physics，不得另起。
- **mem-031** 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；`ImageBlockView` 禁止分叉。→ Phase 4 HDR 图片内联须在 `ArticleImageBlockContent` 内分支，不分叉入口。
- **mem-053** 全屏 hero 进/出须容器四角插值形变，禁止全屏层 `graphicsLayer` scale/pivot 替代。→ Phase 3 全屏图片切窗口 colorMode 不得破坏现有 hero 形变。
- **mem-006** Feed 封面须单例 Coordinator + 优先 DataStore 灌 Coil。→ 图片 HDR 改造不破坏现有封面 Coordinator。

## 风险

| 风险 | 影响 | 应对 |
|---|---|---|
| SurfaceView 在 LazyColumn 打洞、z-order、滚动复用 | Phase 4/2B 列表性能、视觉割裂 | POC 验证 SurfaceView 在 LazyColumn 可用性；必要时用 setZOrderMediaOverlay |
| 内联视频改 SurfaceView 后 Compose 叠封面/缓冲/error 蒙层失效 | Phase 2B crossfade 视觉、ANR 回归 | 封面用独立 SurfaceView 或视频 setZOrderOnTop + 蒙层下沉 Compose；跑 ANR 四册 |
| AGSL gainmap 合成公式移植 | Phase 4 HDR 图片正确性 | 参考官方 gainmap 公式；POC 验证 |
| per-layer HDR 最低 API 34/35 | 覆盖范围有限 | 低版本降级 SDR，可接受 |
| 光晕 overlay 与按压形变/跟手动画跨 Surface 同步 | Phase 5 跟手割裂、ANR | 复用 UnifiedInteractiveChromeState；POC 验证 |
| 切窗口 colorMode 闪烁/帧延迟 | Phase 3/2A 全屏切换 | 进入前预切；验收 |
| 截图仍变 SDR（官方限制） | 用户预期 | README 说明 |

## 历史记忆核对（Phase 1 必读 §：边界与禁区、架构锚点、流程偏好）

| mem | 条目 | 核对 |
|---|---|---|
| mem-003 | 液态玻璃方案 B/C | 已核对：本次不动液态玻璃开关，HDR 开关与之同卡片组但独立 |
| mem-004 | chip 边距铁律 | 已核对：本次不动 chip 边距/按压形变铁律值 |
| mem-039 | 液态玻璃开关顶层注入 | 已核对：LocalHdrDisplayEnabled 同范式顶层注入 |
| mem-070 | UnifiedInteractiveChromePhysics | 已核对：Phase 5 光晕 overlay 复用现有 state/physics |
| mem-076 | ANR 禁止降视觉/动效 | 已核对：本次是降级 HDR→SDR（用户开关），非为 ANR 降视觉；ANR 须架构修 |
| mem-079 | UnifiedTag 接 UnifiedInteractiveChrome | 已核对：Tag 光晕走同 chrome 体系 |
| mem-083 | UPGRADE/README 须覆盖全部大主题 | 已核对：doc_refresh 已纳入 |
| mem-098 | ANR/弹窗宽度/Tag 形变/方案 C 须 RegressionTest 死断言 | 已核对：本次新增 HDR 测试，不动现有死断言 |
| mem-031 | 正文 ImageBlock 统一入口 | 已核对：Phase 4 在 ArticleImageBlockContent 内分支 |
| mem-053 | 全屏 hero 容器四角插值 | 已核对：Phase 3 不破坏 hero 形变 |
| mem-043 | installDebug 验证 com.xmankevin.lightspot.debug | 已核对：QA 阶段用 debug 包名 |
| mem-056 | TDD 同步改单测 | 已核对：Phase 5 RED→GREEN→BUILD |
| mem-057 | Phase 1–6 必读 §测试与验证 + §实现陷阱 + mem-056 | 已核对 |
| mem-103 | Gradle 单测 CWD 常为 app/ | 已核对：源码锁测试含 ../app/src/ 回退路径 |
| mem-105/106/112 | 旋转相关 | 不适用：本次不动旋转 |
| mem-005 | 图片缓存以 Repository 为准 | 已核对：HDR 图片缓存仍走 Repository，原字节保留 gainmap |

## 改动点清单（来自 plan，按 Phase）

### Phase 0 — HDR 显示开关与全局降级门控
- 新增 `data/prefs/HdrDisplaySettingsDataStore.kt`（键 `hdr_display_enabled`，默认 true）
- `AppContainer.kt` 注入
- `ConfigExportImport.kt` 纳入导入导出（对齐 liquidGlassEnabled 范式：字段 132/导出 633,669/导入 1355/签名透传 485,942,1074,1204）
- `MoreSettingsScreen.kt` 144:181 液态玻璃卡片 Single→First，新增 HDR 卡片 Last
- 新增 `ui/unified/LocalHdrDisplayEnabled.kt`，MainActivity 顶层 provides

### Phase 1 — 主窗口回 SDR
- `AndroidManifest.xml` MainActivity 移除 `android:colorMode="hdr"`
- `MainActivity.kt` 251:254 移除 `window.colorMode = COLOR_MODE_HDR`
- `UnifiedInteractiveChrome.kt` 1189:1233 HDR 分支保留但 peak 被 clamp，Phase 5 再换 overlay
- `InteractiveChromeLightHdrGlowTest` 同步

### Phase 2A — HDR 视频全屏
- `AndroidManifest.xml` VideoPlayerActivity 64:72 加 `android:colorMode="hdr"`
- `VideoPlayerActivity.kt` 运行时 `window.colorMode = COLOR_MODE_HDR`
- 新增 `res/layout/exo_player_surface_view.xml`（surface_type=surface_view）
- `VideoPlayerView.kt` 189:207 全屏用 surface_view 布局

### Phase 2B — 正文内联 HDR 视频
- `VideoBlockView.kt` InlineDirectStreamContainer 改 SurfaceView
- 叠层重构：封面独立 SurfaceView 或视频 setZOrderOnTop + 蒙层下沉
- `HdrLayerController` 调 per-layer HDR API
- ExoPlayer `Format.colorInfo` 检测 HDR
- `ActiveVideoPlayerCoordinator` 协调 Surface 类型与 HDR 生命周期

### Phase 3 — HDR 图片全屏切窗口
- `ArticleScreen.kt` 454:494 全屏路径检测 `hasGainmap()` → 切窗口 colorMode，退出切回；避免 `toBitmap().copy()` 丢 gainmap
- `UnifiedImage.kt` 103:125 HDR 源禁用 RGB_565
- `ImageCacheMime.kt` 6:12 扩展 heic/avif/jpeg_r MIME

### Phase 4 — 正文内联 HDR 图片局部 HDR
- 新增 `data/display/HdrCapabilitiesRepository.kt`
- 新增 `data/display/HdrLayerController.kt`
- 新增 `data/image/HdrImageDetector.kt`
- 新增 `ui/unified/hdr/HdrImageSurfaceView.kt`（AndroidView{SurfaceView} + AGSL gainmap 合成）
- `ArticleBodyImage.kt` ArticleImageBlockContent HDR 源走 HdrImageSurfaceView

### Phase 5 — 按压光晕 SurfaceView overlay HDR
- 新增 `ui/unified/HdrGlowOverlaySurfaceView.kt`
- `UnifiedInteractiveChrome.kt` 1289:1335 三态门控：不 capable→SDR / capable+开→overlay / capable+关→SDR

### 版本与文档
- `app/build.gradle.kts` 217:218 versionCode 14708→14709、versionName 1.4.7.08→1.4.7.09
- `README.md` 新增「局部 HDR」章节
- `UPGRADE.md` 新增 1.4.7.09 条目

## 待确认问题

- 无（plan 已全部确认，INIT 已过关）
