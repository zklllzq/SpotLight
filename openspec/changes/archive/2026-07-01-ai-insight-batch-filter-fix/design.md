---
surface: no-ui
req-deliver-change: ai-insight-batch-filter-fix
version-bump-authorized: false
visual-preview-enabled: false
---

## Context

AI 速览（`ARTICLE_QUICK_READ`）批量产出 60+ 条，远超用户"24h 内值得速览"预期。根因盘点（graphify query + explore subagent 核对 8 项 plan 假设）：

- 24h 窗口用 `pubDate`（发布时间），RSSHub/聚合源常设为抓取时刻≈now，整源条目全过窗口
- 入口 `HomeScreen`/`HomeViewModel` 传全量 feed，每次刷新对全量重判
- 无未读过滤，已读文章也入选
- 失败重试无熔断，"生成失败"条目下次刷新再次入选
- 字数阈值 `shouldRunInsightLlmForArticlePagePlainBody` 永远传 `FULL_BODY`（即使实际是 RSS 回退）
- 排序 `sortFeedItemsByNewestFirst` 用 `pubDate`，与过滤口径不一致

当前架构（mem-023）：`AiInsightBatchScheduler` + `scheduleExecutionMutex` 是 pending/worker/handoff 唯一权威；`mergeInsightPendingQueue` 纯函数 merge；worker `removeFirst()` 顺序消费。本 change 不动这套调度架构，仅收紧判定链 + 切 DeepSeek Flash。

## Goals / Non-Goals

**Goals**：
- 24h 窗口改用收录时间 `firstSeenAt`，根治 RSSHub `pubDate=now` 失效
- 入口只传新增 diff，避免全量重判
- 加未读过滤 + 失败 6h 熔断，减少无效入选
- 排序口径与过滤口径统一（`firstSeenAt`），批次内推理最新→最早
- 字数阈值 inputKind 传参修正（语义修正，阈值数值不变）
- 云端推理切 DeepSeek V4 Flash 降本

**Non-Goals**：
- 不加批次上限（用户本轮明确，靠过滤收窄）
- 不动 `mergeInsightPendingQueue` 拼接顺序（mem-020，排序口径改后自动 newPending 优先）
- 不动 worker claim 时序（mem-021）
- 不动 `ForegroundTaskExecutor` 租约（mem-017/018）
- 不动端侧模型槽位（`OnDeviceLlmDataStore` 与云端模型无关）
- 不动 DeepSeek API endpoint / API key（Pro/Flash 共用）
- 不动首页列表排序口径（仍用 `pubDate`，仅速览内部排序改 `firstSeenAt`）
- 不改字数阈值数值（保持 3000/6000，STOP_2 澄清）

## Decisions

### D1: 24h 窗口口径用 `firstSeenAt`（非 `pubDate`）

**选择**：`FeedItem` 新增 `firstSeenAt: Long` 字段，由 `FeedCacheDataStore.saveItems` 在首次见到时填充；`isWithin24HoursForInsight` 优先用 `firstSeenAt`，旧缓存 `firstSeenAt=0` 回退 `pubDate`。

**为什么不用 `pubDate` + 单源单批上限**：`pubDate` 在 RSSHub 场景下本身就是失效源，加单源上限治标不治本，且无法区分"源真的高产"vs"pubDate 失准"。`firstSeenAt` 反映 LightSpot 真实见到时间，根治"反复刷新同一批重复入选"。

**为什么不用首页列表顺序代替时间窗口**：首页列表顺序是展示顺序，不是时间判定依据；时间窗口需要明确的时间戳字段。

**备选**：保留 `pubDate` + 单源单批上限——已否决（治标）。

### D2: 入口 diff 维护 `lastScheduledLinks`（非全量重判）

**选择**：`HomeViewModel` 维护 `lastScheduledLinks: LinkedHashSet<String>`（上限 500），`scheduleAiInsightForFeedItems` 内部 diff 只传新增 items；UI 层签名不变仍传 `feedState.items`。

**为什么不改 UI 层签名**：UI 层（`HomeScreen`）不应维护调度状态；ViewModel 内部 diff 语义更清晰，且未来调用方传全量时自动 diff。

**上一批未完成合并**：由 `mergeInsightPendingQueue` 现有行为保证（`eligible = (existingActionable + newActionable).distinctBy { it.link }`，`preserveWhenEligibleEmpty` 保护），无需额外改 merge。

