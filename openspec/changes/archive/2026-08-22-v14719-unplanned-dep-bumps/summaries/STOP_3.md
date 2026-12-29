# STOP_3 全文 · v14719-unplanned-dep-bumps

聊天仅 lite。proposal / design / specs / tasks 要点不贴进聊天。

## 阶段状态

phase=3 / change=`v14719-unplanned-dep-bumps` / STOP_2=`passed`（`next-propose`；八条均为 `must-fix-before-propose`）

## 产出文件

| 路径 | 说明 |
|------|------|
| `openspec/changes/v14719-unplanned-dep-bumps/proposal.md` | 立项提案 |
| `openspec/changes/v14719-unplanned-dep-bumps/design.md` | 设计 |
| `openspec/changes/v14719-unplanned-dep-bumps/specs/android-build-toolchain/spec.md` | delta：A–G、钉点、失败出口、OkHttp force |
| `openspec/changes/v14719-unplanned-dep-bumps/specs/article-content-rendering/spec.md` | delta：jsoup 契约 |
| `openspec/changes/v14719-unplanned-dep-bumps/tasks.md` | A–G + 版本号 + 文档 |
| `openspec/changes/v14719-unplanned-dep-bumps/manual-qa.md` | 正文/C-D-E 冒烟/玻璃 |
| `openspec/changes/v14719-unplanned-dep-bumps/memory-candidates.md` | 空模板 |
| `openspec/changes/v14719-unplanned-dep-bumps/spec-drift-notes.md` | 空模板 |
| `openspec/changes/v14719-unplanned-dep-bumps/implementation-retrospective.md` | 空模板 |
| `openspec/changes/v14719-unplanned-dep-bumps/.req-deliver-state.json` | 状态 |

OpenSpec：`4/4 artifacts complete`。

## 查阅包 lite（展开）

**Proposal 要点**：同一 change 按 A→G 升计划外库到清单钉点，OkHttp 本体 5.4.0 force，Haze/Backdrop 冻结；A–F 全绿才写 1.4.7.19；出红停批、禁关玻璃、禁整文件回滚。

**Specs**：modified 2（`android-build-toolchain` 7 条 ADDED、`article-content-rendering` 1 条 ADDED）；new 0。

**Tasks**：11 组（0–10），63 个 `- [ ]`；含独立「版本号更新」「README 与 UPGRADE 刷新」；写明跳过视觉 mockup。

**surface / platforms**：`no-ui` / 无平台列表。

**视觉预览 screen 数**：0（`visual_preview.enabled=false`）。

**版本变更表**：

| 字段 | 从 | 到 |
|------|----|----|
| versionName | 1.4.7.18 | 1.4.7.19 |
| versionCode | 14718 | 14719 |

A–F 未齐不得 bump。G 红可 bump 但 UPGRADE 须声明。

**change 路径**：`openspec/changes/v14719-unplanned-dep-bumps`

## STOP_2 已锁（写入 artifacts）

d-1…d-8 全部 `must-fix-before-propose`：失败出口、禁关玻璃、禁整文件 restore、UPGRADE 全主题、TDD 先红后 toml、Window 不碰旋转树、no-ui 仍须正文回归、铁律进 spec/tasks。

## 待决策项

本关无待决策项（surface 已锁 `no-ui`；无 proposal 歧义待选；视觉 mockup 跳过，不问 `stop3-visual-review`）。

过关题下轮：`stop3-gate` → `next-audit` / `revise-change` / `rerun-propose` / `abort`。
