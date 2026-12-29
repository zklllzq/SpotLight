## Why

AI 速览批量产出 60+ 条，远超用户预期。根因是 24h 时间窗口用文章发布时间 `pubDate`（RSSHub/聚合源常设为抓取时刻≈now，导致整源条目全过窗口）、入口对全量 feed 重复判定、缺未读过滤、缺失败熔断、字数阈值 inputKind 传参不准、排序口径与过滤口径不一致。同时云端推理从 DeepSeek V4 Pro 切到 V4 Flash 降本。

## What Changes

- **24h 窗口口径切换**：`ArticleInsightRepository.isWithin24HoursForInsight` 从用 `pubDate`（发布时间）改为用 `firstSeenAt`（LightSpot 首次见到该资讯的收录时间），根治 RSSHub `pubDate=now` 失效
- **FeedItem 新增 `firstSeenAt` 字段**：由 `FeedCacheDataStore.saveItems` 在首次见到时填充，旧缓存回退 `pubDate` 兼容
- **入口收窄为新增 diff**：`HomeViewModel.scheduleAiInsightForFeedItems` 维护 `lastScheduledLinks`，只把"本次刷新新增"的 items 传入 scheduler；上一批未完成的由现有 `mergeInsightPendingQueue` 自动保留合并
- **加未读过滤**：`listPendingInsightGenerationItems` 入口批量预加载 `readLinks` 为 Set，循环内 O(1) 查询，已读不入选
- **失败熔断**：`shouldReuseExistingInsight` 对"生成失败"状态加 6h 熔断（失败 ≥2 次后 6h 内不再入选），失败计数写入 `InsightStatusMeta`
- **字数阈值 inputKind 传参修正**：`shouldRunInsightLlmForArticlePagePlainBody` 增加inputKind 参数替代硬编码 `FULL_BODY`；阈值数值保持 3000/6000 不变（仅语义修正，无行为变化）
- **排序口径统一**：`sortFeedItemsByNewestFirst` 改用 `firstSeenAt` 排序（回退 `pubDate`），与过滤口径一致，批次内推理顺序为最新→最早
- **DeepSeek V4 Pro → V4 Flash**：`DeepSeekModel.kt` `ARTICLE_QUICK_READ` 绑定改 `V4_FLASH`；`SummaryService.generateArticleInsightJson` 默认值同步
- **字数计算排除裸 URL**（R8，STOP_3 revise 补充）：`rssPlainTextForInsightThreshold` 与 `shouldRunInsightLlmForArticlePagePlainBody` 在去 HTML 标签后、计长前去裸 URL 文本（`https?://...`），避免 RSS description 里的图片/视频裸 URL、anchor text 是 URL 的链接被算进字数阈值
- **merge 重新过 24h 窗口**（R9，STOP_5 后用户补充）：`mergeInsightPendingQueue` 加可选 `withinTimeWindow` 过滤参数，对 carried-over pending（上一批未完成项）与 newPending 统一在 merge 出口重新过 24h 时间窗口，避免分流中断后恢复的旧批次未完成项已超 24h 仍入选
- **firstSeenAt 填充逻辑修复**（R10，release QA 回归）：`FeedCacheDataStore.saveItems` 的 existing 查询改为包含所有旧缓存（含 firstSeenAt=0），旧缓存 firstSeenAt=0 保留 0（判定层回退 pubDate），只有真正全新的 item 才填 now，根治老用户升级后第二次刷新 177 条爆量
- **worker stale break 保留 pending + 创建排队卡**（R11，release QA 回归）：`runBatchWorker` stale break 时走 non-terminal 分支 restore pending + 触发 resumeSchedule；`runScheduleForFeedItems` defer worker 时若 pending 非空且无速览卡则创建排队卡（dependencyPhase=待 AI 分流），恢复"分流触发 → 结束 worker → 排队卡等待"行为

## Capabilities

### New Capabilities

无新建 capability。本 change 扩展既有 `ai-task-orchestration`。

### Modified Capabilities

- `ai-task-orchestration`：新增 AI 速览判定口径 Requirements——24h 窗口基于收录时间 `firstSeenAt`、已读不入选、失败 ≥2 次 6h 熔断、批次内推理按 `firstSeenAt` 最新→最早排序。DeepSeek 模型切换为 implementation detail（design/tasks 覆盖，不进 spec）。

## Impact

- **数据模型**：`FeedItem` 新增 `firstSeenAt: Long` 字段（`@SerializedName("first_seen_at")`，默认 0L 兼容旧缓存）；`InsightStatusMeta` 新增 `recentFailureCount`/`lastFailureAt` 字段
- **缓存层**：`FeedCacheDataStore.saveItems` 填充/保留 `firstSeenAt`
- **判定层**：`ArticleInsightRepository`（时间窗口、未读过滤、失败熔断、排序、inputKind 传参）、`ArticlePagePlainBodyForInsight`（inputKind 参数）、`ArticleInsightRssPlainTextLength`（去裸 URL）
- **字数计算口径**：`rssPlainTextForInsightThreshold` 与 `shouldRunInsightLlmForArticlePagePlainBody` 去裸 URL 文本，避免图片/视频 URL 被算字数
- **入口层**：`HomeViewModel` 维护 `lastScheduledLinks`（上限 500）
- **模型层**：`DeepSeekModel` 映射表 1 行 + `SummaryService` 默认值 1 行
- **依赖注入**：`ArticleInsightRepository` 构造新增 `ReadLinksDataStore` 注入
- **向后兼容**：旧缓存 `firstSeenAt=0` 回退 `pubDate`；`InsightStatusMeta` 新字段默认值兼容旧序列化
- **版本号**：不更新（用户本轮明确）

## 项目记忆合规

本 change 触达以下 memory 条目，均已核对并遵守：

**边界与禁区**：
- mem-020 ai-insight-batch-merge：遵守——`listPendingInsightGenerationItems` 候选不被 skip 桶过滤；不动 `mergeInsightPendingQueue` 拼接顺序
- mem-021 ai-insight-worker-claim：遵守——不动 worker claim 时序（launch 前同步置 batchJob + 原子 claim workQueue）
- mem-022 ai-insight-debug-discipline：遵守——先调查根因（graphify query + explore subagent 核对 8 项 plan 假设）再改，非补丁式双入口
- mem-033 lazycolumn-key-dedup：不适用

**用户强调**：
- mem-010 llm-prompt-quality：**已确认不违背**——R5 仅修正 inputKind 传参，阈值数值保持 3000/6000 不变（STOP_2 澄清），非"缩短正文换性能"
- mem-018 foreground-task-lease：遵守——不动 `ForegroundTaskExecutor` 租约
- mem-022 ai-insight-debug-discipline：遵守（同上）
- mem-029 capability-userstop-separation：遵守——不动 `userStopRequested`/capability disable 路径

**架构锚点**：
- mem-023 ai-insight-batch-scheduler：遵守——pending/worker/handoff 唯一权威 `AiInsightBatchScheduler` + `scheduleExecutionMutex`；VM 不裸 merge/clear pending，`lastScheduledLinks` diff 仍走 `scheduleForFeedItems` 入口

**流程偏好**：暂无

**override 声明**：无 override，全部遵守。
