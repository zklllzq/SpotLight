# Memory Candidates

- 2026-09-20：AskQuestion 点选可能不进 jsonl；会话压缩后不得把已拍板细节当 unanswered 重问。用户确认「已经决策过细节」后必须按记录续跑。
- 2026-09-20：用户合并/忽略必须落盘并进导入导出；Debug 注入不落盘。
- 2026-09-20：冷启动稳定窗用户改为 1 秒，且只挡整表替换；第一屏必须已有普通组。覆盖 mem-007 约 8 秒旧值时须写明「只改时长、不改挡什么」。
- [实现陷阱] 冷启动抠耗时不得把离屏 TAB 整棵卸出树，否则第一次切过去会现挂整页。 | scene: cold-start-tab-layer | source: Phase5 | confidence: high
- [实现陷阱] 来源/日期/状态筛选不得改已存组序；屏幕上的筛选仍要生效。 | scene: home-filter-vs-snapshot | source: Phase5 | confidence: high
