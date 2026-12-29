---
type: Explore Notes
title: Explore — frosted-to-liquid-glass
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-02T00:20:00+08:00
change: frosted-to-liquid-glass
---

# Explore Notes — frosted-to-liquid-glass

## 元信息

- **investigator**: skipped — plan mode 阶段已完成等价的代码探索（FrostedChrome 调用图、Haze API 清单、API 31 分布、ConfigExportImport 范式、MyAiProfileScreen 结构、AGSL/RuntimeShader 现状）；graphify query 已收敛到 ≤4 社区（73/103/994/734），模块边界清楚
- **graphify_bootstrap**: exists — `graphify-out/graph.json` 已存在，直接 query；返回 91 节点，相关社区：
  - community 73：Frosted 体系（FrostedChrome、FrostedBarBackgroundLayer、FrostedLShapeChrome、TopBarFrostedHorizontalEdgeFade、frostedChromeBarColor、UnifiedTopBar）
  - community 103：设置子页/MyAiProfile 体系（MyAiProfileScreen、ProfileAccentSectionCard、ProfileTagSectionCard、ProfileReadingSectionCard、ProfileHeroCard、TopBarFrostedBackdropHost、UnifiedTopBarPageShell、SettingsSubpageLazyScaffold）
  - community 994：HorizontalScrollFade 体系（HorizontalChipEdgeFade、LazyRowWithFadeEdge、HorizontalScrollWithFadeEdge、VerticalScrollFadeOverlay）
  - community 734：UnifiedBottomToolbar

## 现状梳理

### 液态玻璃渲染管线（现状 = 毛玻璃）

| 维度 | 现状 |
|---|---|
| 模糊库 | `dev.chrisbanes.haze:haze:1.6.10`（`gradle/libs.versions.toml:19,60`） |
| 采样链路 | 顶栏每页 `rememberHazeState` + `hazeSource` → `hazeEffect`；底栏 `AdaptiveScaffold` 全屏 `hazeSource` → 胶囊 `FrostedBarBackgroundLayer`；横屏 L 形 `FrostedLShapeChrome` 共用 pageHazeState |
| 样式参数 | `blurRadius=20.dp` / `noiseFactor=0.15` / 单层 `HazeTint(barColor.copy(alpha=0.30/0.24))` |
| API 门控 | 7 处 `>= S`（API 31）降级分支：FrostedChrome.kt:91,93,260 / UnifiedTopBar.kt:159,163 / HorizontalScrollFade.kt:54 / UnifiedPanelBlur.kt:29 |
| AGSL/RuntimeShader | **0 处直调**；仅 `UnifiedPanelBlur.kt:32-37` 用 Compose `BlurEffect`（API 31+） |
| RenderEffect 直调 | **0 处** `android.graphics.RenderEffect` 直调 |

### FrostedChrome 调用图（9 个 internal 符号有外部调用）

- `frostedChromeBarColor()`：UnifiedBottomToolbar:116 / UnifiedTopBar:152 / TopBarFrostedBackdrop:45,82 / AdaptiveScaffold:39
- `frostedChromeScrimAlpha()`：UnifiedTopBar:153 / HorizontalScrollFade:71
- `applyFrostedBarStyle`：UnifiedTopBar:184
- `FrostedBarBackgroundLayer`：UnifiedBottomToolbar:136 + 内部 4 处
- `FrostedLShapeChrome`：TopBarFrostedBackdrop:123
- `NavigationRailFrostedStrip`：AdaptiveScaffold:50
- `TopBarFrostedHorizontalEdgeFade`：HorizontalScrollFade:63
- `LShapeRailHazeSamplingFill` / `LShapeTopBarHazeSamplingFill`：TopBarFrostedBackdrop:108,114
- `resolveChipEdgeFrostedHazeState`：HorizontalScrollFade:52
- **死代码**：`TopBarFrostedHorizontalPlate`（FrostedChrome.kt:228-247）无调用方 → 本 change 可清理

### 间接调用方（TopBarFrostedBackdropHost）

HomeScreen:1329 / ArticleScreen:1672 / AiSearchResultScreen:59 / InferenceTaskListScreen:532,961,1623 / TopicClassificationScreen:637 / PodcastScreen:263 / ReadLaterScreen:250 / SettingsSubpageScaffold:52,108

### 「我的习惯」页面现状

| 组别 | 容器 | 标签/内容 | 标题 | 可点击 |
|---|---|---|---|---|
| 关注主题 | `UnifiedCardContainer`（ProfileAccentSectionCard:444-482） | `UnifiedFlowTagRow` + 只读 `UnifiedTag`（501-509） | 卡片内自定义 Row（非 UnifiedSectionLabel） | 否 |
| 关注标签 | 同上 | 同上 | 同上 | 否 |
| 近期阅读 | `UnifiedCardContainer`（513-574） | `DisplayText` 列表 + 只读 `UnifiedTag`（分流，563-569） | 同上 | 是（打开文章） |

- 页面经 `SettingsSubpageLazyScaffold` → `TopBarFrostedBackdropHost` 已在 frosted 体系内
- `UnifiedCard`（L168-309）= 有 onClick + 按压动效；`UnifiedCardContainer`（L337-403）= 无点击纯容器
- 用户要求"统一卡片组件 + 统一标签组件" → 当前已用 `UnifiedCardContainer` + `UnifiedTag`（统一标签已满足）；待 Phase 2 确认是否要改用 `UnifiedCard` + `UnifiedSectionLabel` 拆标题结构

### 版本号与文档

