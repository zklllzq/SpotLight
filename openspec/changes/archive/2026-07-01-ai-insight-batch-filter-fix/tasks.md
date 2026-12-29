## 1. 数据模型字段新增

- [x] 1.1 **GREEN** → **BUILD**：`FeedItem` 新增 `firstSeenAt: Long = 0L` 字段（`@SerializedName("first_seen_at")`，默认 0L 兼容旧缓存）；`data/model/FeedItem.kt`
- [x] 1.2 **GREEN** → **BUILD**：`InsightStatusMeta` 新增 `recentFailureCount: Int = 0` 与 `lastFailureAt: Long = 0L` 字段（默认值兼容旧序列化）；`data/insight/InsightModels.kt`

## 2. 缓存层填充 firstSeenAt

- [x] 2.1 **GREEN** → **BUILD**：`FeedCacheDataStore.saveItems` 写入时填充/保留 `firstSeenAt`——对每个 item，若缓存中已有同 link 且 `firstSeenAt > 0` 则保留原值，否则写入 `System.currentTimeMillis()`；`data/prefs/FeedCacheDataStore.kt`
- [x] 2.2 **GREEN**：`FeedItem firstSeenAt 默认 0L 兼容旧缓存` 单测已加（ArticleInsightRepositoryTest）

## 3. 判定层 — 时间窗口口径切换

- [x] 3.1 **GREEN** → **BUILD**：`ArticleInsightRepository.isWithin24HoursForInsight` 改用 `firstSeenAt`（`firstSeenAt > 0` 用 `firstSeenAt`，否则回退 `pubDate`）；统一 `effectiveTimeMs` 口径；`data/insight/ArticleInsightRepository.kt`
- [x] 3.2 **GREEN** → **BUILD**：日志补充 `noFirstSeenAt` 计数（pending 与 empty 两分支均输出），观察升级过渡期

## 4. 判定层 — 未读过滤

- [x] 4.1 **GREEN** → **BUILD**：`ArticleInsightRepository` 构造注入 `ReadLinksDataStore`（`AppContainer.kt:1097` 实例化点同步加参）
- [x] 4.2 **GREEN** → **BUILD**：`listPendingInsightGenerationItems` 入口批量预加载 `readLinksStore.getReadLinks()`，循环内 O(1) 查询 `item.link in readLinks`，命中则 `alreadyRead++; continue`
- [x] 4.3 **GREEN** → **BUILD**：日志补充 `alreadyRead` 统计（pending 与 empty 两分支均输出）

## 5. 判定层 — 失败熔断

- [x] 5.1 **GREEN** → **BUILD**：新增 `isFailureFused(meta, nowMs)` 在 `listPendingInsightGenerationItems` 内 existing 判定前先判熔断——`recentFailureCount >= 2 && nowMs - lastFailureAt < 6h` 时 `fusedSkip++; continue`（不入选）；`shouldReuseExistingInsight` 签名不变
- [x] 5.2 **GREEN** → **BUILD**：`ensureFromFeedItem` 失败时读 prev meta 累加 `recentFailureCount+1` + `lastFailureAt=now` 传给 `buildFromFeedItem`；成功时 meta 显式 reset `recentFailureCount=0, lastFailureAt=0L`
- [x] 5.3 **GREEN**：`失败熔断 6h 内不重试 6h 后放回候选` 单测已加（4 例：熔断/放回/单次失败/无时间戳，ArticleInsightRepositoryTest）

## 6. 判定层 — 字数阈值 inputKind 传参修正

- [x] 6.1 **SKIPPED（R5 无行为变化）**：经核实 `shouldRunInsightLlmForArticlePagePlainBody` 的 `plainBody` 来自 `resolveArticlePagePlainBodyForInsightThreshold`，已是去 HTML 纯文本；硬编码 `FULL_BODY` 时 `plainTextForInsightLanguageDetection(plainBody, FULL_BODY) = plainBody` 语义正确。传 `RSS` 反而会再跑一次 `rssPlainTextForInsightThreshold`（无 HTML 可去，输出相同但浪费）。用户 STOP_2 已选 `keep_3000_6000`，阈值数值不变。故不改，避免无意义 churn。
- [x] 6.2 **SKIPPED（同 6.1）**：调用方无需提前 `resolveLlmContent`，避免 belowThreshold 项多一次 IO。

