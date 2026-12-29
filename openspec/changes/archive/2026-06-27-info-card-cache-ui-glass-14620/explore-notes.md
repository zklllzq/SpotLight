---
type: Explore Notes
title: Explore — info-card-cache-ui-glass-14620
description: Phase 1 探索结论（资讯卡片统一缓存、Dialog 渐隐、图片 alpha 过渡、TopBar 毛玻璃）。
tags: [req-to-deliver, explore, phase-1, image-cache, unified-dialog, unified-topbar]
timestamp: 2026-06-27T00:00:00+08:00
change: info-card-cache-ui-glass-14620
---

# Explore — info-card-cache-ui-glass-14620

## 历史记忆核对

| 条目 | 状态 |
|------|------|
| `openspec/project-memory.md` | **不存在** — 无历史 memory 约束 |
| 既有 spec `image-cache-repository` | **已核对** — ConfigExportImport 流式 image_cache_data 已落地 |
| 既有 spec `unified-panel-scroll-fade` | **已核对** — 范围仅 UnifiedPanel；Dialog 需新 spec delta |

## graphify

- `graphify_bootstrap`: **exists**（`graphify-out/graph.json` 已存在，跳过 bootstrap）
- Query 1（ImageCache / FeedCard）：`ImageCacheRepository` → `DataStoreImageCacheRepository` → `AppContainer`；`FeedCard` 在 HomeScreen / UnifiedPanel / NativeArticleRenderer
- Query 2（Dialog/TopBar fade）：`UnifiedDialog`、`UnifiedTopBar`、`LazyColumnWithFadeEdge` / `VerticalScrollWithFadeEdge` 在 `HorizontalScrollFade.kt`；`UnifiedPanel` 已用渐隐

## investigator

- **used** — 大仓 + 多模块（封面/正文/配置 IO/顶栏/弹窗）；graphify 收敛到模块但需调用链细节

---

## 需求 1：资讯卡片统一数据源 + 全局缓存

### 现状架构

```
FeedCard / SwipeableFeedCard (HomeScreenComponents.kt)
  └─ FeedCardCoverImage → AsyncImage + FeedCoverImageCacheKeys
  └─ FeedCoverLoadCoordinator（失败 URL / loadEpoch）
  └─ ImageCacheMemory 懒读 data URI
ImageCacheRepository (单例 AppContainer) → ImageCacheDataStore (filesDir/image_cache/)
ConfigExportImport → streamImageCacheDataToJson / import allowlist
```

### 卡片入口（均应走同一 FeedCard 组件）

| 位置 | 文件 |
|------|------|
| 首页列表 | `HomeScreen.kt` → `SwipeableFeedCard` |
| AI 搜索结果 | `AiSearchResultScreen.kt` |
| 主题分类 | `TopicClassificationScreen.kt` |
| 面板选资讯 | `UnifiedPanel.kt` → `InfoSelectionPanelContent` |
| 正文内嵌 | `NativeArticleRenderer.kt` |

标题/封面来自 `FeedItem` 模型；封面加载**未**走 `UnifiedImage`，与正文图片键策略分离。

### Gap

1. **重复路径**：封面自建 AsyncImage listener；Coil 键 `feed_cover_v1|url` 与 `ArticleImageCacheKeys` / UnifiedImage 不共享
2. **一处缓存全局复用**：Repository 层已共享；问题在 **Coil 内存键不一致** + **FeedCoverLoadCoordinator.failedUrls** 阻断跨位置重试
3. **配置导入导出**：DataStore 层已支持；需验收 import 后各入口 `ImageCacheMemory` / Coordinator 状态同步
4. **用户澄清 — 超时重试**：封面失败 → logo 兜底 → URL 进 `failedUrls`；**仅** `notifyFeedRefreshCompleted` / `notifyCoverAvailable` 清除。同 URL 在其他页面/再次进入**不会**自动重试 → **需改 Coordinator 策略**（可见时重试或 TTL 过期重试，非整 feed 刷新）

### 建议触点

`FeedCoverLoadCoordinator.kt`、`HomeScreenComponents.kt`（FeedCardCoverImage）、`FeedCoverImageCacheKeys.kt`、`ImageCacheRepository.kt`、`ConfigExportImport.kt`、`HomeViewModel.kt`

---

## 需求 2：UnifiedDialog 内容区上下渐隐

### 现状

