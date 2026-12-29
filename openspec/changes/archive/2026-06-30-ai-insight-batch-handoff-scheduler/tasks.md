## 1. 调度架构

- [x] 1.1 新增 `AiInsightScheduleOrchestration`（Trigger + merge 纯函数）
- [x] 1.2 新增 `AiInsightBatchScheduler`（串行 merge + worker claim）
- [x] 1.3 `ForegroundWorkResumeProvider` 续跑收敛

## 2. Handoff 与 merge

- [x] 2.1 `handoffAfterInboxTriage` + `TriageHandoff`
- [x] 2.2 merge 分层：newPending 权威、skip 仅 existing
- [x] 2.3 删除 retain 死循环；dismiss 收紧

## 3. Worker

- [x] 3.1 SupervisorJob 同步 batchJob
- [x] 3.2 原子 claim workQueue
- [x] 3.3 非终态 restore unprocessed

## 4. 测试与 QA

- [x] 4.1 `AiInsightScheduleOrchestrationTest`
- [x] 4.2 真机 log：handoff 0/27→3/27（用户 02:08 验收）
