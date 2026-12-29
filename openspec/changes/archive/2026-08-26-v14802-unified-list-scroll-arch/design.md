---
surface: android-native
req-deliver-change: v14802-unified-list-scroll-arch
version-bump-authorized: true
visual-preview-enabled: false
---

# Design: v14802-unified-list-scroll-arch

## Context

竖屏三 Tab 列表体感卡顿；设置主列表仍裸 LazyColumn；资讯/播客已有分叉 FastScrolling+卡池；Tab 壳 `toolbarVisibleState` 仍写但底栏不读。用户锁 **1B** 不动密度、**2B** 顶栏玻璃全精度跟手。STOP_1：非 Lazy 设置子页桥 + 收编 DirectDraw/播客池/离屏 Home。STOP_2：成功标准不虚高「消除卡顿」；统一入口与 Settings 同 PR；删 toolbar 前全仓证无订阅；B 不建池 / C 建池；记忆项 must-fix（含冷启、弹窗路径勿碰）。

## Goals / Non-Goals

**Goals:**

1. 单一 `ProvideUnifiedListScroll` 契约覆盖资讯/播客/设置主列表/设置 Lazy 子页。
2. Settings 主列表补 FastScrolling + 方案 C 卡池。
3. `SettingsSubpageScaffold` 非 Lazy 滚动桥（可测、可降级为 idle）。
4. 去掉 dead `toolbarVisible` 写路径，保留 `portraitBottomTabScrollVisible`。
5. 收编 WIP 并加/保守卫；版本 1.4.8.02；ANR 四件套+对话宽度绿；installDebug 人工滑测。

**Non-Goals:**

- ~~改 `UiWidthDensity`~~ → **STOP_5 已纳入**：sw>600 冻结 `UiWidthDensityLargeSwFrozenScale`≈0.938；仍禁止改菜单/Dialog 等非白名单。
- 顶栏 glass hold、降采样、tint-only、改采样 Policy。
- 关 Haze、拆按压形变、滑动关可见卡内 glass。
- 恢复底栏 scroll-hide（若曾依赖 toolbarVisible）。
- 改 Dialog 滚动/按压解耦（mem-078：本 change 不触及）。
- 改 blur 跨 pane 边界实现（mem-080 accept-risk）。

## Decisions

### D1 — 统一入口形态

- **选择**：新建（或升格）`ProvideUnifiedListScroll` 于 `ui/unified/`；资讯/播客保留薄封装名。
- **理由**：STOP_2 绑定同 PR；防分叉会话规则再漂。
- **备选**：仅 Settings 接现有 Podcast 同款 — 否决（用户 must-fix 同 PR 统一）。

### D2 — 卡池门控

- **选择**：方案 C 默认对有 UnifiedCard 的列表开池；方案 B 短路不建池（STOP_2 d-6）。
- **理由**：避免 B 下无用池成本；C 与资讯/播客一致。

### D3 — 禁保护窗 / 禁慢滑整表 motion

- **选择**：统一入口不调用 `setUiPerformanceProtected`；`UnifiedCard` skip-motion 继续不读 `LocalListScrollInProgress`（已落地，守卫锁住）。
- **理由**：会话内已验证保护窗加重抖；mem-101 must-fix。

### D4 — 非 Lazy 桥

- **选择**：在 `SettingsSubpageScaffold` 基于 `ScrollState` 推导 in-progress（isScrollInProgress 或等价），写入与 Lazy 相同的 Local；失败 → idle false。
- **验收子页（must-fix）**：`LlmSettingsScreen`、`AiCapabilitySettingsScreen`、`CloudLlmSettingsScreen`、`DeepSeekSettingsScreen`。
- **备选**：每页手写 — 否决（应进 Scaffold）。

### D5 — toolbarVisible 收敛

- **选择**：全仓 grep 确认读者后删除 `toolbarVisibleState` 写链与无用参数传递；底栏只留 `portraitBottomTabScrollVisible`。
- **理由**：STOP_2 d-3 must-fix 全仓证明。

### D6 — WIP 同 diff

- **选择**：DirectDraw、播客池、离屏 Home 与统一入口同一 change；tasks 分项守卫。
- **理由**：STOP_1 absorb + STOP_2 d-5。

### D7 — 成功标准话术

- **选择**：README/UPGRADE/manual-qa 写「对齐列表会话 + 补设置 + 收编 WIP」；明示 2B 玻璃地板，不承诺零顿感。

### D8 — 版本

- **选择**：`1.4.8.02` / `14802`；新增 pin guard；保留历史 pin tests。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 2B 下体感仍顿 | 话术与 QA 期望降调；对照改前改后只评列表侧项 |
| 非 Lazy 桥假 true | 降级 idle；四子页手测 |
| 删 toolbar 漏订阅 | 全仓 grep + 竖屏底栏手测 |
| 统一入口参数膨胀 | 资讯特参只留在薄封装 |
| 误触冷启 defer | 不改 FeedRefresh 路径；冷启滑测 |
| 误触 Dialog 路径 | tasks 自检未改 mem-078 相关文件 |

## Migration Plan

