# STOP_1 全文 · v14803-unified-glass-sampling-rss-hdr

## 阶段

Phase 1 Explore 完成 · HARD_STOP STOP_1

## 一句话

统一玻璃采样：从「Scaffold 全页源 + 每页双 Backdrop + MenuSample 专用链」收敛为 `GlassSampleSession` 生产化 + 顶栏 Scaffold 浮动 portal；局部播客/标签改 tint-only；RSS 新建 P0 URL 策略。

## 核心问题 / 约束 / 风险

- **问题**：每页 2× layerBackdrop 重复录制 → 滑动掉帧；Session 未接生产。
- **约束**：mem-076/118/099/095 — 禁降视觉、禁乱改 Gate、禁 Dialog 自采。
- **风险**：顶栏挪出 Scaffold 横屏回归；Menu 分流误判；RSS URL 改写破图。

## graphify

- bootstrap: exists（跳过）
- query: AdaptiveScaffold/UnifiedTopBar/LayerBackdrop · 320 nodes

## investigator

skipped — Read/Grep 直查已收敛

## surface

android-native（mobile-native）

## 产出

| 文件 | 说明 |
|------|------|
| `explore-notes.md` | 架构/Gap/触点/记忆核对/分析师报告 |
| `.req-deliver-state.json` | phase=1, STOP_1 |
| branch | `feature/v14803-unified-glass-sampling-rss-hdr` |

## 未决问题（Ask 轮）

1. Panel/Dialog 内 overlay chrome 是否允许 glass-on-glass 独立源？
2. 筛选行 Menu 是否算顶栏单独采样？
3. RSS P1 块扩展 vs Sidecar？

## 待决策 Ask

- `stop1-surface`（若需改）
- `stop1-d-*` 对上述未决项
- `stop1-gate` 最后：next-critic / revise-explore / rerun-explore / abort
