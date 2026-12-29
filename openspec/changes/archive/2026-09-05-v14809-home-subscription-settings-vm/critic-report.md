---
type: Review Report
title: Critic — v14809-home-subscription-settings-vm
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-09-05T10:52:00+08:00
change: v14809-home-subscription-settings-vm
---

## 需求挑战报告：首页订阅收窄 + 设置页 ViewModel + 1.4.8.09

只挑战，不解题。每条说明「为什么是问题」。

### 核心假设（需验证）

- **「收窄订阅一定能被用户感知」**：首页重组减少是事实，但用户是否真能感到「更跟手」取决于当前掉帧基线。若现状已流畅，本波收益主要在可测性与防回归，而非肉眼流畅。→ 价值定位须写清是「防回归 + 可测」，别许诺「明显变快」。
- **「设置页收 VM 不影响行为」**：RSS/云端 Key/导入导出涉及前台 Service、`appScope`、导入成功后的 `onImportSuccessDoBeforeFinish` 回调。假设「只是搬订阅」可能漏掉「导入中旋转/杀进程」的既有语义。→ 须逐页列「行为不变清单」。
- **「分流候选并入 VM 是等价搬移」**：Screen 的 `LaunchedEffect(feedState.items, mergedReadLinks, inboxTriageDone)` 与 VM 内部多处调用 `buildInboxTriageCandidates` 的**时机**未必一致（Screen 是组合后效应，VM 是 Flow 合并）。假设等价可能引入「候选晚一拍/早一拍」。→ 须核对冷启动占位高度与 restoreFinished 的先后。

### 缺失场景

- **横屏分栏**：`SettingsL2Content` 在 landscape 用同一批设置 Screen；新 VM 的作用域（Activity vs 子页 backstack）未定义。若 VM 随子页销毁，横屏切换子页会丢未保存输入（如正在编辑的 RSS 名称）。
- **配置导入/导出进行中**：`ConfigImportExportScreen` 用 `AppContainer.appScope` + 前台 Service。收进 VM 后，VM `viewModelScope` 与 `appScope` 的边界须写死，否则「导出中退出页面」行为可能变。
- **速览 per-link 在搜索态**：搜索结果只取前 3 条（HomeScreen 1879 行 `items.take(3)`），这 3 条与 Feed 列表可能同 link。per-link 订阅在「搜索态 + 列表态同时可见」时是否重复订阅同一 link，须明确（重复订阅无害但浪费；须确认不引入双写）。
- **稍后读整表在分流卡**：分流「稍后」合表仍需整表（HomeScreen 474–509）。若把整表订阅下沉到分流子组，须确认「稍后读整理」（文件顶部 581–716）不依赖同一快照的瞬时一致性。

### 优先级疑问

- **必做 5（设置页全收 VM）标 P0 的理由**：它几乎不涨操作性能，主要是架构整洁。与必做 1/2/3（直接减重组）同列「必做」会稀释本波的性能叙事。→ 建议在方案里把 1/2/3 标「性能动机」、5 标「架构/可测动机」，避免验收时用「变快没」卡设置页。
- **删死页 `DeepSeekSettingsScreen`**：低风险，但它被 `SettingsCardRowConventionTest` 引用。删文件 + 改测试是顺手，但须确认没有灰度/旧文档把它当「云端 Key 页」引用（已查：仅历史归档 openspec 提到，无活代码）。

### 用户故事矛盾

- **「不拆 HomeViewModel」vs「分流候选并入 VM」**：不拆 VM 是为了避免同步成本；但把更多状态（inboxAiCandidates、readLaterEntries、aiUserProfile）塞进 `HomeViewModel` 会让它更胖。二者不矛盾（一个是文件拆分，一个是状态归属），但须写清「胖 VM + 窄订阅」是当前取舍，避免评审误以为在往「规范 MVVM」走。
- **「Screen 禁直读 AppContainer」vs「进程门控留壳层」**：`setUiPerformanceProtected` / `appResumedFlow` 计划允许留在 Screen/壳层。这与「禁直读」是显式例外，须在方案里点名豁免清单，否则守卫测试会误伤。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] 设置子页 VM 作用域（Activity 级还是子页级），横屏切换是否保留未保存输入
- [ ] 导入/导出进行中退出页面的既有行为是什么，收 VM 后如何保持
- [ ] 速览 per-link 在搜索态与列表态同 link 时的订阅去重策略
- [ ] 分流候选并入 VM 后，冷启动占位高度与 restoreFinished 的时序核对方式
- [ ] 「Screen 禁直读 AppContainer」的豁免清单（进程门控类）具体条目

### 记忆回归检查

| mem | 本需求是否可能再犯 | 处置 |
|---|---|---|
| mem-035 per-task-state-flow | 速览若订整库 Map 即再犯 | must-fix-before-propose |
| mem-090 feed-refresh-second-cold-start | 换订阅口若动 bootstrap/defer/lastLoaded 时序即再犯 | must-fix-before-propose |
| mem-091 triage-card-half-height-jump | 分流候选并入 VM 若改占位高度/restore 时序即再犯 | must-fix-before-propose |
| mem-013 feed-pending-flush | 若误把 flush 时序当「订阅问题」改即再犯 | accept-risk（本波不动 flush） |
| mem-007 cold-start-feed-stable | 同上，稳定窗语义不动 | accept-risk |
| mem-094 feed-warmup-prefer-warmed | 同上，warmedSnapshot 优先不动 | accept-risk |
| mem-101 ui-performance-protect-window | 保护窗语义不动 | accept-risk |
| mem-138/216/217 端侧并发/AI 搜索 | 不动推理调度 | accept-risk |
| mem-189 provide-unified-list-scroll | 设置子页滚动仍走统一入口 | accept-risk |
| mem-182 regression-guard-needs-memory | 新增守卫须对应 memory/spec-drift | must-fix-before-propose |
| mem-151 no-parallel-kotlin-compile | 编译串行 | accept-risk |
| mem-176 four-pillar-version-gate | 本波非岛/HDR/Live 版本；bump 已获用户明示 | accept-risk |
| mem-056/038/057 测试对齐业务现实 | 改行为须同步改单测；夹具对齐现实 | must-fix-before-propose |
| mem-083 upgrade-full-session-summary | UPGRADE/README 须覆盖本波全部主题，禁薄摘要 | must-fix-before-propose |
| mem-042 no-rollback | 不擅自 restore | accept-risk |
| mem-181 memory-conflict-ask-user | 本波未发现与既有 mem 矛盾 | accept-risk |
| mem-047 rules-not-verbal-promise | 「Screen 禁直读」若成铁律须落 rules/守卫，非口头 | must-fix-before-propose |
| mem-209 npu-settings-vocab-keep | 设置页既有 NPU 文案不得再当可选档 | accept-risk（本波不动 NPU 文案） |
