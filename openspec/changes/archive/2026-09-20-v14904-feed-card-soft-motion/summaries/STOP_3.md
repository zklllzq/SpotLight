# STOP_3 全文 — v14904-feed-card-soft-motion

**写入时间**：2026-09-19  
**phase**：3  
**change**：v14904-feed-card-soft-motion  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。

## 方案要点

资讯卡列表改成柔和档：入场 450ms 淡入+短位移，退场 300ms 淡出并缩到 0.94，位移继续回弹。新卡最多 8 张错开，其余一起到。搜索改字用最新编号打断。冷启动第一次无入场。首页和搜索仍是同一列；已经向下滚过再进搜索继续瞬间到位。AI 全量结果和专题「查看更多」补同一档进出，回顶顿挫不在本版。关玻璃/关回弹/改标签边距算失败。版本 1.4.9.04，无存储变化。

## Specs / Tasks

- Specs：4 个 delta（新 `home-feed-list-motion`；改 `home-ai-feed-topic-clusters`、`ai-search-semantic`、`version-aware-data-migration`）。需求 9 条。
- Tasks：7 组、18 条勾选。行为任务先改动效再接线；版本与说明最后写。

## 规格检查

`openspec validate --strict`：**通过**。

## 对外行为

会改用户看得见的列表进出，已写规格（步骤 2.5 未提前问范围，本关须拍板）。

## 形态 / 预览

- 现网 state：`mobile-native`（探索写「手机 App」）。本关须映射成安卓或苹果。
- 视觉预览：未拍板。画布已是规格；建议不出新效果图。screen 数：0（未启用）。

## 版本变更

| 项 | 值 |
|----|----|
| 从 | 1.4.9.03 / 14903 |
| 到 | 1.4.9.04 / 14904 |
| 存储 | 无存储变化 |
| 时机 | 动效进包后再写 gradle / UPGRADE / README |

## 已写入方案的 STOP_2 规则

1. 搜索连续改字：最新编号打断，不排队。  
2. 冷启动列表第一次出来：无入场。  
3. 超过 8 张新卡：前 8 错开，其余一起到，算做成。  
4. 专题查看更多：同一档进出；回顶顿挫不在本版。  
5. 变卡了去关玻璃/关回弹/改边距：本版失败。

## 产出路径

- `openspec/changes/v14904-feed-card-soft-motion/proposal.md`
- `openspec/changes/v14904-feed-card-soft-motion/design.md`
- `openspec/changes/v14904-feed-card-soft-motion/tasks.md`
- `openspec/changes/v14904-feed-card-soft-motion/specs/home-feed-list-motion/spec.md`
- `openspec/changes/v14904-feed-card-soft-motion/specs/home-ai-feed-topic-clusters/spec.md`
- `openspec/changes/v14904-feed-card-soft-motion/specs/ai-search-semantic/spec.md`
- `openspec/changes/v14904-feed-card-soft-motion/specs/version-aware-data-migration/spec.md`

## 本关未做

未改应用代码；未 bump 版本；未进方案审查。