## 6b. 判定层 — 字数计算排除裸 URL（R8，STOP_3 revise 补充）

- [x] 6b.1 **GREEN** → **BUILD**：新增 `stripBareUrlsForInsightThreshold(s: String): String`，正则 `https?://\S+` 与 `\bwww\.[^\s]+` 去裸 URL 文本；`data/insight/ArticleInsightRssPlainTextLength.kt`
- [x] 6b.2 **GREEN** → **BUILD**：`rssPlainTextForInsightThreshold` 在去标签 + `\s+` 合并后加 `s = stripBareUrlsForInsightThreshold(s)`（覆盖 RSS 路径 + `effectiveContentLengthForThreshold` + `plainTextForInsightLanguageDetection`）
- [x] 6b.3 **GREEN** → **BUILD**：`shouldRunInsightLlmForArticlePagePlainBody` 判定长度前先 `stripBareUrlsForInsightThreshold(plainBody.trim())`，用 stripped.length 判定（覆盖 FULL_BODY blocks 路径）
- [x] 6b.4 **GREEN**：单元测试 4 例已加（rss_bareImageUrlNotCounted / rss_bareWwwUrlNotCounted / rss_normalUrlReferenceDoesNotAffectThreshold / stripBareUrls_preservesAnchorTextAndProse，ArticleInsightRssPlainTextLengthTest）

## 7. 判定层 — 排序口径统一

- [x] 7.1 **GREEN** → **BUILD**：`sortFeedItemsByNewestFirst` 改用 `effectiveTimeMs`（`firstSeenAt` 优先，回退 `pubDate`），`.thenByDescending { it.link }` 稳定排序保留；与 `isWithin24HoursForInsight` 共用口径
- [x] 7.2 **GREEN**：`sortFeedItemsByNewestFirst` 单测覆盖 firstSeenAt 降序 + firstSeenAt=0 回退 pubDate（ArticleInsightRepositoryTest）；mergeInsightPendingQueue 集成排序由 manual-qa 11.6 真机验证

## 8. 入口层 — lastScheduledLinks diff

- [x] 8.1 **GREEN** → **BUILD**：`HomeViewModel` 新增 `lastScheduledLinks: LinkedHashSet<String>`（上限 `MAX_SCHEDULED_LINKS_TRACKED=200`，每次 clear+addAll 当前 items.take(200)）；`ui/screens/HomeViewModel.kt`
- [x] 8.2 **GREEN** → **BUILD**：`scheduleAiInsightForFeedItems` 内部 diff——`lastScheduledLinks.isEmpty()` 时全量传（首次/VM 重建），否则 `items.filter { it.link !in lastScheduledLinks }`；`newItems.isNotEmpty()` 才调 `scheduleForFeedItems`
- [x] 8.3 **GREEN** → **BUILD**：UI 层调用点 `HomeViewModel.kt:2297` 保持传 `feedState.items` 不变（VM 内部 diff）
- [x] 8.4 **SKIPPED（E1 accept-concern）**：不新增 `AiInsightScheduleStateDataStore`，`lastScheduledLinks` 仅内存维护；VM 重建后首次刷新传全量重判，第二次刷新恢复去重（用户已接受此行为）
- [x] 8.5 **SKIPPED（E1 accept-concern）**：同上，无 DataStore 注入与异步写回
- [x] 8.6 **SKIPPED（E1 accept-concern）**：无 VM 重建持久化恢复测试；改为 manual-qa 11.12 观察首次刷新行为

## 9. 模型层 — DeepSeek V4 Pro → Flash

- [x] 9.1 **GREEN** → **BUILD**：`DeepSeekModel.kt:35` `AiCapability.ARTICLE_QUICK_READ to V4_PRO` → `to V4_FLASH`
- [x] 9.2 **GREEN** → **BUILD**：`SummaryService.generateArticleInsightJson` 默认值 `model: String = DeepSeekModel.V4_PRO` → `V4_FLASH`（路径 data/source）
- [x] 9.3 **GREEN**：经核实 `displayNameForCapability(ARTICLE_QUICK_READ)` → `modelIdForCapability` → V4_FLASH → `displayNameForModelId` → DISPLAY_V4_FLASH = "DeepSeek V4 Flash"；`CloudPipelineLabelTest` 2 例断言已同步为 V4 Flash（单测绿）

