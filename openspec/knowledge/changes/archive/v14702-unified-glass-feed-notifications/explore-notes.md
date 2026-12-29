---
type: Explore Notes
title: Explore — v14702-unified-glass-feed-notifications
description: Phase 1 探索结论（req-to-deliver · 1.4.7.02）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-02T17:30:00+08:00
change: v14702-unified-glass-feed-notifications
---

# Explore — v14702-unified-glass-feed-notifications

**版本**：1.4.7.02（已授权 bump）  
**Surface**：mobile-native（Android Compose）  
**路径**：explore-then-analyst  
**graphify_bootstrap**：exists（graph 已存在，直接 query）  
**investigator**：used — 大仓 + 8 项跨 UI/数据/通知/配置，并行 subagent 定位关键模块

---

## graphify 摘要

**query**：UnifiedTopBar / LiquidGlassBackgroundLayer / Notification / feed / scroll-to-top / DeepSeek

| 节点 | 路径 | 社区 |
|------|------|------|
| LiquidGlassBackgroundLayer | `ui/unified/LiquidGlassBackgroundLayer.kt` | 73 |
| UnifiedTopBar | `ui/unified/UnifiedTopBar.kt` | 73 |
| Notification | `service/ConfigExportForegroundService.kt` | 403 |

结论：glass 渲染与顶栏在同一 UI 社区；通知入口分散，需深入 InferenceService。

---

## 历史记忆核对

| ID | 场景 | 核对 |
|----|------|------|
| mem-003 | topbar-frosted-glass | **已核对** — 1.4.7.01 已建 LiquidGlassBackgroundLayer + Haze 2.0；本需求扩展至更多 unified 组件 + scroll 联动显隐 |
| mem-004 | chip-layout-margins | **已核对** — 需求 1 扩展 Tag/chip glass 时禁止改 16/8/6/40/10.dp |
| mem-013 | feed-pending-flush | **已核对** — 需求 5 刷新延迟与 pending flush / 稳定窗直接相关 |
| mem-039 | liquid-glass-global-switch | **已核对** — LocalLiquidGlassEnabled 已注入但全库未读；需求 1 须接线 |
| mem-040 | liquid-glass-c3-deferred | **已核对** — 方案 C 仍搁置；1.4.7.02 仍方案 B，开关语义 Phase 3 决策 |
| mem-011 | home-feed-sections-cache | **已核对** — 需求 6 筛选须同步 computeSections，不能污染缓存 |
| mem-007 | cold-start-feed-stable | **已核对** — 需求 5 手动刷新应绕过 8s 稳定窗 |
| mem-031/032 | article-body-image | **不适用** — 需求 3/4 为 scroll 动画/offset，非图片 pipeline 本身 |
| mem-017 | foreground-task-lease | **不适用** — 需求 7 云端档位不改租约路径 |
| mem-035 | per-task-state-flow | **不适用** — 本 change 不涉及推理列表 per-task flow |

---

## 需求 1 & 8：统一组件 glass + 顶栏背板显隐

### 现状

- **1.4.7.01**（`frosted-to-liquid-glass` 已归档）：`LiquidGlassBackgroundLayer` + `FrostedBarBackgroundLayer` + Haze 2.0 方案 B；`LocalLiquidGlassEnabled` + DataStore + MainActivity 注入；**开关未驱动任何渲染**。
- **UnifiedTopBar**：内联 duplicate Haze 逻辑（未走 LiquidGlassBackgroundLayer）；frosted **常显**，无 scroll 联动。
- **目标组件均无 glass**：UnifiedIconButton/Capsule/Circle、UnifiedBackToTop、UnifiedTip、UnifiedTag、UnifiedSearchField/FormField — 均为 solid surface + border/shadow。

### 关键文件

| 组件 | 路径 |
|------|------|
| 按钮族 / BackToTop | `ui/unified/UnifiedButton.kt` |
| Tag | `ui/unified/UnifiedTag.kt` |
| Tip | `ui/unified/UnifiedTip.kt` |
| 输入栏 | `ui/unified/UnifiedTextField.kt` |
| Glass 入口 | `ui/unified/LiquidGlassBackgroundLayer.kt` |
| Frosted 委托 | `ui/unified/FrostedChrome.kt` |
| 顶栏 backdrop | `ui/unified/TopBarFrostedBackdrop.kt` |
| 开关 | `ui/unified/LocalLiquidGlassEnabled.kt` |

### 集成方向

