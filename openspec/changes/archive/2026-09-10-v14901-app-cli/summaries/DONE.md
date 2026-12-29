# DONE — v14901-app-cli（1.4.9.01 应用命令行化）

## 交付

- 版本：versionName `1.4.9.01` / versionCode `14901`；分支 `req/v14901-app-cli`。
- 真机：OPD2515 平板横屏 debug；用户声明阶段 5 已验收，STOP_6 选可以收尾。
- 范围：拆旧 autotest；调试包 `lsctl` 发令；观察四件套；大屏 leftover；弹窗挡开文失败；连发 `serial --run`。

## spec-reconcile

- 对齐写回 3 份 delta：`app-cli-observe`（分面 leftover）、`app-cli-command-catalog`（弹窗挡开文、横竖同号、serial --run）、`app-cli-product-sync`（总结 HTML 大白话）。
- drift_items_applied=5，skipped=0。
- 归档：`openspec archive` sync-now，主 spec 写入 46 条 added；归档目录 `openspec/changes/archive/2026-09-10-v14901-app-cli/`。
- 校验：归档前 `--strict` 通过；归档后 `--archived` 本 change valid；历史债 8 个不挡本单。

## 记忆与知识

- `session-memory-digest.md` 四节全。
- project-memory 合并 +7 / ~1（mem-243~249 + mem-205 档位改 lsctl）；index 217 条 / 11 域包。
- OKF：memory 217、capabilities 57；RAG 353 chunks，stale=false。

## graphify

- Auto 档位 subagent：33021 节点 / 55367 边 / 2840 社区；`graph.html` 聚合版存在（1.7M）；日期备份已删。

## Git 提交

| 笔 | 范围 | commit |
|---|---|---|
| A | 实现代码 + 测试 + 技能 + 规则 | `139763eb` feat: ship debug lsctl and remove autotest |
| B | README / UPGRADE | `9e21eaf2` docs: refresh README and UPGRADE for 1.4.9.01 |
| C | openspec specs/archive/memory/OKF | `9d931c74` chore(openspec): archive v14901 CLI specs and memory |
| D | graphify-out 主产物 | `c2cdcf0e` chore(graphify): refresh code graph for 1.4.9.01 |

DONE 门禁：`git status --short` 无本 change 相关未提交文件（会话 HTML 与 RAG 索引已忽略）；RAG stale=false。