**备选**：保留全量 + 批次上限兜底——已否决（用户拒绝上限）。

#### D2-persist: `lastScheduledLinks` 持久化到 DataStore（STOP_4 E1 must-fix）

**问题**：`HomeViewModel` 配置改变/进程恢复时 ViewModel 重建，内存 `lastScheduledLinks` 重置为空 → 下次刷新 diff 失效，全量 feed 当新增传入，出现一次 60+ 爆量（与修复前同症状）。第二次刷新起 `lastScheduledLinks` 重新填充才恢复。

**选择**：新增轻量 `AiInsightScheduleStateDataStore`（DataStore Preferences，存 `Set<String>` 快照，上限 500 与内存一致）；`HomeViewModel` 通过 `deps` 注入：
- 初始化（`init` 块或首次 `scheduleAiInsightForFeedItems` 调用前）从 DataStore 加载 `lastScheduledLinks`
- diff 后（`addAll` 之后）异步写回 DataStore（`viewModelScope.launch(IO)`）
- 上限清理逻辑与内存一致（超 500 清最早加入的 100 个），清理后同步写回

**为什么新建 DataStore 而非复用 `FeedCacheDataStore`**：`FeedCacheDataStore` 管的是 feed 内容缓存，`lastScheduledLinks` 是调度入口 diff 状态，职责分离 + mem-023（scheduler 是权威，入口 diff 状态不应塞进 scheduler 也不应混入 feed 缓存）。

**为什么不用 `AiInsightBatchScheduler` 内部状态**：mem-023 明确 scheduler 是 pending/worker/handoff 权威；`lastScheduledLinks` 是 HomeViewModel 入口去重，属入口层职责，塞进 scheduler 越界。

**备选**：accept-concern（接受 VM 重建后一次爆量）——已否决（用户选 must-fix）。

### D3: 未读过滤批量预加载（非逐条 IO）

**选择**：`listPendingInsightGenerationItems` 入口先 `readLinksDataStore.getReadLinks().toSet()` 一次性加载，循环内 O(1) 查询。

**为什么不逐条查**：60+ 条逐条 IO 放大，且 `ReadLinksDataStore` 已有批量 API。

**为什么不用 flow 订阅**：判定是同步快照，flow 订阅引入异步复杂度无收益。

### D4: 失败熔断 6h ≥2 次（非永久拉黑）

**选择**：`InsightStatusMeta` 新增 `recentFailureCount`/`lastFailureAt`；`shouldReuseExistingInsight` 对"生成失败"状态加熔断——失败 ≥2 次 且 距 `lastFailureAt` < 6h 时返回 true（视作"已有可用 insight"跳过入选），6h 后放回候选重试。

**为什么 6h 不是永久**：永久拉黑会丢失"临时性失败"（网络抖动、模型偶发错误）的重试机会；6h 兼顾"避免反复失败浪费配额"与"给临时性失败恢复机会"。

**为什么 ≥2 次不是 ≥1 次**：≥1 次过于激进，单次偶发失败就被熔断；≥2 次容忍单次抖动。

**为什么复用 `shouldReuseExistingInsight` 返回 true 而非新加 skip 机制**：现有架构里"返回 true = 不入选"是既定语义，新增 skip 机制会触及 mem-020 skip 桶逻辑，违反禁区。

### D5: 排序口径统一用 `firstSeenAt`（非 `pubDate`）

**选择**：`sortFeedItemsByNewestFirst` 改用 `firstSeenAt`（回退 `pubDate`），与 D1 过滤口径一致。

**为什么不保留 `pubDate` 排序**：过滤用 `firstSeenAt`、排序用 `pubDate` 会导致口径错位——RSSHub 多条 `pubDate=now` 时排序退化为 link 字符串排，与首页列表顺序脱节。

**为什么不用首页列表顺序**：merge 时拿不到首页完整列表顺序（只有 existingPending + newPending 两个子集）；`firstSeenAt` 写入顺序 ≈ 首页列表顺序（`saveItems` 按 feed 顺序写入）。

### D6: 字数阈值 inputKind 传参修正（阈值数值不变）

**选择**：`shouldRunInsightLlmForArticlePagePlainBody` 增加 `inputKind` 参数替代硬编码 `FULL_BODY`；`inputCharThresholdForInsight` 保持现状（FULL_BODY 与 RSS 共用 3000/6000）。

