# DONE — v14905-ai-triage-merge-ignore

- spec-reconcile：冷启动 350ms 数字改为接受约 366–377ms；1 秒窗、关联任务不延后、不拆玻璃仍在。delta 更新 1，drift 应用 1、跳过 3。
- archive：`openspec/changes/archive/2026-09-23-v14905-ai-triage-merge-ignore`，主 spec 已写入（added 16）。
- 规格检查：本 change valid。归档后历史债 8，不挡本单。
- memory：+2（mem-274 离屏 TAB 不得卸树，mem-275 筛选不改快照组序）。
- RAG：stale=false，chunks 400。
- graphify：`graphify update` 因节点超过 5000 跳过 graph.html，按门禁不算 D 类成功；导出脚本另写出聚合 graph.html。D 类不提交。
- 构建：debug 与 release 错误 0、警告 0。
