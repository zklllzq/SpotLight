# STOP_2 全文 · v14803-unified-glass-sampling-rss-hdr

## 阶段

Phase 2 Critic 完成 · HARD_STOP STOP_2

## 遗留项摘要

| id | 问题 | critic 倾向 |
|----|------|-------------|
| stop2-d-1 | 改前/改后性能基线是否必采 | 建议 must-fix 或 defer 写清 |
| stop2-d-2 | 方案 B Haze 是否纳入 Session 收敛 | 需 Propose 定范围 |
| stop2-d-3 | Dead intercept 验收 dp 标准 | must-fix-before-propose |
| stop2-d-4 | RSS P2/P3 defer 本版 | 建议 defer P2/P3 |
| stop2-d-5 | Menu 显式 `MenuSampleOrigin` API | must-fix-before-propose |
| stop2-d-6 | Tag 长按菜单采样策略 | defer-to-prd |

## 记忆回归

6 项 must-fix-before-propose（mem-076/118/095/004/080/099）；其余 accept-risk / defer-to-prd。

## 产出

`critic-report.md`

## Ask 轮

每项 stop2-d-* + 最后 stop2-gate
