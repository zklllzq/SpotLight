# v14715 第一批：统一 chrome 对比、AI 收藏可信、资讯缓存清理

## Why

玻璃背板上菜单选中标与底栏/Rail 选中态对比不足，设置卡片菜单锚在卡左而非点击侧；多篇切换时 AI 收藏任务会从列表消失或未执行；端侧收藏标签带 `/` 等符号、一句话无底线；Debug 能力默认全开；设置里不能一次清资讯缓存并重启后立刻刷新；资讯 TAB 横滑收起摘要后列表头几张卡会多一次位移动画。1.4.7.15 第一批把这些体验与可靠性问题一次收口。

## What Changes

- **统一菜单选中 icon**：单选/多选前景样式与颜色加强，减少玻璃背板透出内容的干扰。只改前景，不调 Menu scrim/blur/Haze（mem-076）。
- **设置卡片菜单锚点**：`UnifiedMenuSettingRow` 把 `UnifiedMenu` 挂到右侧值区，全站仍走唯一象限函数，不按 Screen 分叉、不传 `popupOffset` 硬凑（mem-049）。
- **底栏与横屏 Rail 选中色**：只加强已选中 icon/文字；未选中保持亮黑/暗白。不改底栏 haze 树与 glass 参数。
- **AI 收藏队列**：多篇入队后离开文章，上一篇须仍在任务列表并可执行。按入队竞态/全局旗标/租约修；禁止按 `taskType` 特判（mem-018）；允许无本 bug log 按假设开修（accept-risk）。
- **收藏标签与一句话**：云/端上限保持 **200**（与速览对齐，不提升上限，accept-risk）；底线 **100** 只作 prompt 目标，不足 100 仍收下；禁 `/` 及句读/结构符，Guard 与 salvage 对齐；旧数据去掉非法字符并更新库与所有展示点。禁止为底线缩短 LLM 正文（mem-010）。
- **Debug AI 能力**：升到 1.4.7.15 时 **写一次** 全部 `DISABLED`，覆盖已有 Debug 偏好；之后用户再改则保留。走能力 lifecycle，不设 `userStopRequested`（mem-026/029）。Release 默认不变。
- **清理资讯缓存**（资讯数据清理组新项）：短文案确认弹窗写明不可恢复。范围：资讯列表与正文、收藏、已读、不感兴趣、Coil（须同步 ImageCacheRepository）、预向量化、AI 速览；**不清 RSS 订阅源**。先取消在途任务再清。确认后用 **UnifiedDialog** 3 秒倒计时+进度条，不可点关，到点重启（不用 toast）。重启后首次刷新跳过 1 分钟冷却，且不得二次冷启动才见列表（mem-090）。清向量后全量预向量化重跑 accept-risk；速览与独立项重叠文案不强制点名（accept-risk）。
- **资讯列表多余 placement**：摘要/分流横滑收起窗抑制 feed `animateItem` placement，不关 animateItem、不改边距铁律。
- **版本**：`1.4.7.14` / `14714` → **`1.4.7.15` / `14715`**。
- **文档**：README + UPGRADE 新开 1.4.7.15 块。

**BREAKING（用户数据）**：清理资讯缓存会永久删除收藏/已读/不感兴趣及所列缓存，不可恢复。

**非目标**：不改玻璃采样/scrim/形变；不改 RSS 订阅源；不提升一句话上限；不回扫以外的标签语义重构；不做视觉 mockup（待 STOP_3 视觉审阅决策）。

## Capabilities

### New Capabilities

- `favorite-summary-quality`：收藏一句话上限 200（云/端对齐）、底线 100 仅 prompt 目标、标签符号黑名单、旧标签去非法字符并回写展示。
- `data-cleanup-feed-cache`：资讯数据清理组新项、锁定范围、在途先取消、短文案确认、UnifiedDialog 倒计时重启、跳过冷却且可见列表一次到位。
- `debug-ai-capability-defaults`：Debug 升到 1.4.7.15 一次性写入全部能力 DISABLED，之后保留用户改动。

### Modified Capabilities

- `ui-component-layering`：菜单选中 icon 前景对比；SettingRow 锚到右侧值区（单一管线）；竖屏底栏+横屏 Rail 选中色。
- `ai-task-orchestration`：收藏任务跨文章切换仍可见可执行；禁止 taskType 特判；生成中状态按 link 而非全局单旗标。
- `feed-refresh-visibility`：摘要横滑收起窗抑制 feed placement；清缓存后首次刷新跳过 1 分钟且须 flush 可见列表。
- `image-cache-repository`：清资讯缓存时 Coil 与 Repository/DataStore 必须一起清，禁止只删磁盘。

