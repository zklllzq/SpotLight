## 问题复盘（log 驱动）

| 轮次 | 症状 | log 根因 |
|------|------|----------|
| R1 | 运行→排队卡住 | async gap：`batchJob` 在 launch 内赋值 → merge 清空 pending |
| R2 | 永久排队 | preserve 保留 skip 幽灵 + claim 滤空 + retain |
| R3 | 排队卡片消失 | skip 误伤 newPending → merged=0 → dismiss |
| R4 | **通过** | merged=27 claimed=true → 0/27→3/27 |

## 历史记忆核对

| memory | 结论 |
|--------|------|
| mem-018 前台租约 | 已核对 · handoff 须 lease_granted 后 taskStarted |
| mem-016 部分成功取消 | 已核对 · 用户 02:08 手动停止 processed=2 正常 |

## 架构锚点

- 唯一 merge 权威：`scheduleExecutionMutex` + `mergeInsightPendingQueue`
- 禁止 VM/HomeScreen 裸写 pending / kick+resume 双入口
