# DONE — v14810-system-fixes（1.4.8.10 系统性修复与优化）

## 交付

- 版本：versionName `1.4.8.10` / versionCode `14810`；分支 `req/v14810-system-fixes`。
- 真机：PMA120（手机）+ OPD2515（平板）双形态 debug/release 装验；QA 四轮反馈全闭环，STOP_6 用户确认 `user-verified-ok`。
- 范围：8 bug + 9 优化 + 2 架构（含 Screen 直读 AppContainer 清偿）+ 验收期追加 1 优化（输入栏把手拖动振动 + 两层实心圆）。

## spec-reconcile

- 对齐写回 delta 3 份：`feed-cover-coordination`（禁网门控翻转须重建加载请求）、`article-content-rendering`（自动缓存触发链路健壮性）、`unified-text-field-handle`（新增 capability）。
- 触及 capability 列表：19 份 delta（5 新增 + 14 修改）；drift_items_applied=3，skipped=0。
- 归档：`openspec archive` sync-now，主 spec 写入 38 条 added；归档目录 `openspec/changes/archive/2026-09-06-v14810-system-fixes/`。
- 校验：归档前 `--strict` 通过；归档后 `--archived` 本 change valid（历史债 8 个不挡本单）。

## 记忆与知识

- `session-memory-digest.md` 四节全（归档目录内）。
- project-memory 合并 +6（mem-237~242：Coil 动态门控、HANS 防火墙、生命周期稳定态、调度锁、版本对照测量、能力关闭诚实态）；index 重建 210 条 / 11 域包。
- OKF bundle 同步（capabilities 50）；RAG 索引重建 335 chunks，stale=false。

## graphify

- Auto 档位 subagent 执行 `graphify update .` + `graphify-export-html.sh`：31773 节点 / 53500 边 / 2714 社区；graph.html 社区聚合版存在（1.7M）；日期备份目录已按铁律删除。

## Git 提交（4 笔，Conventional Commits）

| 笔 | 范围 | commit |
|---|---|---|
| A | 实现代码 + 测试 + version bump | `9438f7f2` feat: ship 1.4.8.10 system fixes and experience optimizations |
| B | README / UPGRADE | `915f9775` docs: refresh README and UPGRADE for 1.4.8.10 |
| C | openspec specs/archive/memory/OKF | `53b650e8` chore(openspec): archive v14810 and sync specs, memory, OKF |
| D | graphify-out 主产物 | `2a9c897b` chore(graphify): refresh code graph for 1.4.8.10 |

DONE 门禁：`git status --short` 无本 change 相关未提交文件（仅余 `.cursor/skills/plan-unified-audit/SOURCES.md` 时间戳再生成，与本 change 无关）；RAG status 非 stale。

## 遗留后续（不挡本单，已告知用户）

1. startupGate 首帧门与进程级生命周期钩子解耦评估（息屏会话调度器不生效）。
2. HANS 防火墙对其他 `hasValidatedInternet` 调用点的同类排查 + 写入治理文档。
3. 构建警告 1 个（M3 internal 抑制，用户已 accept-risk，mem-233）。
