# STOP_3 全文 — v14905-ai-triage-merge-ignore

**写入时间**：2026-09-20  
**change**：`v14905-ai-triage-merge-ignore`  
**phase**：3  
**HARD_STOP**：STOP_3  
**规格检查**：`openspec validate --strict` 通过

## Proposal 要点

1.4.9.05：修好 PNG 底部矩形、面板/弹窗背后糊从 0 收到 0、Debug 分组调试、冷启动 AI 第一屏完整组；加上可撤销的合并/忽略（落盘+导入导出）；CLI；全仓死代码挡过关。

## Specs / Tasks

- Specs：11 份 delta（2 个新建能力 + 9 个扩展）
- Tasks：13 组（行为 1–8，verify-build 9–13）
- 只改内部、不改对外？否，会改对外表现

## surface / 视觉 / 版本

- 形态：安卓手机（STOP_1 手机 App，不重问苹果/安卓）
- 视觉预览：尚未拍板
- 版本：1.4.9.04 / 14904 → 1.4.9.05 / 14905，有存储变化

## change 路径

`openspec/changes/v14905-ai-triage-merge-ignore/`

## 待决策（本关仅未拍板项）

1. 开发前要不要先出效果图  
2. 过关：方案写好了，下一步做什么
