---
surface: mobile-native
req-deliver-change: perf-arch-ai-profile-14619
version-bump-authorized: true
---

## Context

基线 **1.4.6.18**（MNN 3.6 稳定性）。14619 六域全进，边界见 `revised-requirements.md`。

## Goals / Non-Goals

**Goals:**

- MyAiProfile 有界架构（VM 层）
- 画像 debounce + 每日 cap（云/端 Scheduler 统一）
- 习惯页 Unified 卡片 + 阅读 → ArticleScreen
- MNN OP_ENCODER Release 高级项；删除 mode9
- 冷启动/流畅不退步 + autotest L4 门禁
- 1.4.6.19 + README/UPGRADE

**Non-Goals:**

- 全仓 AppContainer 移除
- MNN 版本升级
- chip/边距铁律改动
- androidTest

## Architecture snapshot

详见 [`docs/architecture-snapshot-14619.md`](../../docs/architecture-snapshot-14619.md) 与 `core/` 模块。

```text
MyAiProfileScreen (Screen)
  └── MyAiProfileViewModel
        ├── AiUserProfileDataStore.profileFlow + readLinks（近期阅读及时刷新）
        ├── AiProfileSettingsDataStore (debounce/cap)
        ├── AiProfileScheduler.enqueue* / manual
        └── InferenceTaskCoordinator (refresh UI state)

FeedCacheWarmupCoordinator — AppContainer 早期 feed 磁盘预热 → HomeViewModel 首屏
UiPerformanceCoordinator — 滚动保护；刷新/缓存插入 defer 全量 replace

AiProfileScheduler
  ├── debounceMs ← settings
  ├── dailyIncrementalCount ← settings + midnight reset
  ├── shouldEnqueueAuto(trigger) — cap/debounce/manual-only
  └── exempt: Manual, DailyBeforeInboxTriage, Full*, AfterCleanup

OnDeviceTaskQueue — 同 batch 内跳过重复 3s 间隔；hasForegroundOnDeviceWork()
LlmTaskRouter.ensureEmbeddingLoaded — uiPerformanceProtected / 前台队列 defer

PanelCoordinator (unchanged) — 面板子系统仍 VM 驱动
AppContainer — 全局 init；习惯页经 VM
```

## Decisions

### D1 — MyAiProfileViewModel

- Activity/Nav 作用域 VM；Screen 只收 UiState + 事件
- 测试：`MyAiProfileViewModelTest` debounce/cap 显示、refresh 触发

### D2 — 画像频率

| 设置 | 值 | 默认 |
|------|-----|------|
| debounce | IMMEDIATE(0) / STANDARD(30s) / POWER_SAVE(5min) / MANUAL_ONLY | STANDARD |
| daily cap | UNLIMITED / LOOSE(5) / STANDARD(3) / MINIMAL(1) | STANDARD |

- Cap 触顶：skip enqueue + 习惯页 subtle 提示；pending 合并至次日
- 「仅手动」：自动 trigger 不 enqueue（exempt 仍执行）

### D3 — 阅读跳转

- `feedRepository.getCachedItemByLink(link)` 命中 → `onOpenArticle(link)`
- miss → Toast「资讯已过期」；可选复制 link（long press 或 secondary action 若已有模式）

### D4 — OP_ENCODER Release 高级项

- DataStore `npu_first_load_tuning_allowed` default false
- `LlmTaskRouter`：Release 读 DataStore；Debug 仍用 debug 开关
- JNI `g_npu_tuning_enabled` 仅在：allowed && !cached && !uiPerformanceProtected && (background || loadingFromLlmSettings)

### D5 — mode9 删除

- 移除 UI/DataStore/Router/JNI setter/export
- Import：strip `debug_attention_mode_9`

### D6 — 冷启动

- 文档化 `AppContainer.init` 主线程 work；可选：feed warmup 与 rss 预热顺序调整（须 manual-qa 不退步）

## Risks / Trade-offs

- 六域并行 → Phase 5 按 task 顺序，Phase 6 full autotest
- Release tuning ON → 与流畅冲突 → 默认 OFF + 安全窗

## QA

**Phase 6 门禁（用户决策 stop4-d-1）**：`installDebug` + `manual-qa.md` 14 条用户手动验收 + 助手分析 debug logcat。**不以 autotest 为 ship 门禁。**

Phase 5 单元测试（Task 0.x BUILD）仍保留。

见 `manual-qa.md` §日志标签。

## 测试覆盖图

| 域 | 单测 | manual-qa | autotest |
|----|------|-----------|----------|
| 画像 Scheduler | Task 0.1 | cap/debounce/exempt | — |
| ConfigImport | Task 0.2 | — | — |
| MyAiProfile VM | Task 1.1 | 加载/刷新 | — |
| MNN encoder | Task 4.1 | Debug+Release 高级 | 可选参考 |
| mode9 删除 | Task 4.2 | 无 UI | — |
| 端侧/启动 | Task 5.1 | 冷启动/滑动 | 可选参考 |
| E2E 画像 | — | 频率+跳转 | — |

## 统一审计报告

> 分支：main | 更新：2026-06-25

### 一句话结论

计划**可实施**：QA 策略已改为**用户手动验收 + debug logcat 分析**（不以 autotest 为 Phase 6 门禁）。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 需求已修订锁定 |
| 0B health | DONE_WITH_CONCERNS | 大仓；有界触碰 |
| 1 CEO | DONE | 价值清晰 |
| 2B plan-design-review | DONE | Unified 路径明确 |
| 3 eng-review | DONE | D4 安全窗 Task 4.1 已补丁 |
| 4 investigate | SKIP | greenfield |
| **QA 策略修订** | DONE | stop4-d-1：manual + log；autotest 非门禁 |

### 你已确认的决定

- Phase 6：**手动验收 + debug log**，不用 autotest 门禁
- 审计补丁 Task 2.1/4.1 已 confirm
- 六域全进维持

### 待你决定

- （无阻塞项）

### 专业修改摘要（本轮 revise-audit）

1. Task 10 → installDebug + manual-qa 14 条 + logcat 标签分析
2. proposal/design QA 节同步
3. manual-qa.md 增 §日志

### 明确不做（NOT in scope）

- Phase 6 autotest 作为 ship 硬门禁

**VERDICT:** 可实施（DONE — QA 策略已对齐用户）

