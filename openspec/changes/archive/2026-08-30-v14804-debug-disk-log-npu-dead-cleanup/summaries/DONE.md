# DONE — Phase 7 · v14804-debug-disk-log-npu-dead-cleanup

## 查阅包 lite

spec-reconcile：6 capability（toast/Autotest 0-1-2/CMake 不再 pack/keep-all vocab/wipe+空壳/页内胶囊 SkipNested/CPU icon/CardRow）| archive `openspec/changes/archive/2026-08-30-v14804-debug-disk-log-npu-dead-cleanup` | memory +8 / ~2 / -0 | RAG stale=false chunks=270 | graphify update+html exit 0 | git 四类 commit 后应干净

## spec-reconcile

- 对齐前后：delta 增补 Autotest 三档、CMake 不 pack、warmup wipe、keep-all 覆盖「设置页禁 NPU 文案」；新建 favorite / glass / inference-task / ui-component-layering delta。
- capabilities：`debug-session-disk-log`（新建主 spec）、`on-device-mnn-inference`、`favorite-summary-quality`、`glass-sample-unified-page-source`、`inference-task-list-ui`、`ui-component-layering`
- `drift_items_applied`: 10 · `drift_items_skipped`: 0 · `delta_updated`: 5

## archive / memory / RAG / graphify

- 归档：`openspec/changes/archive/2026-08-30-v14804-debug-disk-log-npu-dead-cleanup`
- digest：`session-memory-digest.md`（四节齐全）
- memory：+8 ~2（mem-135/142 补源）；index 178 条
- OKF：memory 178 · capabilities 37 · playbooks 1 · change artifacts 4
- RAG：`stale: false` · `index_exists: true` · chunks 270
- graphify：update exit 0（26636 nodes，update 阶段跳过全量 html）；`graphify-export-html.sh` exit 0 写出聚合 `graph.html`；日期备份已删

## 交付摘要

Debug 冷启动私有会话仓 + 本进程泵 + SHA 对上才清的 zip（短 toast）。Release 无仓无调试卡。NPU 死路径拆除（不关 `MNN_QNN`）。同会话：wipe 计数归零、空壳再生成、页内胶囊 SkipNested、CPU `DeveloperBoard`。真机 Debug+Release 用户 `user-verified-ok`。

## git

A 实现+测试 · B README/UPGRADE · C openspec/memory/OKF/archive · D graphify-out 主产物
