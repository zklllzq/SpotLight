# STOP_2 — 需求挑战（全文）

- change: `v14801-android-17-targetsdk`
- phase: 2
- 时间: 2026-08-26

## STOP_1 决策已落盘

| id | 值 |
|----|-----|
| stop1-d-1 | `feature/v14801-android-17-targetsdk` |
| stop1-d-2 | add V14801 + keep V14720 |
| stop1-d-3 | Desktop recreateOnConfigChanges 真机后再定 |
| stop1-gate | next-critic |
| dev-branch | Phase 5 前 checkout 新分支，不在 main 开发 |

## critic 摘要

**遗留 5 项**（见 `critic-report.md` 待解决清单 stop2-d-1…5）：

1. MemoryLimiter 真机压测标准  
2. JobScheduler 与协程 worker 单轨/双轨  
3. network_security_config 首版是否 preemptive  
4. xHE-AAC 听感真机抽检  
5. 开发分支门禁（用户已明示）

**记忆回归**：mem-076 / mem-004 / mem-098 → must-fix-before-propose；mem-141 → defer-to-prd。

## 产出路径

| 文件 | 路径 |
|------|------|
| critic-report | `openspec/changes/v14801-android-17-targetsdk/critic-report.md` |
| state | `openspec/changes/v14801-android-17-targetsdk/.req-deliver-state.json` |

## 待决策项（Ask 轮）

| id | 议题 |
|----|------|
| stop2-d-1 | MemoryLimiter 压测标准 |
| stop2-d-2 | JobScheduler 架构 |
| stop2-d-3 | network_security_config 时机 |
| stop2-d-4 | xHE-AAC 听感抽检 |
| stop2-d-5 | 开发分支（已选分支名，确认门禁） |
| stop2-gate | 过关 → next-propose |