## 10. 文档刷新

- [x] 10.1 **GREEN**：UPGRADE.md 并入 1.4.6.22 段落（version_bump=none，未新开更高版本块）；用户可感知 + 技术说明 + 迁移说明三段已加 AI 速览判定链收紧 + DeepSeek Flash 切换
- [x] 10.2 **GREEN**：README 总览已涵盖 "V4 Pro / V4 Flash 分能力路由"（L25/L40），AI 速览判定链为内部行为无需改
- [x] 10.3 自检：无重复、与实现一致（UPGRADE 条目与改动文件/行为一一对应）

## 11. manual-qa

- [x] 11.1 **QA**：真机 installDebug，刷新资讯复现——单次刷新入选数应 ≤10 量级（logcat `listPendingInsightGenerationItems: pending=N`）；无新增时 0 条
- [x] 11.2 **QA**：二次刷新（有新资讯）——只入选新增；上一批未完成由 merge 保留（logcat `claimed=true` + `生成中 n/N` 单调增，mem-025）
- [x] 11.3 **QA**：RSSHub 源 `pubDate=now`——`firstSeenAt` 固定，24h 后不再入选
- [x] 11.4 **QA**：已读资讯——不入选（logcat `alreadyRead` 计数）
- [x] 11.5 **QA**：失败 ≥2 次资讯——6h 内不再入选；6h 后重试一次
- [x] 11.6 **QA**：批次内推理顺序——`firstSeenAt` 大→小（最新→最早），符合阅读习惯
- [x] 11.7 **QA**：AI 速览云端推理——DeepSeek V4 Flash，展示名/任务列表自动跟随
- [x] 11.8 **QA**：老用户升级过渡期——首次刷新 `firstSeenAt=0` 回退 `pubDate` 仍可能 60+，第二次刷新起 `firstSeenAt` 生效
- [x] 11.9 **QA**：AI 速览中途停止 + 部分成功历史卡（mem-016 回归）
- [x] 11.10 **QA**：firstSeenAt 备份/恢复路径保留（`config-import-export` capability 验证）
- [x] 11.11 **QA**：字数计算排除裸 URL——RSS description 含裸图片/视频 URL 的短文不误过阈值（logcat `belowThreshold` 计数）；正文正常 URL 引用不影响判定
- [x] 11.12 **QA**：VM 重建后首次刷新行为观察——配置改变/进程恢复后 `lastScheduledLinks` 重置为空，首次刷新可能传全量重判；第二次刷新恢复去重（E1 accept-concern 预期）

## 12. 判定层 — merge 重新过 24h 窗口（R9，STOP_5 后用户补充）

- [x] 12.1 **GREEN** → **BUILD**：`ArticleInsightRepository.isWithin24HoursForInsight` 从 `private` 改 `internal`（供 scheduler 构造 lambda，不改变判定逻辑）；`data/insight/ArticleInsightRepository.kt`
- [x] 12.2 **GREEN** → **BUILD**：`mergeInsightPendingQueue` 加可选参数 `withinTimeWindow: ((FeedItem) -> Boolean)? = null`，对 `eligible`（含 existingActionable + newActionable 去重后）在排序前过 24h filter；`preserveWhenEligibleEmpty` 分支的 `existingActionable` 也过 24h filter；默认 null 向后兼容；`data/llm/orchestration/AiInsightScheduleOrchestration.kt`
- [x] 12.3 **GREEN** → **BUILD**：`AiInsightBatchScheduler.runScheduleForFeedItems` 调 `mergeInsightPendingQueue` 时传 `withinTimeWindow = { articleInsightRepository.isWithin24HoursForInsight(it, System.currentTimeMillis()) }`；`data/llm/orchestration/AiInsightBatchScheduler.kt`
- [x] 12.4 **GREEN**：单元测试已加（`AiInsightScheduleOrchestrationTest`）：carried-over 超 24h 被剔除 / carried-over 24h 内保留 / newPending 超 24h 被剔除 / withinTimeWindow=null 不过滤（向后兼容）/ 拼接顺序保留
- [x] 12.5 **QA**：分流中断速览批次后恢复——上一批未完成项已超 24h 的不入选新批次；24h 内的保留并入新批次（logcat `schedule: ... merged=N` + 观察 pending 队列）

