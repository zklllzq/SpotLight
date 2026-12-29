# DONE — v14809-home-subscription-settings-vm

- 时间：2026-09-05（含 Phase7 补收尾）
- 分支：feat/v14809-home-subscription-settings-vm
- 归档：`openspec/changes/archive/2026-09-05-v14809-home-subscription-settings-vm`

## 查阅包

| 项 | 结论 |
|---|---|
| spec-reconcile | 首轮：与 Phase 3 delta 一致；补收尾为实现扩展（列表 VM / pubDate / TopicTag 仓库），主 spec 未再开 delta |
| archive 路径 | `openspec/changes/archive/2026-09-05-v14809-home-subscription-settings-vm` |
| 规格检查（本 change） | 通过（archive 前 strict 通过；补收尾未重开 active change） |
| 归档后 | 本单 valid；历史债 8（不挡 DONE） |
| memory | 首轮 +3；补收尾 +3 / ~1（mem-234/235/236；~mem-231） |
| RAG | stale=false（319 chunks） |
| graphify | exit 0（~30996 节点 / 52612 边 / 2654 社区；graph.html 聚合视图） |
| git | 补收尾后干净 |
| commits | 首轮 4 + 补收尾 4（feat / docs / chore(openspec) / chore(graphify)） |

## 交付摘要

首页订阅收窄（Screen 只订 VM 切片、速览 per-link、稍后读整表下沉、分流候选 VM 单源）+ 设置子页全部经 ViewModel + 删无路由死页 DeepSeekSettingsScreen + 版本 1.4.8.09（14809）+ README/UPGRADE 刷新。

**补收尾**：列表页只订本页 VM + `screen-no-appcontainer.mdc`；`TopicTagSelectionRepository`；Feed pubDate 解析与入库保留；主题页测宽/预热性能修；UPGRADE 扩写；memory/OKF/RAG/graphify 刷新并 commit。
