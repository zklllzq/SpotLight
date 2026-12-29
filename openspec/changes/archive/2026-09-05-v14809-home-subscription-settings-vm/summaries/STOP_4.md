# STOP_4 — 统一审计（全文）

- change：v14809-home-subscription-settings-vm
- 分支：feat/v14809-home-subscription-settings-vm
- 时间：2026-09-05

## 统一审计报告

> 分支：feat/v14809-home-subscription-settings-vm | 更新：2026-09-05T11:20:00+08:00

### 一句话结论

方案与既有架构决策、记忆铁律一致；规格 12 条 delta 均为「订阅边界 + 设置 VM + 版本登记」，无对外行为回归风险；可实施。

### 规格真改动

- `app-architecture-snapshot`（MODIFIED）：「Screen 禁直读 AppContainer」从 MyAiProfile 单页推广到全部设置子页 + 首页，含进程门控豁免清单。
- `home-feed-subscription-scoping`（ADDED ×4）：Screen 只订 VM 切片；速览 per-link；稍后读整表下沉；分流候选 VM 单源。
- `settings-viewmodel-boundary`（ADDED ×5）：设置子页经本页 VM；已有 VM 收干直读；Activity 级作用域；导入导出存活；删死页。
- `config-import-export`（ADDED ×1）：导入导出经 VM 装配，任务不随子页销毁。
- `version-aware-data-migration`（ADDED ×1）：14809 无存储变化声明。

### 阶段状态

| 阶段 | 状态 | 说明 |
|---|---|---|
| 0A 澄清 | DONE | 需求在计划阶段已明确（必做 1/2/3/5 + 版本 + 文档 + 编译） |
| 0B 健康 | DONE_WITH_CONCERNS | 未跑健康分；本波不改架构骨架，沿用既有单测门禁 |
| 1 CEO | DONE | 范围/优先级已在 STOP_1/2/3 拍板 |
| 2A 设计咨询 | DONE | 无新 UI；复用现有 Unified 组件与壳 |
| 2B 设计评审 | DONE | `visual_preview.enabled=false`（无新布局，用户选不出图） |
| 3 工程评审 | DONE | 见下「工程核对」 |
| 4 根因 | DONE | 非 bug 修复，属架构收紧 |

### 工程核对

- **架构**：胖 VM + 窄订阅为当前取舍（不拆 HomeViewModel）；设置 VM Activity 级；Factory 装配对齐 `HomeViewModelDependencies`。
- **性能**：速览 per-link + `distinctUntilChanged`（mem-035）；稍后读整表下沉；分流候选单源。不动推理/预热/保护窗。
- **测试**：新增守卫（HomeScreen 订阅、设置 Screen 禁直读）+ 速览 distinct 单测 + 分流黄金样本；跑既有 InboxTriage/ReadLater/HomeAiInsight 三测。
- **版本**：1.4.8.09 / 14809；迁移 noStorageChanges；钉点 14808 历史化 + 新建 14809。
- **编译**：debug/release 串行（mem-151），error/warning 清零。

### Memory 合规

PASS（mem-035/090/091/013/007/094/101/138/216/217/189/182/151/176/056/038/057/083/047/042/181/209 均已核对；无冲突）

### 你已确认的决定

- 必做 1/2/3/5；删死页；版本 1.4.8.09；更新 README/UPGRADE；编译清零
- 设置范围：全部仍直读的设置子页收 VM
- 形态：安卓手机；不出效果图
- STOP_2 五条遗留：全部「写方案前必须先改」，已在 design 处置

### 待你决定

无新增待决定项。

### 专业修改摘要

- 首页：VM 新增公开切片（主题/画像/triageDone/批 pending/readLaterEntries/inboxAiCandidates）；Screen 删直读。
- 速览：`rememberArticleInsightCard(link)` per-link + distinctUntilChanged。
- 设置：新建 RSS/More/CloudLlm/ConfigImportExport VM；收干 DataCleanup/AiCapability/MyAiProfile。
- 死页：删 `DeepSeekSettingsScreen.kt` + 改守卫清单。
- 版本/迁移/钉点/README/UPGRADE。

### 明确不做（NOT in scope）

- 拆 HomeViewModel 成多 VM
- 动推理 Coordinator / 预热 / 滚动保护窗
- 降玻璃 / 动效 / chip 边距
- 改导入导出/清理/RSS 业务行为
- 收文章页/稍后读列表/主题分类/推理任务列表/播客主列表（非设置子页）

**VERDICT:** 可实施