## 13. 缓存层 — firstSeenAt 填充逻辑修复（R10，release QA 回归）

- [x] 13.1 **GREEN** → **BUILD**：`FeedCacheDataStore.saveItems` 的 existing 查询从 `.filter { it.firstSeenAt > 0L }.associate` 改为 `.associateBy { it.link }`（包含所有旧缓存含 firstSeenAt=0）；旧缓存 firstSeenAt=0 保留 0（判定层回退 pubDate），只有 existing 不含的全新 item 才填 now；`data/prefs/FeedCacheDataStore.kt`
- [x] 13.2 **QA**：老用户升级第二次刷新——pending 数量应与第一次持平（旧缓存回退 pubDate 不爆量），logcat `noFirstSeenAt` 计数第二次仍 >0（旧缓存项保留 0）

## 14. 调度层 — worker stale break 保留 pending + 创建排队卡（R11，release QA 回归）

- [x] 14.1 **GREEN** → **BUILD**：`runBatchWorker` 加 `staleGenerationExit` 标志，stale break 时置 true；finally 里 `terminalCompleted = hasCompletedTerminal && !staleGenerationExit`，stale 退出走 non-terminal 分支 restore pending + `resumeSchedule(WorkerRecovery, "stale-generation-restore")`；`data/llm/orchestration/AiInsightBatchScheduler.kt`
- [x] 14.2 **GREEN** → **BUILD**：`runScheduleForFeedItems` defer worker 分支——若 pending 非空且 `!hasInsightCardInCoordinator()`，`registerBatchForegroundTask(mustWaitForTriage=true)` 创建排队卡（dependencyPhase=待 AI 分流）+ `publishBatchProgress`，让用户看到排队中的速览卡；`data/llm/orchestration/AiInsightBatchScheduler.kt`
- [x] 14.3 **QA**：AI 速览跑一半刷新触发分流——worker stale break 后 pending 保留（logcat `restore unprocessed=N` + `non-terminal exit pending=N staleExit=true`），分流期间推理任务列表有速览排队卡（dependencyPhase=待 AI 分流），分流结束后速览卡移到运行中

## 15. 卡顿观察（R12，release QA 回归）

- [x] 15.1 **QA**：R10/R11 修复后再次真机验证——进入首页刷新资讯后列表应即时刷新，界面不卡顿（VectorPrecompute + saveItems IO 抢占应因 firstSeenAt 不再大范围变更而缓解）

## 自检项（memory 引用）

- **mem-022 ai-insight-debug-discipline**：实现前先拉 logcat 验证现状（已做：graphify query + explore subagent 核对）；禁止 pending/phase 补丁式双入口
- **mem-020 ai-insight-batch-merge**：不动 `mergeInsightPendingQueue` 拼接顺序，`listPendingInsightGenerationItems` 候选不被 skip 桶过滤
- **mem-021 ai-insight-worker-claim**：不动 worker claim 时序（launch 前同步置 batchJob + 原子 claim workQueue）
- **mem-023 ai-insight-batch-scheduler**：VM 不裸 merge/clear pending，`lastScheduledLinks` diff 仍走 `scheduleForFeedItems` 入口；`lastScheduledLinks` 持久化用独立 `AiInsightScheduleStateDataStore`，不塞进 scheduler 内部状态（入口层职责）
- **mem-010 llm-prompt-quality**：R5 经核实 plainBody 已纯文本，硬编码 FULL_BODY 语义正确，阈值数值不变，非"缩短正文换性能"
- **mem-025 manual-qa-ai-insight-handoff**：QA 验收须 log `claimed=true` + `生成中 n/N` 单调增
- **mem-016 manual-qa-ai-insight-partial**：QA 中途停止 + 部分成功历史卡回归