**为什么阈值数值不变**：STOP_2 用户澄清——R5 仅修正 inputKind 传参语义，不动阈值数值。当前 `inputKind` 仅影响语言检测口径，阈值按语言分不按 inputKind 分，故本改动**实际无行为变化**，仅为未来可能的 inputKind 区分阈值留接口。

**为什么不新增 RSS_BODY 更高阈值**：用户明确拒绝（STOP_2），担心误杀把完整正文放 `description` 的源。

### D7: DeepSeek V4 Pro → V4 Flash

**选择**：`DeepSeekModel.kt` `ARTICLE_QUICK_READ to V4_FLASH`（1 行）+ `SummaryService.generateArticleInsightJson` 默认值同步 `V4_FLASH`（1 行）。

**为什么 Flash 够用**：Flash 已用于 AI 分流环节（ai分流整体交付 plan），质量已验证；速览任务结构与分流同源。

**为什么不动 endpoint/key**：Pro/Flash 共用 `https://api.deepseek.com/` + 同一 API key，仅 `ChatRequest.model` 字段区分。

### D8: 字数计算排除裸 URL 文本（STOP_3 revise 补充）

**问题**：`rssPlainTextForInsightThreshold`（[ArticleInsightRssPlainTextLength.kt:11-33](app/src/main/java/com/xmankevin/lightspot/data/insight/ArticleInsightRssPlainTextLength.kt)）去除 HTML 标签后，**裸 URL 文本**（作为文本节点出现的 `https://...`）会保留；FULL_BODY 路径 `toPlainText` → `Jsoup.text()` 同样提取裸 URL 文本。RSS description 常含图片/视频裸 URL（如 `<p>https://img.example.com/long.jpg</p>` 或 `<a href="url">url</a>`），这些不是用户可见的有意义文字，却被算进字数阈值，导致短正文因 URL 拉长而误过阈值。

**选择**：新增 `stripBareUrlsForInsightThreshold(s: String): String` 函数，用正则去裸 URL 文本；在两处应用：
1. `rssPlainTextForInsightThreshold`：去 HTML 标签后、`\\s+` 合并前去裸 URL（覆盖 RSS 直接路径 + `effectiveContentLengthForThreshold` + `plainTextForInsightLanguageDetection` 语言判定口径）
2. `shouldRunInsightLlmForArticlePagePlainBody`：判定长度前去裸 URL（覆盖 FULL_BODY blocks 路径，因为 `toPlainText` 不经过 `rssPlainTextForInsightThreshold`）

**正则**：`Regex("https?://[\\w\\-.?#&=/+%;,~:!@*\\[\\]()]+", RegexOption.IGNORE_CASE)`——匹配 `http(s)://` 开头的非空白序列。

**为什么不在 `toPlainText` 内部去**：`toPlainText` 是共用函数（翻译也用），改它会影响翻译输入；字数判定是速览专属口径，应在速览判定层处理。

**为什么不在 `resolveArticlePagePlainBodyForInsightThreshold` 末尾统一去**：该函数返回 plainBody 给 `shouldRunInsightLlmForArticlePagePlainBody` 判定，但语言判定 `isEnglishDominantForInsightThreshold` 走 `plainTextForInsightLanguageDetection` → `rssPlainTextForInsightThreshold` 直接路径，不经过 `resolveArticlePagePlainBodyForInsightThreshold`。为口径统一，两处都去。

**为什么不保留 anchor text 是 URL 的链接文本**：URL 不是"用户可见的有意义文字"，速览字数阈值旨在衡量"正文可读内容量"，URL 不算可读内容。

**备选**：用 Jsoup `select("a[href]")` 去除 anchor text 是 URL 的链接——已否决（RSS 回退路径不用 Jsoup，用正则更统一）。

### D9: merge 对 carried-over pending 重新过 24h 窗口（STOP_5 后用户补充）

**问题**：`mergeInsightPendingQueue`（`AiInsightScheduleOrchestration.kt`）对 `existingPending`（worker 非终态退出 restore 的上一批未完成项）只剔 skip/processed，**不重新过 24h 窗口**。用户场景：AI 分流中断正在运行的速览批次 → 上一批未完成项 restore 到 pendingQueue → 分流结束后新批次 merge → existing 项若已超 24h 仍入选，违反"24h 内值得速览"语义。