- `UnifiedDialog.kt`：`Column` + `verticalScroll`，**无**上下渐隐
- 参考实现：`LazyColumnWithFadeEdge` / `VerticalScrollWithFadeEdge`（`HorizontalScrollFade.kt`）— 上层遮罩，非 DstIn 裁内容
- `UnifiedPanel` 已用 `LazyColumnWithFadeEdge` + `LocalCardPanelBackground`

### Gap

- `openspec/specs/unified-panel-scroll-fade` **不含** Dialog → 需 delta spec 或新 capability
- 改法：content scroll 区包 `VerticalScrollWithFadeEdge(scrollState, backgroundColor = surfaceContainerHigh)`；header/footer 在 fade 外

### 建议触点

`UnifiedDialog.kt`、`HorizontalScrollFade.kt`（复用 overlay，不改 panel 冻结边距）

---

## 需求 3：缩略图 → 大图 alpha 过渡

### 文章正文（已有部分实现）

`NativeArticleRenderer.kt` → `ImageBlockView`：

- Preview：`UnifiedImage` + `ArticleImageCacheKeys.preview`
- HD：`SingletonImageLoader` + `ArticleImageCacheKeys.full` → `ImageBlockHdBitmapCache`
- `hdAlpha` animateFloat 300ms 叠化；preview 层 HD=1 后仍保留（靠重叠掩盖）

### Feed 封面

- 单次 76dp 解码，**无** thumb→full 路径

### Gap

- 用户要求：**无闪变** — 需统一 crossfade 策略（Feed 若将来有大图；文章 preview 应在 HD 完全显示后 alpha 淡出或 crossfade）
- `UnifiedImage` 成功态硬切，无内置 thumb→full

### 建议触点

`UnifiedImage.kt`（可选通用 crossfade API）、`NativeArticleRenderer.kt`、`ArticleImageCacheKeys.kt`

---

## 需求 4：UnifiedTopBar 毛玻璃背景

### 现状

`UnifiedTopBar.kt`：`Box.background(topBarColor)` 纯色 `primaryContainer`，无 blur。

### 项目内参考

- `UnifiedPanelBlur.kt`：`BlurEffect` + `graphicsLayer.renderEffect`（API 31+）
- `UnifiedDialog`：Window `blurBehindRadius`（窗口级，非组件材质）

### Gap

用户要求：**组件背景板本身**为半透明 + 高斯模糊毛玻璃（非 backdrop 模糊背后内容）。需在 TopBar Box 层加 scrim + renderEffect；处理 API <31 降级（半透明纯色）；Article 浮层顶栏 `ArticleChrome.kt` 同步。

### 建议触点

`UnifiedTopBar.kt`、`ArticleChrome.kt`、参考 `UnifiedPanelBlur.kt`

---

## 需求分析报告：info-card-cache-ui-glass-14620

### 1. 问题定义

**核心问题**：资讯卡片在多入口展示时封面/元数据缓存不一致；部分 UI 组件（Dialog 滚动、图片升级、顶栏）视觉体验未对齐统一组件规范。

**来源**：用户 v1.4.6.20 四条需求 + 封面超时重试澄清。

**紧迫性**：中 — 影响日常使用（重复加载、闪变）与视觉一致性。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 核心用户（阅读者） | 流畅浏览、封面即时显示 | 同文不同页重复加载；logo 兜底后永不恢复 |
| 配置迁移用户 | 导入导出后体验一致 | 担心缓存丢失或键不一致 |
| 开发维护 | Unified 组件复用 | Feed 封面与 UnifiedImage 双轨 |

### 3. 约束

- Unified 组件规范、chip 边距铁律（Dialog fade 用 overlay 模式）
- 仅 installDebug + manual-qa；禁 androidTest
- 版本 bump 1.4.6.20（用户明示）
- 既有 image-cache-repository spec 需 delta 而非重写

### 4. 风险

| 风险 | 可能 | 影响 | 应对 |
|------|------|------|------|
| Coordinator 重试过于频繁 | 中 | 流量/耗电 | 指数退避或可见性触发 |
| TopBar blur API 31 以下 | 高 | 视觉不一致 | 降级半透明 scrim |
| Dialog fade 与 scroll 冲突 | 低 | 布局 bug | 对齐 panel spec 测 overflow |
| 统一 Coil 键破坏旧缓存 | 中 | 首次升级重下 | 版本化键或迁移策略 |

### 5. 建议方向

1. **以 Repository + 统一 FeedCard 为轴**（推荐）：收敛封面加载到单一协调层，Coil 键与 ImageCache 对齐；重试策略在 Coordinator。
2. **视觉三件套独立交付**：Dialog fade / image alpha / TopBar glass 可并行 spec，降低回归面。
3. **分阶段**：先缓存+重试（用户痛点最大），再 UI polish（alpha/glass/fade）。