1. RED：守卫（统一入口存在、Settings 非裸 Lazy、禁保护窗、B/C 池、version pin）。
2. GREEN：实现入口 + 迁移三列表 + 非 Lazy 桥 + 清 toolbar + 收编 WIP。
3. BUILD：assembleDebug；ANR 套件。
4. QA：installDebug 人工表。
5. 文档：UPGRADE 1.4.8.02 块 + README。
6. 回滚：无自动回滚；需用户书面授权才 git restore。

## Open Questions

- STOP_3 已决：`android-native`；`visual-review-no`。
- STOP_4 待决：API 定名；WIP 白名单收编；密度 WIP 排除（见统一审计报告）。

## 项目记忆合规

同 proposal 表；design 步骤禁止以卡顿为由降玻璃/拆形变；禁止列表保护窗；清 toolbar 勿改底栏 haze；不旁路采样 Policy；不改冷启 fetch defer；不改 Dialog 滚动按压。

## 视觉预览规格

已确认跳过（STOP_3 `visual-review-no`）。

## 代码健康基线（0B · 只读）

> 分支：`main` | 时间：2026-08-26T06:55:00Z | 套餐：`rec-arch`

| 信号 | 结果 |
|------|------|
| OpenSpec artifacts | 4/4 complete |
| Settings 主列表缺口 | **仍在**：`SettingsScreen.kt:81` 裸 LazyColumn |
| 子页 Lazy FastScrolling | 已有（`:224`） |
| DirectDraw / 播客 ListScroll | 工作区已有未提交文件 |
| `toolbarVisible` | **仍写**；`MainActivity` 662 行有 **死读**（赋值未用）→ 仍逼大树重组 |
| 工作区脏树 | ~17 条偏列表相关 + ~15 条菜单/弹窗/密度等 **越界** |
| 密度 WIP | `UiWidthDensityScale.kt` / `LightSpotTheme.kt` 有改动 — **与 1B「不动密度」冲突，禁止收编进本 change** |
| 综合基线分（计划就绪） | **6.5 / 10**（契约清晰；脏树混杂与密度 WIP 拖分） |

建议（不改代码，仅审计）：

1. Apply 前把本 change 收到独立 feature 分支，并 **白名单收编**列表相关文件。  
2. 密度/菜单/Dialog 改动 **移出**本 change 或另开 change。  
3. 删 `toolbarVisible` 时连同 662 死读一起去掉。

## 测试覆盖图（3 eng）

```text
                    ┌─ V14802VersionPinGuardTest
                    ├─ ProvideUnifiedListScroll 存在守卫
RED/GREEN 守卫 ────┼─ SettingsScreen 非裸 Lazy 守卫
                    ├─ 禁 setUiPerformanceProtected 源码守卫
                    └─ B/C 卡池门控断言（或策略单测）
既有 WIP 守卫 ───── HomeSnapshotDrawModeTest / PodcastScreenPerfHelpersTest
                    ListUnderOverlayHoldTest / HomeTabLayerCompositionTest
记忆门禁 ────────── ANR 四件套 + UnifiedDialogWidthRegressionTest
真机 ────────────── manual-qa.md（三 Tab + 四非 Lazy 子页 + 冷启 + 底栏）
明确不测 ────────── androidTest；视觉 mockup；密度行为变更
```

## 统一审计报告

> 分支：main | 更新：2026-08-26T06:55:00Z | 阶段：0B+1+3（跳过 0A/2A/2B-b/4）

### 一句话结论

计划可实施，但工作区混进了**密度与菜单等越界改动**；收编 WIP 必须白名单，否则违反 1B 并污染 diff。

### 阶段状态

| 阶段 | 状态 |
|------|------|
| 0B health | DONE_WITH_CONCERNS（6.5/10；脏树/密度） |
| 1 CEO | DONE_WITH_CONCERNS（范围叙事清晰；收编边界需锁） |
| 3 eng | DONE_WITH_CONCERNS（测试图够；API 定名与桥实现需钉死） |
| 2B-b 视觉 | SKIPPED（approved 豁免） |
| Memory 合规 | **PASS**（禁区写入 plan；执行时靠 tasks 自检） |

### 你已确认的决定

- 1B 不动密度；2B 顶栏全精度；android-native；视觉不出图  
- 非 Lazy 桥 + 收编列表侧 WIP；成功标准不吹零顿感  
- STOP_2 多项 must-fix 已写入 proposal/design/tasks  

### STOP_4 已决 / 待补

| 项 | 状态 |
|----|------|
| API 名 `ProvideUnifiedListScroll` | **已决** confirm |
| 密度 WIP | **STOP_5 修订** 纳入：sw>600 冻结 ≈0.938（A/B 中点） |
| toolbar 死读+无效写 | **已决** 删除 |
| WIP 收编范围 | **已决** `list-only`：只装列表相关；菜单/弹窗/密度不进本 change |
| gate | `prep-apply` → 待 `dev-gate` |

### 专业修改摘要

- 加强「死读 `toolbarVisible` 仍重组」证据，收敛任务保持。  
- tasks 视觉行改为已确认跳过。  
- 审计要求 Apply 前 feature 分支 + 文件白名单（dev-switch）。  

### 明确不做（NOT in scope）

密度公式、顶栏 glass hold/降采样、去 Haze/tint-only/拆形变、Dialog 滚动按压、androidTest、视觉 mockup。

**VERDICT:** 需补决策（收编白名单 + API 定名）后方可 `prep-apply`  
**状态:** `DONE_WITH_CONCERNS`