**选择**：`mergeInsightPendingQueue` 加可选参数 `withinTimeWindow: ((FeedItem) -> Boolean)? = null`：
- 对 `eligible`（existingActionable + newActionable 去重后）在排序前过 24h filter
- `preserveWhenEligibleEmpty` 分支的 `existingActionable` 也过 24h filter
- 默认 null → 不影响现有调用与单测（向后兼容）

`ArticleInsightRepository.isWithin24HoursForInsight` 从 `private` 改 `internal`，供 scheduler 构造 lambda。`AiInsightBatchScheduler.runScheduleForFeedItems` 调 merge 时传 `withinTimeWindow = { articleInsightRepository.isWithin24HoursForInsight(it, System.currentTimeMillis()) }`。

**为什么在 merge 内加过滤而非 scheduler 调 merge 后过滤**：merge 内过滤是纯函数行为，可单测；scheduler 调 merge 后过滤会绕过 `preserveWhenEligibleEmpty` 分支的保护逻辑（该分支也需过 24h）。在 merge 内统一处理两分支更一致。

**mem-020 合规**：R9 **不改拼接顺序**（existingActionable + newActionable 顺序保留），只加 24h 过滤。mem-020 "候选不被 skip 桶过滤"指 newPending 不被 triage skip 二次过滤——R9 过的是 24h 时间窗口（与 `listPendingInsightGenerationItems` 同口径），不是 skip 桶，不违反。

**为什么 newPending 也要过 24h（虽已在 listPending 过过）**：幂等无害；merge 时不假设 newPending 已过 24h（未来可能有其他调用方传未过 24h 的 newPending），统一在 merge 出口保证 24h 不变量。

**备选**：scheduler 调 merge 后对 pendingQueue 过 24h——已否决（绕过 preserve 分支 + 非纯函数）。

## Risks / Trade-offs

- **[风险] 老用户升级首次刷新仍 60+**：旧缓存 `firstSeenAt=0` 回退 `pubDate`，RSSHub 源仍全过窗口，直到第二次刷新 `firstSeenAt` 才生效。→ **缓解**：升级过渡期是预期行为，用户刷新第二次后即正常；logcat 日志补充 `firstSeenAt=0 fallback` 计数便于观察。
- **[风险] `firstSeenAt` 备份/恢复路径丢失**：用户配置导入/导出若不保留 `firstSeenAt`，恢复后所有 item `firstSeenAt=0` 回退 `pubDate`。→ **缓解**：`FeedItem` 序列化含 `@SerializedName("first_seen_at")`，随 `FeedCacheDataStore` 持久化；配置导入/导出路径（`config-import-export` capability）需在 tasks 里验证。
- **[风险] 失败熔断 6h 太长用户等待**：用户可能期望失败后立即重试。→ **缓解**：6h 后自动放回候选；用户手动刷新文章页可触发单篇 `ensureFromFeedItem`（非批量路径）不受熔断影响。
- **[风险] DeepSeek Flash 速览质量不如 Pro**：速览任务质量要求可能高于分流。→ **缓解**：Flash 已用于分流验证；Phase 6 QA 对比 Pro/Flash 输出质量；如有问题可回退（1 行改回）。
- **[权衡] 无批次上限 + 高订阅量**：用户订阅 100+ 源且 24h 内真有 30+ 长文时，收窄后仍无上限保护。→ **接受**（用户 STOP_2 accept-risk）；worker 长时运行由 `ForegroundTaskExecutor` 租约保护，Flash 成本低。

## Migration Plan

1. **字段新增**：`FeedItem.firstSeenAt` 默认 0L，旧缓存反序列化兼容；`InsightStatusMeta.recentFailureCount`/`lastFailureAt` 默认 0，旧序列化兼容
2. **首次启动填充**：`FeedCacheDataStore.saveItems` 首次见到时写入 `firstSeenAt=now`；旧缓存 `firstSeenAt=0` 在 `isWithin24HoursForInsight` 回退 `pubDate`，在 `sortFeedItemsByNewestFirst` 回退 `pubDate`
3. **第二次刷新生效**：老用户升级后第二次刷新起 `firstSeenAt` 固定，24h 窗口与排序口径切换生效
4. **回滚策略**：若 `firstSeenAt` 字段引入回归，可临时将 `isWithin24HoursForInsight` 与 `sortFeedItemsByNewestFirst` 强制回退 `pubDate`（一行改）；`DeepSeekModel` 切回 `V4_PRO`（一行改）

## Open Questions

无（STOP_1/STOP_2 已确认所有决策）。
