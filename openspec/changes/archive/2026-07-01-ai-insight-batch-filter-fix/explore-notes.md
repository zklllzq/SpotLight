---
type: Explore Notes
title: Explore — ai-insight-batch-filter-fix
description: Phase 1 探索结论（req-to-deliver）。AI 速览判定失效修复 + DeepSeek V4 Flash 切换。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-01T12:28:00+08:00
change: ai-insight-batch-filter-fix
---

# Explore Notes — ai-insight-batch-filter-fix

## graphify 摘要

- `graphify_bootstrap`: exists（`graphify-out/graph.json` 已存在，直接 query）
- query 收敛核心模块（community 标识）：
  - `ArticleInsightRepository` (c=116) — `listPendingInsightGenerationItems` L29、`ensureFromFeedItem` L77、`shouldReuseExistingInsight` L294、`sortFeedItemsByNewestFirst` L311、`buildShortContentSkipInsight` L321
  - `AiInsightBatchScheduler` (c=44) — `runScheduleForFeedItems` L451、`runBatchWorker` L711、`handleItemRetry` L867、`startBatchWorkerIfNeeded` L623
  - `AiInsightScheduleOrchestration` (c=146) — `mergeInsightPendingQueue` L74
  - `ArticlePagePlainBodyForInsight` (c=377) — `resolveArticlePagePlainBodyForInsightThreshold` L15
  - `DeepSeekModel` (c=302) — L17、L35
- investigator: skipped — graphify 已收敛 ≤3 核心模块，plan 已详尽指明文件（>5 路径但模块边界清楚），用 explore subagent 核对 plan 假设即可。

## Plan 假设核对（8 项）

| # | 假设 | 结论 | 要点 |
|---|---|---|---|
| 1 | FeedItem 无 firstSeenAt | ✓ | `FeedItem.kt` L7-19 仅 title/link/description/pubDate/source/imageUrl/imageUrls/descriptionHtml/sourceUrl |
| 2 | ArticleInsightRepository 未注入 ReadLinksDataStore | ✓ | 构造 L12-14 仅 ArticleInsightDataStore；`AppContainer.kt` L1097 单参实例化；`AiInsightBatchScheduler` L114 已注入 readLinksDataStore 可参考 |
| 3 | inputCharThresholdForInsight 有 RSS 独立阈值 | ⚠ 需新增 | `InsightModels.kt` L83-84：FULL_BODY 与 RSS 共用 3000/6000；inputKind 仅影响语言检测口径 L58-61，无 RSS 独立数值 → plan R5-b 须新增 RSS_BODY 更高阈值 |
| 4 | meta 无失败计数字段 | ✓ | `InsightStatusMeta` L11-28 无 recentFailureCount/lastFailureAt/executionLogLines；失败态用 `stalenessHint`（`INSIGHT_STALENESS_GENERATION_FAILED = "生成失败"` L288）可复用 + 新增计数字段 |
| 5 | HomeViewModel 无 lastScheduledLinks | ✓ | L1752-1754 全量 items 转 scheduleForFeedItems；L2297 传全量。Scheduler L146 有 processedLinks（批内去重），非 VM 级跨批去重 → plan R2 须新增 VM 级 lastScheduledLinks |
| 6 | shouldReuseExistingInsight 对生成失败返回 false | ✓ | L298 `stalenessHint == INSIGHT_STALENESS_GENERATION_FAILED` → false；L419 写入占位 |
| 7 | DeepSeekModel L35 ARTICLE_QUICK_READ→V4_PRO | ✓ | L22 V4_FLASH 已定义；L35 绑定 V4_PRO |
| 8 | generateArticleInsightJson 默认 V4_PRO | ✓ | **路径修正**：`data/source/SummaryService.kt`（非 data/remote）L721-727 默认 V4_PRO → plan 路径需修正 |

## 历史记忆核对（Phase 1 必读 §：边界与禁区、架构锚点、流程偏好）

### 边界与禁区
- mem-001 unified-dialog-fade：不适用（本需求无 dialog 渐隐）
- mem-002 unified-image-crossfade：不适用
- mem-003 topbar-frosted-glass：不适用
- mem-004 chip-layout-margins：不适用（不动 chip 边距）
- **mem-020 ai-insight-batch-merge**：**已核对，本需求严格遵守** — skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不被 skip 过滤。plan R1-R7 不动 merge 拼接顺序，仅改排序口径，符合。
- **mem-021 ai-insight-worker-claim**：**已核对，本需求不动 worker claim 逻辑** — worker 须 launch 前同步置 batchJob 并原子 claim workQueue。plan 不触及 claim 时序。
- **mem-022 ai-insight-debug-discipline**：**已核对，本需求先调查根因再改** — 已拉代码事实（grep + Read + graphify query + explore subagent 核对），非补丁式双入口。plan 是系统性方案。
- mem-033 lazycolumn-key-dedup：不适用

