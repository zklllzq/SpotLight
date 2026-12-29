# STOP_1 全文 — v14903-architecture-overhaul

**写入时间**：2026-09-15  
**phase**：1  
**HARD_STOP**：STOP_1  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。

## 一句话

对照已有架构收口 plan/canvas 核对过现网：五个万能类行数未变、导航/面板所有者未落地、阶段 0 六个红测还在；范围不另起，下一步按 plan 从阶段 0 守卫开始落地（实现发生在后续过关之后）。

## 核心问题 / 约束 / 风险

- 问题：无构造注入 → 万能类过大 → 改一处牵三处。
- 硬约束：横竖屏用户表现不变；视觉/动效/边距不降；不上 Hilt/Koin；不引入 UseCase。
- 风险：阶段 1 合设置树与 mem-109 字面冲突 → 已选修订 spec + 表现不变，用旋转场景包验收。
- 版本：1.4.9.02 → 1.4.9.03（已授权，未改 gradle）。

## graphify

已有 `graphify-out/graph.json`。Router 查询 26 节点（Runner 工厂仍在）；导航/面板查询宽（HomeViewModel / MainActivity / GlobalPanelController 同图）。`graphify_bootstrap: exists`。

## investigator

skipped：用户指定 plan/canvas 为唯一范围。主线程核对行数与红测路径。

## 建议 change / 形态

`v14903-architecture-overhaul`；现网手机 App。

## 未决问题（当前生效）

无范围类未决。Ask 轮仅剩流程过关（及若流程仍要求的产品形态确认：现网即为手机 App）。

## 拟写入的文件路径

不写方案文件。权威：`.cursor/plans/lightspot-architecture-overhaul.plan.md`。

## 产出路径

- `openspec/changes/v14903-architecture-overhaul/explore-notes.md`
- `openspec/changes/v14903-architecture-overhaul/.req-deliver-state.json`
- `openspec/changes/v14903-architecture-overhaul/summaries/STOP_1.md`
- 分支：`req/v14903-architecture-overhaul`

## 已确认（INIT）

项目光点；改动名 1.4.9.03 架构收口；拉新分支；先看现有方案；开始摸需求。

## 待决策（Ask 轮 B，本关未问）

1. `stop1-surface` — 这次主要做什么形态的产品？（现网就是手机 App）
2. `stop1-gate` — 过关：探索够了，下一步做什么？
