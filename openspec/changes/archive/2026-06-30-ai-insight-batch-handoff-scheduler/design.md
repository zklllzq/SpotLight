## 架构

| 层 | 组件 | 职责 |
|----|------|------|
| 编排 | `AiInsightScheduleOrchestration` | Trigger 优先级、merge 纯函数 |
| 调度 | `AiInsightBatchScheduler` | pending 队列、scheduleExecutionMutex、worker |
| 决策 | `HomeForegroundPipeline.evaluateInsightSchedule` | 是否等分流、是否启 worker |
| 续跑 | `ForegroundWorkResumeProvider` | resumeSchedule 单入口 |
| 执行 | `ForegroundBatchWorkSession` + worker | 租约、batch 进度、终态 |

## 关键契约

1. **merge**：`newPending` 不过 skip 桶；skip 仅剔除分流前 `existingPending` 过期条目。
2. **claim**：schedule merge 输出 = worker 输入；launch 前 `batchJob` 已 active；claim 清空共享 pending 移入 `workQueue`。
3. **handoff**：`handoffAfterInboxTriage` → `TriageHandoff` + `runScheduleSerialized`（不 coalesce debounce）。
4. **终态**：`dismissInsightBatchNoRemainingWork` 仅 `newPending.isEmpty()`；禁止 preserve skip 幽灵。

## 验收 log 模板

handoff 后须见：`merged=N claimed=true` → `生成中 0/N` 单调递增；禁止 `dismissInsightBatchNoWork` / `retain` / `dequeue idle pending=0`。
