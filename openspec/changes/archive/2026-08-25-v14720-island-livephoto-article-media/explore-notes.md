---
type: Explore Notes
title: Explore — v14720-island-livephoto-article-media
description: Phase 1 探索结论（req-to-deliver）。路径 explore-then-analyst；底栏岛 + HDR/Live 角标 + Live Photo + 文章表格嵌图。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-22T23:58:00+08:00
change: v14720-island-livephoto-article-media
---

# Phase 1 探索 — v14720 底栏岛 / Live Photo / 文章媒体

## 元信息

- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已存在，跳过 bootstrap；三轮 query：底栏+HDR overlay 收敛 `UnifiedBottomCapsuleBar` → `UnifiedInteractiveChromePanelHost` → `HdrGlowOverlayCoordinator`；图片/HDR 以 `UnifiedImage` / `HdrVerificationScreen` / `ArticleScreen.FullscreenImageOverlay` 为中心（图过宽）；表格以 `ArticleTableBlockView` → `DisplayRichText` → `UnifiedImage`，`orderedMediaGalleryItems` 未与 Table 同簇。
- `investigator: used` — 大仓且四域 >3 模块；结论见下「代码现状」。
- INIT：`all-one-change`；`explore-then-analyst`；版本 **1.4.7.20 / 14720**（from 1.4.7.19 / 14719）；README + UPGRADE；新分支待开发开关。
- 需求源：桌面 `LightSpot-底部导航岛方案.md` + INIT 追加 R1–R3。

## 历史记忆核对

### 已核对（本需求必须遵守）

- **mem-003** C=Kyant Backdrop / B=Haze；岛与外条禁止用 Haze 冒充 C。
- **mem-067** 底栏在页 `hazeSource` 外；`resolveBottomToolbarChromeHaze` 优先 `LocalBottomBarHazeState`。
- **mem-069** TAB 与编辑栏共用 `UnifiedBottomCapsuleBar` + `ui/business/`；岛必须落在该壳内，禁止 Screen 另起底栏。
- **mem-070 / mem-073** 按压物理唯一内核；底栏预选须 `isPreviewed` + 统一 haptic。岛接手势后仍须预选/振动语义或明确替换。
- **mem-076** 禁关 Haze / tint-only / 拆可见形变。岛光晕不靠大幅缩小「露邻项」。
- **mem-081** 面板拖拽不降级玻璃（本 change 不改 Panel 拖，仅不触犯）。
- **mem-092 / mem-093 / mem-099** 后端策略与 Backdrop Local / GlassSampleSession；岛隐藏层须兄弟 `layerBackdrop`，禁自采样。
- **mem-117** 主窗 SDR；HDR 仅局部。Live+HDR 跟现有 per-layer / 全屏 colorMode，禁 MainActivity 整窗 HDR。
- **mem-039** `LocalLiquidGlassEnabled` 根注入。
- **mem-002** 正文 Cached 图 / GIF 交叉淡入规则；Live 动效不得破坏该分叉。
- **mem-045 / mem-053** 全屏画廊 Coordinator + hero **容器四角插值**；表内图接入须走同一 gallery/hero，禁 `graphicsLayer` scale 冒充。
- **mem-058** 用户可见文案走 DisplayCopyGateway / DisplayText；角标「HDR」「Live」亦须走展示层。
- **mem-001 / mem-078** Dialog 渐隐/滚动（本 change 不改弹窗壳则不适用实现，仅不触犯）。
- **mem-079** Tag 禁 Popup 双体系；角标若用 UnifiedTag 须走统一 chrome。
- **mem-125** 禁调 BottomBar scrim 换对比。
- **mem-071 / mem-004** chip 边距铁律；岛不改顶栏 chip 冻结 dp。
- **mem-124**（RAG/规则）HDR 光点拖动 `onPointsChanged` 直推。
- **mem-122** Kyant clip AABB；岛 shape 同 SDF 覆盖率。
- **mem-119** 融球已拆除；岛不是融球桥。
- **mem-115** HDR 调试用内嵌样本页；Live debug **应对齐该模式**。

### 不适用

- mem-007 冷启动 Feed；mem-145/147 工具链拆批/Daemon JVM（本版非升 AGP）；mem-066 FLAG_BLUR_BEHIND（不改 Panel dim）。

### 待确认

- **mem-073 / 岛预选**：已锁 `preview-on-island-snap`（岛对准槽位预选 + 统一 haptic；外条不再整板按瘪）。

## 代码现状（explore）

### A 底栏岛

- 壳：`UnifiedBottomToolbar.kt` `UnifiedInteractiveChromePanelHost` **整板**弹簧/光晕；子项仅 `HitZone`。
- 调用：`BottomToolbarNavBar`（TAB）、`InferenceTaskListScreen` 编辑栏；Rail 另 PanelHost（**不改**）。
- 采样：`preferPageContentBackdrop` + mem-067。无 CombinedBackdrop、无滑动岛。
- 桌面方案已锁：catalog 双源采样；非 TAB 按住才有岛；光晕按岛尺寸裁切。

### B HDR 角标

- 检测：`HdrImageDetector`；门控 `shouldRenderHdr` + `LocalHdrDisplayEnabled`。
- 正文块图：`ArticleBodyImage` 有 per-layer HDR；**无「HDR」角标**。
- 视频封面：`VideoBlockView.CoverThumbnail` → `UnifiedImage`。**STOP_1 用户调整：视频组件不打 HDR 角标**（封面/播放器均不打）。
- 全屏：`ArticleScreen` 保存钮 `BottomEnd` `UnifiedCircleButton`；无 Live 播放钮。
- Debug：`HdrVerificationScreen` + `ChildPaneRoute.HdrVerification` + `MoreSettingsScreen`。

