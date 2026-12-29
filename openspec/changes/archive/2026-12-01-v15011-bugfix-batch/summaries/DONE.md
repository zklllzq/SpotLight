# DONE — v15011-bugfix-batch

## 查阅包 lite

| 项 | 结果 |
|----|------|
| spec-reconcile | 已对齐应用内 PDF 阅读器进 `article-content-rendering` delta 并 sync-now |
| archive | `openspec/changes/archive/2026-12-01-v15011-bugfix-batch` |
| 规格检查（本 change） | phase7 validate passed；归档后 this_change=valid |
| 归档后历史债 | 不挡 DONE（historical failures 记在 archived validate 摘要） |
| memory | +3（mem-324/325/326）；entries_count 289→292 |
| RAG | stale=false；chunks=520；index_exists=true |
| graphify | update exit 0；export-html exit 0；graph.json+graph.html 本机存在 |
| git | A/B/C 已提交；D 跳过（`graphify-out/` 本机私有、gitignore） |
| commits | 3（feat/fix 实现、docs、chore openspec） |

## 交付摘要

1.5.0.11 批次：应用内 PDF（会话锚点/阅读线、R8 keep）、WAF/正文与 AI 能力可用性等多处缺陷修复；真机 manual-qa 10/10 PASS；debug+release 构建与单测清洁；冷启动波动不当作未关缺陷。

## Phase 7 步骤核对

- [x] spec-reconcile + validate + 官方 archive（sync-now）
- [x] session-memory-digest → project-memory 合并 → index
- [x] OKF sync → graphify update（subagent）→ RAG index --force
- [x] git A/B/C；D 按仓库铁律不入库
- [x] gates PHASE_7 / git_committed / rag_indexed

## 跳过说明

- **chore(graphify) D**：`graphify-backup-no-keep` — `graphify-out/` 仅本机，禁止 commit/push。
