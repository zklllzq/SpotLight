# STOP_5 — Apply 摘要（2026-08-26）

## 阶段状态

- phase: **5**
- change: `v14802-unified-list-scroll-arch`
- last_hard_stop: `STOP_5_PENDING_QA`
- state: `openspec/changes/v14802-unified-list-scroll-arch/.req-deliver-state.json`
- locked: API=`ProvideUnifiedListScroll`；WIP=`list-only`；density=**exclude-from-this-change**；toolbar 死写读已删

## 进度

| 项 | 状态 |
|----|------|
| Tasks 1–8 | 全部 `[x]` |
| Task 9.1 installDebug | 已完成（多次真机装包） |
| Task 9.2 manual-qa 勾验 | **未勾**（表内多为「待测」；用户已滑测 + 实时 log 佐证入口） |
| Task 9.3 版本报告 | 已完成（`1.4.8.02-debug`） |
| Task 9.4 | 依赖 9.2 |

## 证据摘要（落盘）

- **RED→GREEN**：`UnifiedListScrollArchGuardTest`、`V14802VersionPinGuardTest`、ANR 四件套、`UnifiedDialogWidthRegressionTest`、相关 Home/Podcast/overlay 守卫曾绿
- **BUILD / 装包**：`assembleDebug` / `installDebug` → `com.xmankevin.lightspot.debug`；近期 `versionName=1.4.8.02-debug`
- **诊断 log**（实时采）：`~/Desktop/adb-logs/v14802-unified-diag-live-20260826-153712.log`
  - `UnifiedListScrollDiag` **502** 条；surface 覆盖 news / podcast / settings_main / settings_sub_lazy / settings_sub_column
  - jankFrame：news max 191ms；系统 Skipped 37 frames 1 次（回资讯 attach）；Davey 0
- **memory 核对（本轮）**：mem-169（refcount）/ mem-184（QA 合同按 STOP_1 收窄）/ mem-187（禁止未测行勾 PASS）/ mem-076 等由 alwaysApply 规则覆盖

## 实现要点（list-only）

- `ProvideUnifiedListScroll`（Lazy + ScrollState 桥；可选卡池）
- 资讯/播客薄封装；设置主列表 / Lazy 子页 / 非 Lazy 子页桥
- 移除 `toolbarVisibleState` 死写读；保留底栏 scroll 显隐
- DEBUG：`UnifiedListScrollDiag`（listScroll/columnScroll 升 Log.i）

## 范围外旁路（须决策）

会话后段用户授权大屏密度试档并锁定 **A/B 中点 ≈0.938（sw>600）**，已改 `UiWidthDensityScale` 并装包。  
这与 state `locked.density = exclude-from-this-change` / plan **1B 不动密度** / WIP `list-only` **冲突**，**未**纳入本 change 白名单。

## manual-qa

- 文件：`manual-qa.md` — 验收行仍标「待测」；log 节已记实时采通过
- 密度行原文写「屏幕密度无感变」——与后段密度试档冲突，勾验时须按决策改表述或拆出

## 待决策（Ask 轮）

1. **stop5-d-manual-qa**：是否将用户已测路径视为 9.2 通过（须按 mem-187：未测项不得勾 PASS，未测须标缺口）
2. **stop5-d-density-side**：密度中点改动如何处理（留仓外旁路 / 另开 change / 本轮修订纳入本 change）
3. **stop5-gate**：`next-deliver-qa` | `more-tasks` | `abort`