- `app/build.gradle.kts:212-213`：`versionCode=14622` / `versionName="1.4.6.22"`
- 惯例：`versionCode` = 1+1+1+2 位拼接；构建号 < 10 保留前导零（14602 → "1.4.6.02"）
- 目标：`versionCode=14701` / `versionName="1.4.7.01"`（符合惯例）
- `README.md:5` 首部版本行；`UPGRADE.md:5` 元信息 + 记录格式 `## {version}（{YYYY-MM-DD}） {#upgrade-{digits}}` + `### 用户可感知/技术说明/迁移说明`

### 配置导入导出（ConfigExportImport.kt）

- `CONFIG_VERSION = 1`（L57）；`ExportedConfig`（L62-131）；Gson + JSON（ZIP 含播客音频）
- 版本校验：`version in 0..CONFIG_VERSION`（L874-880）
- 范式 A（不升 version 加布尔字段）：`Boolean? = null` + `@SerializedName` + 导出读 + 导入 `?.let { set...(it) }`（两处：writeToDataStores + ConfigExportImportStreamImport）
- 旧包缺字段 → Gson 得 null → `.let` 不执行 → 保留设备当前值
- 对照：`model_residency_enabled`（ExportedLlmSettings:360-363）+ `webSearchEnabled`（OnDeviceLlmDataStore:688-692，尚未纳入导入导出）

## 历史记忆核对（Phase 1 必做）

| mem-id | scene | 核对结果 |
|---|---|---|
| mem-001 | unified-dialog-fade | 不适用（本 change 不动 UnifiedDialog 长内容渐隐；未来扩展节点相关） |
| mem-002 | unified-image-crossfade | 不适用（本 change 不动图片 crossfade） |
| mem-003 | topbar-frosted-glass | **已核对** — 本 change 抬 minSdk 31 删除 API≤30 降级分支，与 memory 一致；Phase 7 须更新 memory（降级分支已不存在，scene 语义变化） |
| mem-004 | chip-layout-margins | **已核对** — plan 边距铁律遵守节已明确不动冻结数值；rim light Canvas 仅 matchParentSize 叠加，不改 chip 行 contentPadding/行高 |
| mem-020 | ai-insight-batch-merge | 不适用 |
| mem-021 | ai-insight-worker-claim | 不适用 |
| mem-033 | lazycolumn-key-dedup | 不适用 |
| mem-006/007/013/017/023/026/034/035 | 架构锚点（Feed/AI 速览/前台任务/NPU/能力生命周期） | 不适用（与液态玻璃渲染无关） |
| mem-015 | unified-panel-gesture | 不适用（本 change 不动统一面板手势；未来 UnifiedPanel 接入液态玻璃时相关）→ 待确认（未来扩展节点） |

## 新增 memory 候选（Phase 1 采集，Phase 7 合并）

- `[架构锚点] 液态玻璃全局开关 LocalLiquidGlassEnabled 须在应用根 Composable 树顶层注入，所有 unified 视觉组件读此 CompositionLocal 决定方案 B/C；子树禁止重复 provides | scene: liquid-glass-global-switch | source: Phase1 | confidence: high`
- `[实现陷阱] AGSL 液态玻璃（方案 C）须 RuntimeShader + RenderEffect.createRuntimeShaderEffect 单 pass 完成 blur+lensing+specular；按 params key 缓存 RenderEffect，动画期间 params 不变则零重建；推理期间不降级 | scene: liquid-glass-agsl-renderer | source: Phase1 | confidence: medium`（实现后验证升 high）

## 风险与缺口

| 风险 | 说明 |
|---|---|
| AGSL shader 真机调参 | 折射强度/specular 位置需真机反复验证；首版参数保守 |
| `RenderEffect.createRuntimeShaderEffect` 与 `hazeSource` 采样层兼容 | 开关开时不走 Haze 渲染，但采样源仍经 `hazeSource` 注册；需真机验证 shader 能否拿到图层 raster；失败回退为对内容层 `graphicsLayer` 直接套 RenderEffect |
| L 形横屏 AGSL 边缘处理 | `graphicsLayer { clip = false }` 容器内 shader 须覆盖 L 形拐角，无交界断层 |
| GPU 与 LLM 推理抢占 | **不允许降级**；靠 shader 单 pass + 降采样 + 静态不重算 + RenderEffect 缓存；真机验证推理耗时退化 < 5% |
| 多组件同屏 RenderEffect 缓存命中 | 顶栏+底栏+横屏 Rail 三处同屏，须确认 params 相同则复用同一 RenderEffect 实例 |
| 「我的习惯」卡片结构变更 | 用户要求"统一卡片组件"可能意味着从 `UnifiedCardContainer`+卡片内自定义 Row 标题 改为 `UnifiedCard` + `UnifiedSectionLabel` 拆标题结构；Phase 2 须确认视觉意图 |
| mem-003 语义变化 | minSdk 31 后 API≤30 降级分支删除，memory 条目须 Phase 7 supersedes 更新 |

## 待确认问题（Phase 2 critic 处理）

1. 「我的习惯」三组别"统一卡片组件"的精确视觉意图：保留 `UnifiedCardContainer`+卡片内标题（仅清理自定义 Row 改 UnifiedSectionLabel）？还是拆为 `UnifiedSectionLabel` 组标签 + `UnifiedCard` 内容卡？
2. 方案 C AGSL shader 首版参数（blurRadius/lensStrength/specularIntensity）的保守初始值
3. 液态玻璃开关说明文案"开启后顶栏底栏使用液态玻璃效果，需 Android 13+"是否需补充"全局视觉"语义
4. `TopBarFrostedHorizontalPlate` 死代码是否在本 change 一并清理
