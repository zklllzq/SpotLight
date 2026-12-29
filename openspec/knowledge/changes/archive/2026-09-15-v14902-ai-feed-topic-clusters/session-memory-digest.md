---
type: Session Memory Digest
title: Session — v14902-ai-feed-topic-clusters
description: Phase artifact (session-memory-digest.md) for change v14902-ai-feed-topic-clusters.
tags: [req-to-deliver, memory, phase-7, v14902-ai-feed-topic-clusters]
timestamp: 2026-09-15T03:58:33Z
change: v14902-ai-feed-topic-clusters
---
# Session Memory Digest

## 整段会话做了什么

1.4.9.02 把首页 AI 分流从三桶卡改成议题集合，但仍是普通资讯卡和同一套 DCS。全流程 Explore→Critic→Propose→Audit→Apply→真机环→收尾。拍板：列全部首页资讯；模型直接给堆名；第一次打开默认普通列表；能力关掉立刻回普通列表且不再入队；自动只跑新增/未分流，手动重跑才全量并整表替换；组标题开目录定位；一键关注写议题名且可取消；异常只留已读、按组 24h；横屏摘要与资讯卡同卡钻已有侧栏玻璃。审查后又加：组内 ≥4 篇外露 3 +「查看更多」专题 L2、卡上推荐读/稍后读/可跳过、增量优先已关注、目录已关注分组。命令同批：`home.feed.mode`、`home.inbox.triage`（推理历史卡）、`home.heap.*`、`home.heap.more`、`home.anomaly.mark_read`；删空壳 `open`/`expand`/`ignore`。版本 14902，有存储变更（模式记忆、堆快照、异常已读）。用户 Release 点测后确认云端卡死与预向量化卡死已修好，选真机看过没问题并 sync-now 归档。

## 踩坑与回退

- 先做了堆卡大图+瘦行，用户怒改成和普通资讯卡同一套 DCS。
- 重跑钮先放筛选行被挤出屏，再改到推理历史卡。
- 自动分流曾用发布时间 join 当去重键、刷新仍送全集；改为稳定链接集合、增量 pending、跑着禁止 bump。
- 组序曾按 NOW 档把旧堆顶到最前；改为按组内最新一篇，再 24h/7天/更早，关注抬升有上限。
- 冷启动先画全量未分类再闪真堆、先画旧滚动再拉回顶；改为快照并行、空 records 不拼 leftover、列表 state 不存盘。
- 为穿 Rail 把 Rail 宽写进摘要页 start 内边距或换包装重建 Pager，导致滑不完、等高卡；改为视口伸进、卡 wrap、邻卡 32dp。
- 分组质量多次用缩小候选/按批发明堆顶，用户回退；改为两步总目录再归篇，禁止标题短语并组，有专名即使 1 篇也保留。
- 异常曾有忽略、点已读只拿钮、增量整表清空；改为只已读、按组到期。
- skip-merge 不 bump 时不放云端租约，速览占 lane 空等分流；改为 skip-merge 也抢占。
- 云端摘要一进函数就加占用计数且 chunk 提前 return 泄漏，预向量化误让路；改为只认端侧 JNI。
- 用户测 Release 却拉 debug log，被怒斥。
- 用户说「决策」只做出题，不是已选答案。

## 真机与单测债务

- 真机：PMA120 Release `com.xmankevin.lightspot` versionName `1.4.9.02` / 14902。用户确认云端租约死锁与预向量化误让路已修好。手测表 1/46 勾选，用户选主路径已看过、表不用全勾。
- 单测：审计阶段全量 3653 绿；本关相关租约/让路/stall/CLI/Screen 守卫绿。本关未整包重跑全量。
- 构建：debug/release Kotlin 0 错 / 1 警（`UnifiedPanel.kt:236` INVISIBLE_REFERENCE），用户 accept-risk。
- 已知缺口：历史归档 8 个 change 规格校验失败（不挡本单）；协调器级「等依赖放租约」和「单篇摘要」能力门禁用户书面先不做。

## 建议写入 memory 的候选

- 首页 skip-merge 必须释放云端租约，不得绑在 bump 上（§实现陷阱 · scene=insight-cloud-lease-skip-merge · high）
- 预向量化让路只认端侧摘要 JNI；云端排队不得当 onDevice；计数须包住全部 return（§实现陷阱 · scene=prevec-yield-jni-only · high）
- 旧异常条拆掉后禁止留 `home.anomaly.open` / `expand` 空壳令（§实现陷阱 · scene=cli-no-empty-anomaly-alias · high）
- AI 分流列表必须是普通资讯卡+DCS，禁止另做堆卡（§用户强调 · scene=home-ai-ordinary-cards · high）
- 主题组按组内最新一篇分档，禁止用 NOW 档把旧堆顶到最前（§实现陷阱 · scene=home-heap-order-recency · high）
- 自动分流只送 pending；手动重跑才全量 replaceAll（§实现陷阱 · scene=inbox-triage-incremental-pending · high）
- 用户点测哪包就分析哪包的全量 log，禁止猜 debug（§测试与验证 · scene=log-match-tested-variant · high）
