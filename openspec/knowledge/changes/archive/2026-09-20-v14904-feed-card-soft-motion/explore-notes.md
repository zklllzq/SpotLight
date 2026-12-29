---
type: Explore Notes
title: Explore — v14904-feed-card-soft-motion
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-19T23:10:00+08:00
change: v14904-feed-card-soft-motion
---

# Explore — 资讯卡列表柔和档

权威可视化规格：[资讯卡柔和档](/Users/kevincheung/.cursor/projects/Users-kevincheung-Desktop-Cursor-LightSpot/canvases/feed-card-soft-motion.canvas.tsx)。对照：`Compose卡片列表柔和动画方案.md`（入场/退场参考）；`LightSpot-后续开发架构设计约束.md`（冲突时以约束为准）。INIT 路径：`explore-then-analyst`。

`investigator: used` — 仓 tracked 源码远超 150，且画布点名文件 >5。  
`graphify_bootstrap: exists` — `graphify-out/graph.json` 已在；未跑 update。query 收敛到首页列表动效所有者：`HomeFeedListItemAnimations.kt` / `HomeFeedLazySection` / `HomeSearchListScenePolicy`；接线函数在 `NewsFeedListScroll.kt` 的 `newsFeedAnimateItemModifier`；380ms 回顶内核是 `UnifiedBackToTopScroll`，不是 `AppShellScrollStore`。

## 已锁定决策（INIT + 画布，本探索不重问）

- 项目：光点。change：`v14904-feed-card-soft-motion`（可读名：资讯卡列表柔和档）。
- 分支：`req/v14904-feed-card-soft-motion`（技能拉的）。
- 版本目标：`1.4.9.04` / `14904`；14903→14904 **无存储变化**；动效合进包后再写 gradle / UPGRADE / README。
- 位移保留 MediumBouncy；高度不用弹簧；不改 unified 默认 320ms tween；已滚动进搜索瞬间到位，禁止 380ms 回顶套进搜索。

## 现状核对（代码）

| 项 | 现状 | 画布拟改 |
|----|------|----------|
| 入场/退场 | `HomeFeedOfficialFadeInMs=250`、`FadeOutMs=100`，仅淡入淡出 | 450ms 淡入+上滑；300ms 淡出+缩到 0.94 |
| 错开 | 40ms/项，封顶 240ms；仅普通↔AI | 45ms×最多 8 个新 key |
| 位移 | `HomeFeedSpringPlacement` = Low + MediumBouncy | 不改 |
| unified 默认 | `ListItemPlacementAnimationSpec` 320ms tween | 不改 |
| 高度 | `UnifiedContentSizeAnimationSpec` 与 320ms 同长 tween | 不改 |
| 首页↔搜索 | 同一 `HomeFeedLazySection` LazyColumn；`listIdentity=Unit`；`feed_$link` 跨 searchMode 稳定 | 结构不改 |
| 已滚动进搜索 | `HomeSearchListScenePolicy.shouldInstantSnapFeedToTopOnSearchEnter` → `requestScrollToItem` | 不改成 380ms / 不改成原地滑 |
| 回顶 | `BackToTopScrollDurationMs=380` one-shot（`UnifiedBackToTopScroll`） | 冻结 |
| AI 全量结果 / 专题更多 | **没有** `animateItem` / `newsFeedAnimateItemModifier` | 补接线 |
| HomeScreen 行数 | 1071，与 FileSizeBudget 封顶相同 | 只许再减；规格只改 `HomeFeedListItemAnimations.kt` |
| 迁移 | Manifest 停在 `LightSpotV14903Migration.declaration()`（有存储变化） | 追加 14904 `noStorageChanges=true` |

接线：`HomeScreen` / `HomeScreenHeapsAndFeed` → `newsFeedAnimateItemModifier` → `animateItem`。`HomeScreenFeed.kt` 仅 import、无调用。

抑制：`motionSuppress` 时 specs 全 null（回顶 / 甩动 / 遮罩）。回顶 Lite 封面与 motion suppress 已解耦。

## 历史记忆核对