1. 新增 `UnifiedGlassSurface` wrapper（读 `LocalLiquidGlassEnabled`），各组件 background 层替换为 glass + 保留 press scale/Popup 架构。
2. UnifiedTopBar refactor 为 `FrostedBarBackgroundLayer`，消除 duplicate。
3. **需求 8**：复用 HomeScreen `topBarCoverPx` + LazyListLayoutInfo 检测内容是否滚入顶栏区；`AnimatedVisibility`/alpha 控制 scrim+haze；**chip 渐隐 mask 与背板同步**（STOP_1 已决）。**横屏**：**移除 L 形 chrome**（STOP_2 已决），顶栏与 NavigationRail 独立显隐；haze 采样不变。
4. **Phase 3 待决**：开关 ON 时是否立即切换方案 B 视觉，或等 Solution C。

---

## 需求 2：推理任务通知静默化

### 现状

- **InferenceService**（端侧）：Channel `IMPORTANCE_DEFAULT` → 易 heads-up/banner；`ensureChannel` 专门**升级**到 DEFAULT。
- **CloudInferenceService**（云端）：已 `IMPORTANCE_LOW`。
- 无独立「任务完成」系统通知；状态主要在应用内。

### 修复方向

- InferenceService channel → `IMPORTANCE_LOW`；delete 旧 DEFAULT channel 或换新 CHANNEL_ID。
- Builder：`setCategory(CATEGORY_SERVICE)`、`setOnlyAlertOnce(true)`；FGS 期间无法完全隐藏，只能静默展示。
- 同步 `PermissionCheckScreen` 文案。

---

## 需求 3 & 4：资讯内容页回到顶部

### 调用链

```
ArticleScreen → ArticleBlockList(LazyColumn) + UnifiedBackToTop
  → buildBackToTopScrollPlan → animateScrollToTopUnified (380ms scrollBy 分帧)
  → 收尾 animateScrollToItem(0, 0)
```

### 元信息区结构（5 个 header slot）

title → favorite_insight → podcast → insight_merged → meta_divider → body blocks

### Bug 3 根因（多余下滑动画）

- `backToTopScrollInProgress` 在 finally 立即清零 → body `animateItem` 恢复 320ms placement。
- 收尾 `animateScrollToItem` 带校正动画。
- 文章页无 HomeScreen 式回顶 cooldown。

### Bug 4 根因（offset 漂移）

- scrollBy 分帧 + 5 个 header slot 动态高度 → remaining 累计误差。
- 元信息越多（AI 速览/收藏/播客）越明显。
- `initialDistance <= 0` early-return 可能误判已到位。

### 修复方向

- 文章页 one-shot `scrollToItem(0, 0)` 替代 scrollBy 分帧。
- 回顶后延长 programmatic 窗口 320–400ms。
- 收尾改瞬时 snap；修正 early-return。

---

## 需求 5 & 6：资讯 TAB 刷新与筛选动效

### 需求 5：刷新延迟

```
refresh → fetchAndMergeFeeds → shouldDeferFeedListReplace? → pendingFeedRefreshItems
  → flush → feed.items → LaunchedEffect(Dispatchers.Default) computeSections → feedSectionsAndLabels
```

延迟来源：① 8s 冷启动稳定窗 + 250ms×40 pending 轮询；② items→sections 异步重算（卡片越多越慢）；③ 手动刷新未绕过稳定窗。

### 需求 6：筛选无动效

- Feed Lazy key 含 `filterKey` → 一切筛选全 key 变 → 无法 placement 过渡。
- 推理列表：`inf_fg_$taskId` 稳定 key + `rememberInferenceTaskListMotionPolicy`（newEnter 320ms / groupMove 520ms）。

### 修复方向

- 手动刷新绕过稳定窗；pending flush 改事件驱动。
- Feed key 改为 `"feed_${link}"` 去掉 filterKey；引入 Feed 版 motion policy 对齐推理列表。

---

## 需求 7：AI 能力云端 DeepSeek 档位

### 现状

- `DeepSeekModel.kt` 硬编码 capability→Pro/Flash 映射。
- `AiCapabilitySettingsScreen` 有运行方式/端侧档位 picker，**无云端 Flash/Pro**。
- `CONFIG_VERSION = 1`；`ExportedLlmSettings` 可纯加法 `capability_cloud_models` 字段。

### 修复方向

1. DataStore：`cloud_model_capability_${cap.key}`
2. `DeepSeekModel.modelIdForCapability` 读 override
3. UI：第 4 个 capsule（样式参考端侧档位 picker）
4. 导入导出双路径 + round-trip test；**不 bump CONFIG_VERSION**
5. 旁路：`SearchHelper`、AI 画像 trigger 逻辑需产品决策