### 6. 待确认问题（STOP_1 修订后 — 已决策）

| # | 问题 | **用户决策（2026-06-27）** |
|---|------|---------------------------|
| Q1 | TopBar 毛玻璃 API<31 | **维持当前纯色效果**，不做半透明降级 |
| Q2 | thumb→full alpha 范围 | **所有有图片的地方**（见下节清单） |
| Q3 | 封面 logo 兜底后重试 | **可见触发 + 指数退避**（accept-assumption） |
| Q4 | Dialog 渐隐 | **仅内容区超长、发生上下滑动时**显示上下渐隐（与 Panel 溢出逻辑一致） |

---

## 修订探索（revise-explore）

### 图片加载点全量清单（req3「所有有图片的地方」）

| 组件/入口 | 文件 | 加载方式 | thumb→full 现状 |
|-----------|------|----------|-----------------|
| 资讯卡片封面 | `HomeScreenComponents.kt` → `FeedCardCoverImage` | `AsyncImage` + FeedCover 键 | 单档 76dp，无 crossfade |
| 文章正文块 | `NativeArticleRenderer.kt` → `ImageBlockView` | `UnifiedImage` preview + HD 叠层 | 300ms hdAlpha，preview 未淡出 |
| 文章 GIF | `NativeArticleRenderer.kt` | `UnifiedAnimatedImage` | 无 HD 路径 |
| 文章内嵌 FeedCard | `NativeArticleRenderer.kt` | `FeedCard` | 同封面 |
| 视频块封面 | `VideoBlockView.kt` | `UnifiedImage` ×2 | 硬切 |
| 视频播放器封面 | `VideoPlayerView.kt` | `UnifiedImage` | 硬切 |
| 通用 | `UnifiedImage.kt` | `SubcomposeAsyncImage` | 成功态硬切；可抽 crossfade API |
| 动画图 | `UnifiedAnimatedImage.kt` | `SubcomposeAsyncImage` | 不适用 thumb→full（保持） |

**实现策略（修订）**：在 `UnifiedImage` 增加可选 thumb→full alpha 过渡；`FeedCardCoverImage` 收敛到 UnifiedImage 或共享 crossfade 层；文章 `ImageBlockView` 补 preview 淡出。

### Dialog 渐隐 — 溢出才显示（req2 + Q4）

`VerticalScrollWithFadeEdge` 已通过 `VerticalScrollFadeLogic.scrollStateCanShowBottomFade` / `canScrollBackward` **仅在 maxValue>0 且未滚到端点时**显示遮罩 — **与用户 Q4 完全一致**。

`UnifiedDialog` 改造：将 L338–358 的 `verticalScroll(contentScrollState)` 区块改为 `VerticalScrollWithFadeEdge(scrollState, backgroundColor = surfaceContainerHigh)`；header/footer 留在外层。短内容不滚动 → **无渐隐**。

### TopBar 毛玻璃 — API 分支（req4 + Q1）

- **API 31+**：TopBar 背景板 `BlurEffect` + 半透明 scrim（组件自身材质，参考 `UnifiedPanelBlur` 的 renderEffect 模式，但作用于 TopBar Box 而非 backdrop）
- **API <31**：**维持现有 `primaryContainer` 纯色**，不引入半透明

### 封面重试（req1 + Q3）

`FeedCoverLoadCoordinator`：failed URL 加 `lastFailedAt` + 可见时若超过退避间隔则 bump loadEpoch 重试；成功或 ImageCache 命中则清除。跨 Screen 共享同一 Coordinator 单例（已存在）。

---

## ASCII — 封面缓存数据流（目标态）

```
[任意 Screen FeedCard]
        │
        ▼
FeedCard(item) ──同一 FeedItem 模型──► 标题/URL/元数据
        │
        ▼
FeedCoverLoadCoordinator ──► ImageCacheRepository.get(url)
        │                              │
        ▼                              ▼
Coil (统一 cache key)          DataStore 持久化
        │                              │
        └──────── onImageCached ───────┘
                    │
        ConfigExportImport ◄── 导入/导出 image_cache_data
```

---

## 建议 change / surface

- **surface**: `mobile-native`（Android Compose）
- **capabilities delta**: `image-cache-repository`、`unified-components`（或新建 `unified-dialog-scroll-fade`、`feed-card-cover`）
- **touch files（≤15）**: 见各需求「建议触点」节