## Impact

**改**：`UnifiedMenu.kt` / `UnifiedMenuSettingRow.kt` / `IconScaffolding.kt`（含 Rail）、`HomeViewModel` 收藏入队与冷却、`InferenceTaskCoordinator` / `ForegroundTaskExecutor`、`ContentOutputGuard` / `looksLikeFavoriteTag` / prompt 常量、`OnDeviceLlmDataStore` Debug 迁移、`DataCleanupScreen`、`FeedCacheDataStore` / `FeedRepository`、`ImageCacheRepository`、`HomeScreen` / `UnifiedSummarySection` / `HomeFeedListItemAnimations`、`app/build.gradle.kts` 版本、README、UPGRADE。

**依赖**：无新外部库。重启用现有 Activity 清栈启动，不引入 ProcessPhoenix。

**风险**：清收藏不可恢复；项 4 无 log；前景对比可能仍不够（只改前景）；预向量化全量重跑。

## 项目记忆合规

| 条目 | 本 change 如何遵守 |
|------|-------------------|
| mem-076/087 | 对比只改前景 token/icon，不降 glass/形变/Haze |
| mem-003/092/099 | 不改采样角色、不用 Haze 冒充 C |
| mem-049/120 | SettingRow 只改挂载点，象限仍唯一函数；验收≠从形变长出 |
| mem-018/017 | 项 4 走统一租约，禁 taskType 特判 |
| mem-010 | 底线只写进 prompt，不截短正文 |
| mem-026/029 | Debug 全关走 capability lifecycle |
| mem-005 | 清 Coil 同步 ImageCacheRepository |
| mem-058 | 确认/倒计时文案走 DisplayCopy |
| mem-068/077/001 | 确认与倒计时弹窗走 UnifiedDialog 宽度/渐隐/破坏色 |
| mem-090/013/094 | 清缓存后跳过冷却须 flush 可见列表，禁二次冷启动才见数 |
| mem-091/033 | 项 8 抑制 placement，不改 key、不乱收高度 |
| mem-004/067/069 | 不改边距铁律、不另起底栏壳 |
| mem-022 | 项 4 accept-risk 无 log 开修，实现期若有设备仍按包名拉 log |
| mem-082 | 「减少背板影响」= 加强前景，不是把 glass 调更透 |
| mem-047 | 约束写入本 proposal/design/specs，不口头了事 |

**override**：无。

## 统一审计报告

> 分支：main | 更新：2026-08-17T16:25:00+08:00

### 一句话结论

计划能做：玻璃只动前景、菜单单一管线、清缓存破坏性已写明；视觉审阅已豁免。还差三件小事：选中色用哪条 token、旧标签何时回扫、确认/倒计时短文案要不要本关写死。

### 阶段状态（表）

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题与方案已清 |
| 0B health | DONE_WITH_CONCERNS | 只读、未跑全仓评分；实现前须绿铁律单测 |
| 1 CEO | DONE | 一批 8 项；清收藏已标 BREAKING |
| 2A design-consultation | SKIP | 已有 design.md |
| 2B-a 文字 | DONE_WITH_CONCERNS | 行为规格齐；缺精确 tint 与弹窗原文。文字分约 7/10 |
| 2B-b 视觉 | SKIP | `visual-review-no`，`approved=true` 豁免 |
| 2B-c 回写 | SKIP | 无 mockup |
| 3 eng-review | DONE | TDD 分组、租约/Repository/冷却 flush 有落点 |
| 4 investigate | DONE | 项 4 按入队/旗标/租约；accept-risk 无 log |
| Memory 合规 | PASS | 未触犯禁区；历史反复（菜单分叉、降玻璃、二次冷启动、只删 Coil）均有对应约束 |

### 你已确认的决定

android-native；不开启视觉审阅；上限 200 + 底线 100 只作 prompt；Debug 升包写一次；清收藏等；倒计时 Dialog 不可关；Rail 纳入；先取消在途再清。

### 待你决定

无。STOP_4 已确认：加强 `primary`/`tertiary`；旧标签升级迁移回扫一次；短文案 Apply 时写。

### 专业修改摘要

未改 tasks 结构。design 已写入 surface=`android-native`、`visual-preview-enabled: false`。2B-b 不跑。STOP_4 三项 `confirm`。

### 明确不做（NOT in scope）

不改 glass/scrim/Haze；不提升一句话上限；不清 RSS；不做 mockup；不引入 ProcessPhoenix。

**VERDICT:** 可实施

