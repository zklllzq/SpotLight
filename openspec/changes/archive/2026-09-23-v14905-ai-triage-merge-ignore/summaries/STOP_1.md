# STOP_1 全文 — v14905-ai-triage-merge-ignore

**写入时间**：2026-09-20  
**change**：`v14905-ai-triage-merge-ignore`  
**phase**：1  
**HARD_STOP**：STOP_1  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。本关未 Ask、未改业务代码。

## 阶段摘要

探索路径 `explore-then-analyst`。graph 已在。investigator：大仓 + graphify 未收敛到 ≤3 模块，用 explain + 主线程定位。版本目标 1.4.9.05 / 14905。架构约束已对照。方案草稿不写。

## graphify

- PNG 中文 query 未收敛；`explain ArticleBodyImage` 10 度。
- 遮罩 query 333 节点过宽；`explain UnifiedOverlayBackdrop` 11 度：8 档量化糊 + 隐藏即清零，暗色走慢启动曲线。
- 分流中文 query 偏文档；`explain InboxTriageHeapCoordinator` 24 度：异常组前置、别名并组、冷启动 sidecar。
- bootstrap：exists，未跑 update。

## 核心问题 / 约束 / 风险

**问题**：同一版本要修 PNG 矩形、面板/弹窗糊跳变、Debug 与现网组交互不一致、冷启动只见异常组；并加上可撤销的合并/忽略规则、CLI、350ms 首帧且不额外延后关联任务、清错误/未调用代码。

**约束**：方案 C 玻璃不降；组标签扩 Unified 双按钮不改冻结 dp；规则落在现有分流店；Screen 只订 VM；CLI 双链；HomeScreen/UnifiedPanel 已顶 FileSizeBudget。

**风险**：修糊误关玻璃；用户合并与自动别名打架；首屏 peek 切掉普通组；全仓删死代码误伤；为 350ms 再推迟分流。

## 建议 change / surface

- change 名已定：`v14905-ai-triage-merge-ignore`
- 产品形态建议：手机 App

## 未决问题（当前生效）

1. 旧 PNG 图：运行时兼容重解，还是升级时清图片缓存？
2. 死代码：只清这次碰到的面，还是全仓扫？
3. 冷启动：350ms 只约束首帧、约 8 秒窗仍只挡整表替换——是否按此理解？

## 拟写入的文件路径

不写方案文件。

## 产出路径

- `openspec/changes/v14905-ai-triage-merge-ignore/explore-notes.md`
- `openspec/changes/v14905-ai-triage-merge-ignore/summaries/STOP_1.md`
- `openspec/changes/v14905-ai-triage-merge-ignore/.req-deliver-state.json`

## 待决策（Ask 轮 B 顺序，本关未问）

1. `stop1-d-png-old-data`
2. `stop1-d-dead-code-scope`
3. `stop1-d-cold-start-window`
4. `stop1-surface`
5. `stop1-capture`（探索笔记已列「不写方案文件」；仍须问）
6. `stop1-gate`