| mem | 判定 | 一句 |
|-----|------|------|
| mem-076 / mem-087 / mem-098 | 已核对 | 禁止为列表流畅关玻璃 / tint-only / 拆按压回弹；回归单测不改松 |
| mem-003 / mem-092 / mem-194 / mem-198 / mem-186 / mem-193 / mem-199 / mem-159 / mem-265 | 已核对 | 本 change 不碰 Backdrop 建源/岛/画廊；列表变换期间仍完整方案 C |
| mem-004 / mem-079 / mem-086 | 已核对 | 不改 chip 冻结边距，不把 Tag 改回 Popup |
| mem-011 | 已核对 | 不改 `feedSectionsAndLabels` 筛选缓存 |
| mem-090 | 已核对 | 不改冷启动快照/bootstrap；工作区未提交冷启动改动不并进（待决策） |
| mem-154 | 不适用 | 不碰 Coil / 封面 prune |
| mem-058 | 已核对 | 不改 FeedCard 文案路径 |
| mem-109 | 已核对 | 不改旋转记忆；不把滚动写进 SSH |
| mem-231 | 已核对 | Screen 不新增 AppContainer 直读；motion 不塞进 HomeViewModelDependencies |
| mem-083 | 已核对 | UPGRADE/README 须写全本会话主题，禁止一句「优化动画」 |
| mem-176 | 待确认 | 四柱（岛/HDR/Live/表+hero）本 change 不碰；能否仍 bump 1.4.9.04 须拍板 |
| mem-042 | 已核对 | 禁止 restore / 对照 HEAD 还原 |
| mem-180 / mem-188 / mem-181 | 已核对 | G-MEM 本轮已做；冲突须 Ask；Phase 7 须整段 digest |
| mem-249 | 不适用 | 无新可点操作，不同步命令目录 |

## 需求分析报告：资讯卡列表柔和档

### 1. 问题定义

资讯卡进出目前淡出只有 100ms，进搜索时留下的卡会「闪掉」再让位。人要的是：位移继续有回弹，进出更柔和，首页和搜索仍是同一列。不是全 App 所有列表换一档，也不是把卡片高度做成弹簧。

来源：用户点名画布落地。紧迫：已定版本 1.4.9.04，须动效进包后再写版本说明。

### 2. 利益相关方

| 角色 | 诉求 / 痛点 |
|------|-------------|
| 读资讯的人 | 切普通/AI、进退搜索时卡要跟得上、别闪、别整页重挂 |
| 用搜索的人 | 已经向下滚过时要马上看到搜索结果，不要再播一轮回顶动画 |
| 维护者 | 只动资讯卡列表所有者，别把推理/设置/RSS 手感一起改掉，别涨 HomeScreen |

### 3. 约束

- 架构约束第 11 条：未点名的动效不做；本轮点名的是资讯卡列表 + 资讯 TAB 首页↔搜索。
- 回顶 380ms 冻结。HomeScreen 1071 封顶只许减。禁止 Helper / SoftEnterCard。
- 视觉/边距一行不减。无存储变化。进入写代码仍须后续过关，本关只探索。

### 4. 风险

| 风险 | 可能 × 影响 | 应对 |
|------|-------------|------|
| 柔和入场叠在冷启动/回顶/甩动上闪屏 | 中 × 高 | 现有 suppress 门控保留；不解抑制后才用新时长 |
| 改 unified 默认拖上别的列表 | 低 × 高 | 只改 `HomeFeedListItemAnimations` 常量与 spec |
| 提前改版本号 | 中 × 中 | 动效落地后再 bump |
| 工作区其它未提交改动混进本版 | 中 × 高 | 默认不并进，须拍板 |
| mem-176 四柱未验收就 bump | 低 × 中 | 未碰那些面则不适用，仍须用户确认 |

### 5. 建议方向

1. **只把资讯卡列表调柔（建议）**：现有 `animateItem` + 场景机加长淡入淡出、新卡错开；位移回弹留下。首页结构不动。  
2. **全列表共用一档**：改 unified 默认。会改推理/设置/RSS，违反点名范围。  
3. **另做一张会自己飞的卡**：SoftEnterCard + 独立动画。和现有 `animateItem` 双通道，架构禁止。

### 6. 待确认问题

1. 工作区里未提交的冷启动 / inbox 改动，是否并进这一版？  
2. 本版不改岛 / HDR / 实况，能否仍把版本升到 1.4.9.04？

## 建议 change / 形态

- change：`v14904-feed-card-soft-motion`  
- 形态：手机 App  
- 拟写入的文件路径：**不写方案文件**（proposal/design/tasks 到立项关再写）

## 明确不改（画布 + 约束）

位移改无回弹；改 unified 默认 placement；HomeScreen/MainActivity 涨行；Helper/SoftEnterCard；拆两套列表；高度弹簧；关玻璃/tint-only；chip 边距；冷启动/回顶/甩动期间开入场；380ms 回顶用在进搜索；专题更多 Lite 预组 / 关远距 preJump；假迁移步。