### 架构锚点
- mem-006 feed-cover-coordinator：不适用
- mem-007 cold-start-feed-stable：不适用
- mem-013 feed-pending-flush：不适用
- **mem-017 foreground-task-lease**：**已核对** — 本需求不动 ForegroundTaskExecutor 租约，仅改过滤逻辑与排序口径。
- **mem-023 ai-insight-batch-scheduler**：**已核对，本需求严格遵守** — pending/worker/handoff 唯一权威 AiInsightBatchScheduler + scheduleExecutionMutex；VM 禁止裸 merge/clear pending。plan R2 只在 VM 维护 lastScheduledLinks diff，仍走 scheduleForFeedItems 入口，不裸 merge。
- mem-026 capability-lifecycle-batch-stop：不适用
- mem-034 prevec-npu-contention-source：不适用

### 流程偏好
- 暂无

## 需求分析报告：ai-insight-batch-filter-fix

### 1. 问题定义

- **核心问题**：AI 速览批量产出 60+ 条，用户设定限制后仍爆量，怀疑判定失效。
- **来源**：用户刷新资讯后观察到批量 AI 速览 60+ 条，认为 24h 内不可能有这么多符合限制（尤其字数限制严格）的资讯。
- **紧迫性**：中高 — 浪费云端推理配额（DeepSeek V4 Pro 费用），且用户体验上"AI 速览"不再像"精选"而像"全量"。

### 2. 利益相关方

| 角色 | 诉求/痛点 | 影响 |
|---|---|---|
| 用户（主要） | AI 速览应精准、少量、高质量，符合"24h 内值得速览"预期 | 配额浪费、速览贬值 |
| 云端推理成本 | V4 Pro 单价高，60+ 条/刷新成本显著 | 切 V4 Flash 降本 |
| 端侧性能 | 批量过大导致 worker 长时运行 | 占用前台租约 |

### 3. 约束

- **版本号不更新**（用户本轮明确）
- 遵循 unified-components / code-standards / on-device-llm-optimization 规则
- 不动 merge 拼接顺序（mem-020）、不动 worker claim 时序（mem-021）、不裸 merge/clear pending（mem-023）
- 端侧模型槽位与云端模型无关（OnDeviceLlmDataStore 不动）
- DeepSeek API endpoint / API key 不动（Pro/Flash 共用）

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|---|---|---|---|
| firstSeenAt 字段新增致旧缓存反序列化异常 | 低 | 中 | 默认 0L 兼容；首次 save 填充 now |
| RSS_BODY 阈值设过高致正常资讯被 skip | 中 | 中 | 阈值 CJK 6000/英文 12000（2x FULL_BODY），可调 |
| lastScheduledLinks 无界增长 | 低 | 低 | 上限 500，LinkedHashSet 保序清理 |
| 失败熔断 6h 太长致用户等待 | 低 | 低 | 6h 后自动放回候选重试 |
| V4 Flash 质量不如 Pro | 中 | 中 | Flash 已用于分流环节（ai分流整体交付 plan），质量已验证 |

### 5. 建议方向

| 方向 | 优 | 劣 |
|---|---|---|
| A. 系统性收紧判定链（plan 现方案 R1-R7 + DeepSeek 切换） | 根治、可验证、架构清晰 | 改动面 8 文件 |
| B. 仅加批次上限 take(20) | 改动最小 | 治标不治本，过滤仍失效，上限击中后新资讯被饿死 |
| C. 仅切 DeepSeek Flash 降本 | 成本立降 | 不解决爆量，Flash 单价低但 60+ 条仍浪费 |

**推荐 A**（用户已选）：系统性修复 + 切 Flash，根治爆量 + 降本。

### 6. 待确认问题

- 无（INIT 已确认所有决策：firstSeenAt、未读过滤、不加批次上限、kind_aware 阈值、entry diff、失败熔断、排序口径 firstSeenAt、DeepSeek Flash）

## caveman lite 查阅包

| 项 | 内容 |
|---|---|
| 根因 | R1 24h 窗口用 pubDate（RSSHub=now 失效）+ R2 入口传全量 + R3 无未读过滤 + R5 字数回退偏宽 + R6 失败无熔断 |
| 修复 | R1 firstSeenAt 字段+窗口切换 / R2 VM diff / R3 未读过滤批量预加载 / R5 RSS_BODY 阈值 / R6 6h 熔断 / R7 排序口径统一 / DeepSeek Flash |
| 改动文件 | FeedItem.kt、FeedCacheDataStore.kt、ArticleInsightRepository.kt、ArticlePagePlainBodyForInsight.kt、InsightModels.kt、HomeViewModel.kt、DeepSeekModel.kt、SummaryService.kt（路径 data/source） |
| memory 合规 | mem-020/021/022/023/017 已核对，本需求不触禁区 |
| plan 修正 | R5-b 须新增 RSS_BODY 阈值（现有共用 3000/6000）；SummaryService 路径 data/source 非 data/remote |
| 待决策 | 无 |