### C Live Photo

- **app 源码无** Live/Motion Photo / XMP MicroVideo / 厂商 companion 解析。
- 图片无长按播放；全屏无 Live 钮。
- 可复用：`UnifiedAnimatedImage`（GIF）、Media3、HDR 调试页骨架、全屏 `UnifiedCircleButton` 工具条。

### D 表格嵌图

- 解析：`ArticleContentParser` `<table>` → `TableBlock`，cell `<img>` → `InlineImageSpan`。
- 渲染：`ArticleTableBlockView` → `DisplayRichText` → `UnifiedImage`（约 120dp），**无 click**。
- `orderedMediaGalleryItems` **只收顶层 ImageBlock/SvgBlock**（及引用/折叠内 ImageBlock），**不 walk Table**。
- 测试仅 ithome fixture；**无 leiphone**。对照文 https://www.leiphone.com/category/industrynews/6sNCkUYytWV6ixlf.html 为多列表格嵌图。

## 版本 / 文档（记入 state，Phase 3/5 落地）

- `versionName` 1.4.7.19 → **1.4.7.20**；`versionCode` 14719 → **14720**。
- 刷新 `README.md`、`UPGRADE.md`。
- 分支名建议 `feature/v14720-island-livephoto-article-media`（开发开关执行）。

## 需求分析报告：1.4.7.20 底栏岛与文章媒体

### 1. 问题定义

四件同一版本：① 底栏仍是整板按压，不像 iOS 液态岛；② 用户看不见哪些图/视频是 HDR；③ 实况图在 Android 端完全缺失；④ 雷峰网类表格嵌图布局异常且不能进全屏看图。核心是「统一玻璃底栏交互」+「统一图片组件媒体能力」两条产品线捆在同一发版。

### 2. 利益相关方

| 相关方 | 诉求 | 痛点 | 影响 |
|---|---|---|---|
| 终端用户 | 底栏跟手岛、看懂 HDR/Live、表内图可点 | 现底栏整板形变；无角标；表内图死图 | 直接 |
| 低端机 | 流畅 | 岛双玻璃 + Live 解码 + HDR 层 | 须分级，禁降视觉取巧 |
| 维护者 | 单壳底栏、单图片入口、单 gallery | 表格旁路 UnifiedImage/gallery | 必须收口 |

### 3. 约束

- 单 HDR overlay；主窗 SDR；B/C 分派；mem-067/069/076/117。
- Mobile：installDebug + 人工 QA；禁 androidTest。
- Live 多厂商标准；样本与验收不能靠资讯流偶发（对齐 mem-115）。
- 角标文案走 DCS；按钮用 UnifiedCircleButton；间距明确。

### 4. 风险

| 风险 | 可能 | 影响 | 思路 |
|---|---|---|---|
| 四域同 change 体量导致 QA 不可控 | 高 | 高 | 内部分阶段可验；过关仍一次发版 |
| 岛自采样 SIGSEGV | 中 | 高 | 兄弟层 + 单测 |
| OEM Live 格式不全 | 高 | 中 | 标准矩阵写进 spec；未知容器降级静态封面 |
| 表内图 hero 与 120dp 缩略尺寸冲突 | 中 | 中 | gallery 项 + 锚点与 ImageBlock 对齐 |
| Live+HDR 双解码掉帧 | 中 | 中 | 跟现有开关；长按才解视频 |

### 5. 建议方向（产品策略，非技术方案）

- **方向 A（与 INIT 已选 all-one-change 一致）**：同一版本一次交付四项，对用户是「底栏 + 看图能力」一次升级。优：无半残发版。劣：探索/实现面宽。
- **方向 B**：同版本但对外沟通分「底栏岛 / 媒体角标与 Live / 表格修复」三条验收故事。优：QA 可分镜。劣：仍是同一 change 工作量。
- **方向 C**：砍 Live 厂商全集只做 Google Motion Photo + iOS。优：可落地。劣：与用户「华米 OV + Harmony」书面范围冲突，**不默认采用**。

倾向记录：A+B 组合（一项 change，验收按三条故事）。C 须用户在 STOP_1 明确缩小范围才可。

### 6. 待确认问题

无（STOP_1 已关；Phase 2 挑战项见 critic-report）。

## STOP_1 已锁定（revise-explore 写入）

| id | 值 |
|----|-----|
| `stop1-d-image-scope` | `scope-article-fs-table`：仅资讯正文内嵌图、全屏看图、表格嵌图（不含 Feed 封面/头像/设置页） |
| `stop1-d-live-samples` | `samples-embed-apk`：Live debug 内嵌 APK 样本（对齐 HDR 调试页） |
| `stop1-d-video-hdr-badge` | **视频组件不打 HDR 角标**（用户书面调整，非原选项） |
| `stop1-d-table-hero` | `table-hero-required`：表内图必须同等 hero + 锚点 |
| `stop1-d-live-vendors` | `vendors-all-this-version`：本版一次做齐全部标准 |
| `stop1-surface` | `mobile-native` |
| `stop1-d-island-preview` | `preview-on-island-snap` |
| `stop1-gate` | `next-critic` |

R1 收窄：HDR 角标只打在**图片**（正文/全屏/表内）；视频封面与视频组件不打。Live 角标仍按图片 Live 资源打（范围同 image-scope）。

## 建议 surface

`mobile-native`（未写入 state，待 STOP_1 Ask）。
