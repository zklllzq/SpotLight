# DONE — Phase 7 · v14805-dcs-latin-word-digit-spacing

## 查阅包 lite

spec-reconcile：3 capability（升级窗全量重写、Feed sidecar 四窗口、列表索引合并不冻表、清理连坐、进度窗 UnifiedDialog）| archive `openspec/changes/archive/2026-08-31-v14805-dcs-latin-word-digit-spacing` | memory +5 / ~3 / -0 | RAG stale=false chunks=279 | graphify update+html exit 0 | git 四类 commit

## spec-reconcile

- 对齐前后：delta 增补 `_list_titles.json` 灌表、合并不整表替换、禁止滑动冻表；升级策略改为覆盖安装窗内全量。
- capabilities：`display-copy-system`、`data-cleanup-feed-cache`、`unified-dialog-scroll-fade`
- `drift_items_applied`: 6 · `drift_items_skipped`: 0 · `delta_updated`: 1

## archive / memory / RAG / graphify

- 归档：`openspec/changes/archive/2026-08-31-v14805-dcs-latin-word-digit-spacing`
- digest：`session-memory-digest.md`（四节齐全）
- memory：+5 ~3（mem-044 / mem-126 / mem-192）；index 183 条
- OKF：memory 183 · capabilities 37 · playbooks 1 · change artifacts 4
- RAG：`stale: false` · `index_exists: true` · chunks 279
- graphify：update exit 0（27136 nodes，update 阶段跳过全量 html）；`graphify-export-html.sh` exit 0 写出聚合 `graph.html`；日期备份已删

## 交付摘要

展示规则 v2 + Feed 卡展示副本 + 固定字写死 + 清理/升级与副本同生共死。列表热路径查内存表，冷启动可用列表索引。用户否决「相同就跳过读副本」「滑动冻表」。QA 圆钮玻璃描边阴影对齐胶囊。真机 Debug `user-verified-ok`；清资讯缓存连坐符合。

## git

A 实现+测试 · B README/UPGRADE · C openspec/memory/OKF/archive · D graphify-out 主产物
