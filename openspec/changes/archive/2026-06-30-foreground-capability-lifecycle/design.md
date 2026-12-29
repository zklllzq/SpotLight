## 架构

| 层 | 组件 | 职责 |
|----|------|------|
| 入口 | `OnDeviceLlmDataStore.setModelChoiceForCapability` | 写入 choice + 调用 lifecycle |
| Lifecycle | `ForegroundCapabilityLifecycle` | disable/re-enable 编排 |
| Batch 终态 | `ForegroundWorkResumeRegistry` → Provider | `stopForCapabilityDisabled` / `resumeAfterCapabilityReEnabled` |
| 速览 Scheduler | `AiInsightBatchScheduler.stopForCapabilityDisabled` | `ensureWorkTerminalSnapshot` + `cancelWithProgress` |
| PerItem | `InferenceTaskCoordinator.evictPerItemTasksForDisabledCapability` | 非 batch 三卡任务驱逐 |
| 门禁 | `ForegroundTaskCapabilityGate` | 入队前拦截 disabled 能力 |

## 关键契约

1. **禁用 batch**：须 `ensureWorkTerminalSnapshot` → `cancelWithProgress` / `completeTerminal`；**禁止**协调器裸 `taskCancelled` 清运行中 batch snapshot。
2. **userStop ≠ capability disable**：用户列表取消设 `userStopRequested`；能力禁用不设，以便 re-enable 自动 schedule。
3. **re-enable 速览**：`purgeCapabilityDisabledStubs` + `markRescheduleBatchPending` + `scheduleForFeedItems`。
4. **stub 不可复用**：`STALENESS_CAPABILITY_DISABLED` 不得计入 `shouldReuseExistingInsight`。
5. **分流 disable**：运行中仅 `markForegroundTaskCancelling` + 取消原生推理；排队卡可 `taskCancelled`。

## 验收 log 模板

disable 运行中速览须见：`onCapabilityDisabled` → `stopForCapabilityDisabled` → `completeTerminal CancelledWithProgress processed>0`；**无** `evictTasksForDisabledCapability`。  
re-enable 须见：`onCapabilityReEnabled` → `resumeAfterCapabilityReEnabled` → `newPending>0` → `startBatchWorker claimed=true`（若仍有未生成条目）。
