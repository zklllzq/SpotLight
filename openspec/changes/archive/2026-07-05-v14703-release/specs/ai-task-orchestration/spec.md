## ADDED Requirements

### Requirement: AI 分流结束后速览不补批次

AI 分流结束后 AI 速览 SHALL 经 `handoffAfterInboxTriage` 一次合并 pending 跑完，不得出现「结束后过段时间又补一个批次」。`HomeViewModel` handoff 顺序（`syncSkipLinksFromBuckets` + 更新 `lastAutoBumpKey` + `taskCompleted` + `handoffAfterInboxTriage`）SHALL 抽成不可重排序单一函数。`mergeInsightPendingQueue` SHALL 用最新 skip 集合，merged=0 空窗时显式结束当前批次。worker 结束 SHALL 严格判定 `completed == frozenTotal && pendingQueue.empty`，否则记录未完成原因。

#### Scenario: 分流结束后一次合并 pending 跑完

- **WHEN** AI 分流结束触发 `handoffAfterInboxTriage`
- **THEN** 速览一次合并 pending 跑完，结束后不再补批次

### Requirement: AI 速览严守 merge/worker 陷阱约束

系统 SHALL 严守：①（mem-020）skip 桶仅 prune existingPending，`listPendingInsightGenerationItems` 候选不得被 skip 过滤 ②（mem-021）worker 须 launch 前同步置 batchJob 并原子 claim workQueue，禁止 launch 体内才赋值 ③（mem-024）merge preserve 禁 skip/processed 幽灵，queueEmpty 禁 retain，dismiss 仅当 newPending 为空。重过滤与 I/O SHALL `withContext(Dispatchers.IO)`（mem-036）。

#### Scenario: worker 原子 claim workQueue

- **WHEN** worker 启动
- **THEN** worker 在 launch 前同步置 batchJob 并原子 claim workQueue，不出现 merge 清空 pending

### Requirement: bump 抑制改 idle detection

bump 代际抑制 SHALL 改用 idle detection：分流空闲 + N 秒（建议 3-5s）内无新文章才放行速览，替代固定 5s 窗口，避免速览饥饿。

#### Scenario: 分流空闲且无新文章放行速览

- **WHEN** 分流已结束且 N 秒内无新文章到来
- **THEN** 系统放行速览，不因固定窗口过期再次触发分流

#### Scenario: 新文章持续到来不饿死速览

- **WHEN** 分流结束后持续有新文章到来
- **THEN** 系统按 idle detection 等待真正空闲才放行速览，速览不被无限饿死（N 秒无新文章即放行）
