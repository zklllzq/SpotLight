---
type: Explore Notes
title: Explore — v14903-architecture-overhaul
description: Phase 1 探索结论（req-to-deliver）。范围以已有 plan/canvas 为准，不另起需求。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-15T15:10:00+08:00
change: v14903-architecture-overhaul
---

# Explore — v14903-architecture-overhaul

- 路径：`explore`（用户书面：对照已有 plan/canvas 落地，不另发明范围）
- `investigator: skipped` — 大仓本应扫描；用户禁止再摸范围。主线程已核对 5 个万能类行数与 plan 一致，6 个红测文件仍在。
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未跑 bootstrap
- 版本：现网 `1.4.9.02` / `14902` → 调用明示 **1.4.9.03** / `14903`（本关未改 gradle）
- 权威正文：`.cursor/plans/lightspot-architecture-overhaul.plan.md`
- 可视化：`canvases/lightspot-architecture-audit-2026-09.canvas.tsx`
- 基线 commit（plan）：`a9a18b75`

## 用户指令（本轮）

canvas 和 plan 已定义改哪些、怎么改、什么步骤；**完全按照实现**。本探索只核对现状仍对齐 plan，不增范围、不另出产品策略。

## graphify

| query | 收敛 | 要点 |
|-------|------|------|
| Router / AppContainer / 能力 Runner | 26 节点 | `LlmTaskRouter` 仍挂 `AppContainer`；`AiCapabilityRunners.create()` 指向 18 个 Runner（含只登记的 `TopicWatchlistAnalysisRunner`） |
| Home / 导航 / 面板 | 宽（126，起于 GlobalPanelController / ArticleState） | `HomeViewModel.kt`、`MainActivity.LightSpotApp`、`UnifiedPanel` 内 `GlobalPanelController`、多 Screen 与 `ChildPaneStackOverlay`、`computePortraitOverlayVisibility` 同图 |

结论：热点仍是 plan 点名的万能类与面板/导航持有者；新所有者（`AppShellNavigationViewModel`、`JsonPreferenceStore`）**尚未落地**。

## 现状核对（相对 plan，2026-09-15）

| 文件 | plan 行数 | 现网 `wc -l` |
|------|----------:|------------:|
| `HomeViewModel.kt` | 4,999 | 4,999 |
| `LlmTaskRouter.kt` | 3,809 | 3,809 |
| `ArticleScreen.kt` | 3,392 | 3,392 |
| `MainActivity.kt` | 2,124 | 2,124 |
| `AppContainer.kt` | 1,892 | 1,892 |
| `UnifiedPanel.kt` | — | 2,314 |

已有范本：`HomeViewModelDependencies.kt` 存在；`PanelCoordinatorViewModel` 在 `ui/panel/`（不是 plan 草稿里的 `ui/viewmodel/`）。

未落地：`ui/shell/AppShellNavigationViewModel.kt`、`data/prefs/core/JsonPreferenceStore.kt`。

阶段 0 首项 6 个红测文件仍在：

- `OnDeviceTranslateRetryPolicyTest` 仍在 Router 源码里找 `translateToSystemLanguage(端侧)` 等（已迁 TranslationRunner）
- `InferenceNotificationLaneCallSiteGuardTest.hybridPodcastCloudRewriteGoesThroughCloudQueue`
- `DisplayCopyFixedLiteralGuardTest.eastAsianEllipsisLiterals_areMidline`
- `UnifiedPanelHandleGestureTest.headerBar_appliesSheetChromeGestureAndBodiesUseAbsorb`

## 要解决的问题（plan 根因链，不改写）

无依赖注入（使能）→ 万能类体积（直接原因）→ 改一处牵三处。阶段 0→1→2 硬依赖；3/4/5/6 可并行。

实施顺序仍是 plan §4：0 守卫/快照/基线 → 1 导航 → 2 拆 Home → 3 播控/媒体判定/unified（3b 渲染可选）→ 4 Router/队列 → 5 构造注入 → 6 持久化/分包/死代码。

## 已锁定决策（plan CEO 表，本探索不重问）

HOLD SCOPE；手写 `*Dependencies`+Factory，不上 Hilt/Koin；每阶段独立分支+squash+tag；横竖屏**用户表现不变**（修订 `app-architecture-snapshot` 措辞，不砍阶段 1）；Nav 只读 Article/Panel；`*Dependencies` ≤15；七后缀、**不引入 UseCase**（plan §3 残名按 9A 改为 Coordinator/Policy）；阶段 0 先修 6 红测 + `fakes/` + macrobenchmark + 旋转记忆场景包。

明确不做：Hilt/Koin、Room、Compose Navigation、降视觉/动效/边距、rust-lightspot / tts_deps+qnn_htp_bridge、执行 `TopicWatchlistAnalysisRunner`。

## 约束与风险

| 项 | 结论 |
|----|------|
| 视觉/动效 | mem-076 / mem-003 / mem-081：搬家不得拆 Backdrop、形变、按压回弹，不得 Haze、不得 tint-only |
| 旋转记忆 | mem-109 字面「禁止合并组合树」与阶段 1 合入 `SettingsL2Content` 冲突 → 用户已选「改 spec 措辞 + 表现不变」；mem-105/112/107 仍须守 |
| 图片 | 阶段 3 收四判定；mem-031 正文入口保持；渲染 4→2 为 3b |
| LLM | mem-034 争用只走 Policy；mem-010 禁止砍 prompt 换性能；拆 Router 不得把流水线塞回门面 |
| Screen | mem-231：页面只订本页 VM |
| 回滚 | mem-042：无书面授权不 restore |
| CLI | 改用户能点的面必须同步命令目录（`app-cli-sync.mdc`） |
| 版本 | 1.4.9.03；UPGRADE/README 须写全主题（mem-083）；岛/HDR 等验收缺一不得 bump（mem-176，本 change 若未碰那些面则不适用） |

## 建议 change / 形态

- change：`v14903-architecture-overhaul`（1.4.9.03 架构收口）
- 形态：现网光点**手机 App**（不另做网页/纯后台）
- 拟写入的方案草稿路径：**不写方案文件**（权威已在 plan/canvas；立项阶段再按流程出 delta spec）

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-003 / mem-092 / mem-194 / mem-198 / mem-186 / mem-193 | 已核对：unified 收敛不得加 Haze、不得乱建/合并 LayerBackdrop |
| mem-076 / mem-141 / mem-081 | 已核对：禁止用降玻璃/降形变顶卡顿或驻留 |
| mem-199 / mem-159 / mem-134 | 已核对：前台建源、Catalog 滑条、glow 预热；本 change 非主路径则勿顺手改 |
| mem-109 / mem-105 / mem-112 / mem-107 | 已核对：旋转表现不变；与阶段 1 合树的冲突按已选「修订 spec」处理，不重问 |
| mem-034 / mem-010 / mem-132 / mem-062 | 已核对：拆 Router/预向量化时守 Policy、prompt 长度、mmap、看门狗 |
| mem-031 | 已核对：阶段 3 图片入口接到现网 `ArticleImageBlockContent`，禁止再分叉 |
| mem-042 / mem-181 / mem-188 / mem-180 | 已核对：不擅自回滚；memory 冲突才问；每条指令 G-MEM；Phase 7 整段会话记忆 |
| mem-083 / mem-231 / mem-151 / mem-249 | 已核对：文档写全；Screen 不直读容器；不要并行两套 Kotlin compile；CLI 总结大白话 |
| mem-176 | 不适用（除非本 change 真改岛/HDR 验收项） |

## 待确认问题

无。用户禁止再问范围；plan 决策表已填满。形态为现网手机 App。