---

## 需求分析报告：v14702-unified-glass-feed-notifications

### 1. 问题定义

LightSpot 1.4.7.02 需在 1.4.7.01 统一渲染架构基础上，扩展 glass 至更多 unified 组件、优化顶栏背板显隐；修复资讯页回顶与 Feed 刷新/筛选体验；静默化推理通知；并为每 AI 能力提供云端 DeepSeek 档位配置。

### 2. 利益相关方

| 角色 | 诉求 | 影响 |
|------|------|------|
| 日常用户 | 视觉一致、操作流畅、通知不打扰 | UI glass、回顶、Feed 动效 |
| 重度阅读用户 | 长文回顶准确、刷新及时 | 需求 3/4/5 |
| AI 能力用户 | 按能力选云端档位、配置可迁移 | 需求 7 |
| 开发维护 | 复用 1.4.7.01 架构、不破坏 chip 边距铁律 | mem-003/004/039 |

### 3. 约束

- 版本 1.4.7.02 已授权 bump
- 配置导入导出不 bump CONFIG_VERSION
- chip 边距铁律不可违反
- 方案 C 真液态玻璃仍搁置（mem-040）
- Mobile：仅 installDebug + manual-qa

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|------|--------|------|------|
| LocalLiquidGlassEnabled 语义与 1.4.7.01 spec 冲突 | 高 | 中 | Phase 3 明确开关行为 |
| Haze 上下文缺失（Dialog/Panel 内组件） | 中 | 中 | hazeState=null scrim 降级 |
| OEM 通知 channel 粘性 | 中 | 低 | delete channel 或新 ID |
| Feed 稳定 key 改引发 Lazy 复用问题 | 低 | 中 | 单测 + 同 link 不跨 section 重复 |
| SearchHelper/AI 画像旁路忽略用户档位 | 中 | 中 | 统一解析源 |

### 5. 建议方向

**方向 A（推荐）**：按 8 项分 4 工作流 — (1) glass 扩展+顶栏显隐 (2) 文章回顶 (3) Feed 刷新/动效 (4) 通知+云端档位。复用 1.4.7.01 渲染栈，最小侵入。

**方向 B**：glass 与顶栏显隐拆两个 change — 降低单次 PR 风险，但版本号已绑定 1.4.7.02。

**方向 C**：回顶改全局 UnifiedBackToTop 行为 — 影响首页等，需全量回归。

→ 推荐 **方向 A**，回顶仅文章页专用路径（方向 C 局部化）。

### 6. 待确认问题

1. ~~`LocalLiquidGlassEnabled` 开关语义~~ — **已决（用户 STOP_1 更正）**：
   - **1.4.7.02（与 1.4.7.01 一致）**：开关 **开 / 关视觉均为方案 B**（同一 frosted 效果）；须 **接线** `LocalLiquidGlassEnabled` 驱动渲染分派架构，为后续方案 C 预留。
   - **方案 C 接入后**：开关 **开 = 方案 C**，**关 = 方案 B**（非关=无毛玻璃）。
   - **禁止**：关=无 glass / solid 降级（与用户意图不符）。
2. AI 画像 `modelIdForAiProfileCloudRefresh` 是否受 per-capability 云端档位覆盖？
3. 顶栏背板隐藏时 chip 渐隐 mask 是否同步调整？

---

## ASCII 架构（glass 扩展）

```
MainActivity
  └─ LocalLiquidGlassEnabled (DataStore)
       └─ TopBarFrostedBackdropHost (pageHazeState)
            ├─ hazeSource → 可滚内容
            ├─ UnifiedTopBar [scroll-linked frosted visible]
            └─ Feed/Article LazyColumn
                 ├─ UnifiedTag/Button/Tip/FormField [NEW glass layer]
                 └─ UnifiedBackToTop [NEW glass layer]
```

---

## caveman lite 查阅包

| 项 | 内容 |
|----|------|
| 一句话 | 1.4.7.02 扩展 glass 至 unified 组件、修资讯回顶/Feed 刷新筛选、静默推理通知、per-capability DeepSeek 档位 |
| 核心问题 | glass 开关未接线；回顶 scrollBy 分帧+animateItem 冲突；Feed key 含 filterKey；InferenceService DEFAULT channel |
| 约束 | mem-004 边距铁律；CONFIG_VERSION 不变；方案 C 搁置 |
| 风险 | 开关语义、Haze 上下文、OEM 通知、Feed key 迁移 |
| graphify | exists；3 节点收敛至 glass 社区 |
| surface | mobile-native |
| change | v14702-unified-glass-feed-notifications |
