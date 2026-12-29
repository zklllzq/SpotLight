# STOP_5 全文 — v14810-system-fixes

## 进度

tasks.md 11 组 33 条全部完成（9.4/9.6 经实现时核实转为验证性任务，spec-drift-notes 已记录理由）。

## 测试

- 全量单测 `testReleaseUnitTest`：**3495 tests 全绿**。
- 规则强制守卫套件（ANR/玻璃/弹窗宽度/Tag 形变/设置卡行/Screen 边界 ×3）`--rerun-tasks` 全绿。
- 本 change 新增 17 个契约测试类全绿。

## 双构建门禁

| 构建 | 错误 | 警告 |
|---|---|---|
| assembleDebug | 0 | 1（见缓清项） |
| assembleRelease | 0 | 1（同一条） |

缓清风险项（1 条）：`UnifiedPanel.kt:225` 对 m3 internal `showMotionSpec/hideMotionSpec` 的 INVISIBLE_REFERENCE 抑制，Kotlin 编译器对该抑制本身出元警告。删除抑制 → 立即编译错误（m3 1.4.0 仍 internal）；唯一替代是反射 hack（更脆）。属「修有额外风险」→ `stop5-d-build-risk-panel-suppress`。

## manual-qa

未开始（Phase 6）。

## 证据

`summaries/phase5-evidence.md`（每组 RED/GREEN/BUILD 三行）。
