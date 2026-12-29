# STOP_3 — 立项（全文）

- change: `v14801-android-17-targetsdk`
- phase: 3
- surface: `android-native`
- branch: `feature/v14801-android-17-targetsdk`（Phase 5 checkout 门禁）
- version: `1.4.8.01` / `14801` / targetSdk `37`

## STOP_2 决策落盘

| id | 值 |
|----|-----|
| stop2-d-1 | must-fix-before-propose → MemoryLimiter D7 压测标准已写入 design |
| stop2-d-2 | defer-to-prd → 首版不接 JobScheduler |
| stop2-d-3 | preemptive-create → network_security_config |
| stop2-d-4 | accept-risk → 无听感 A/B manual-qa |
| stop2-d-5 | phase5-checkout-gate |
| stop2-gate | next-propose |

## Proposal 要点

targetSdk 37 + 1.4.8.01；平台兼容（NPU/network/视频/大屏）；PreVec Alarm；xHE-AAC@128k；古典 v3 签名；JobScheduler 遗留 PRD。

## Specs / Tasks

| 类型 | 数量 |
|------|------|
| 新 capability | 2（android-17-platform-compat, podcast-audio-encoding） |
| 改 capability | 2（android-build-toolchain, pre-vectorization-runtime） |
| Task 组 | 9（含分支门禁 + 文档 + manual-qa） |

## 视觉预览

`enabled: false`（无 UI 变更）

## 产出路径

| 文件 |
|------|
| `proposal.md` |
| `design.md` |
| `tasks.md` |
| `specs/android-17-platform-compat/spec.md` |
| `specs/podcast-audio-encoding/spec.md` |
| `specs/android-build-toolchain/spec.md` |
| `specs/pre-vectorization-runtime/spec.md` |
| `manual-qa.md` |

## 待决策项（Ask 轮）

| id | 说明 |
|----|------|
| stop3-gate | 过关 → next-audit |
