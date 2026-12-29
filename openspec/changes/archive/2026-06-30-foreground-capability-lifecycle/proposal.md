## Why

AI 能力设为「不运行」或 toggle 回启用时，batch 前台任务经 `evictTasksForDisabledCapability` 裸 `taskCancelled` 清 snapshot，导致运行中 AI 速览无部分历史、re-enable 后 stub 计入 reusable 而 `pending=0` 不入队。

## What Changes

- 新增 `ForegroundCapabilityLifecycle`：能力 disable/re-enable 唯一入口（`OnDeviceLlmDataStore.setModelChoiceForCapability`）。
- Batch 三卡经 `ForegroundWorkResumeProvider.stopForCapabilityDisabled` / `resumeAfterCapabilityReEnabled`（`cancelWithProgress` + 部分历史，**禁止**裸 evict）。
- PerItem 任务经 `evictPerItemTasksForDisabledCapability`；入队门禁 `ForegroundTaskCapabilityGate`。
- AI 速览：`stopForCapabilityDisabled` 不设 `userStopRequested`；re-enable 清 `STALENESS_CAPABILITY_DISABLED` stub + `markRescheduleBatchPending`。
- 单测：`ForegroundCapabilityLifecycleTest`；Release toggle 脚本验收。
- **不修改版本字段**。

## Capabilities

### Modified Capabilities

- `ai-task-orchestration`: 能力开关 lifecycle、batch 禁用终态、re-enable 续跑。

## Impact

- `ForegroundCapabilityLifecycle.kt`, `ForegroundTaskCapabilityGate.kt`, `ForegroundWorkResumeProvider.kt`, `ForegroundWorkResumeProviders.kt`
- `AiInsightBatchScheduler.kt`, `InferenceTaskCoordinator.kt`, `OnDeviceLlmDataStore.kt`, `ArticleInsightRepository.kt`
- `ForegroundWorkLifecycle.kt`, `HomeViewModel.kt`, `LlmTaskRouter.kt`
