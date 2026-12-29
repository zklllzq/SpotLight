# Spec Drift Notes

格式：`- [spec-id] 发现… / 建议…`（见 `reference/spec-reconcile.md`）

- [MODIFIED] capability/unified-list-scroll · API 定名 `ProvideUnifiedListScroll`；允许 DEBUG `UnifiedListScrollDiag` | source: Phase5/6 | ref: UnifiedListScroll.kt
- [ADDED] capability/ui-width-density-scale · sw>600 冻结 A/B 中点 ≈0.938 | source: Phase5 STOP_5 density-fold | ref: UiWidthDensityScale.kt
- [density / plan-1B] STOP_5 `density-fold-into-change`：原「明确不做 UiWidthDensity」修订为 sw>600 冻结 scale≈0.938（A/B 中点）。实现已在 `UiWidthDensityScale.kt`。
- [manual-qa] 横屏抽测标 **未测缺口**；STOP_6 `accept-partial-landscape`（mem-187）。
