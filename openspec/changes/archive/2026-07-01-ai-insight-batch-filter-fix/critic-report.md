---
type: Review Report
title: Critic — ai-insight-batch-filter-fix
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-01T13:24:00+08:00
change: ai-insight-batch-filter-fix
---

## 需求挑战报告：ai-insight-batch-filter-fix

### 核心假设（需验证）

- **[假设] 用户订阅源数有限，24h 内不可能 60+ 长文**：用户判断基于直觉，但未实际统计订阅源数量与 24h 长文产出。若用户订阅 50+ 高频源（如新闻聚合），24h 内 60+ 长文可能真实存在。**挑战**：根因可能不只是"过滤失效"，也可能"订阅面过宽"。需 logcat 统计 `listPendingInsightGenerationItems` 实际入选数 vs 源数。
- **[假设] RSSHub pubDate=now 是 R1 主因**：基于代码逻辑推断（`parsePubDateForLabel` 对 RSSHub 源返回 ≈now），但未实际验证用户订阅的具体源 pubDate 模式。**挑战**：可能只有部分源 pubDate 失准，firstSeenAt 改造对 pubDate 准确的源是"额外收紧"（首次见到后 24h 必排除，即使源后续更新 pubDate）。
- **[假设] firstSeenAt 能根治**：首次刷新所有 item firstSeenAt=now 全过窗口（合理）。但"用户清空缓存重载"或"长时间不刷新后首次刷新"=所有 item 重新 firstSeenAt=now=全过窗口，与 pubDate 行为一致。**挑战**：firstSeenAt 解决的是"反复刷新同一批重复入选"，不解决"首次刷新爆量"。
- **[假设] RSS_BODY 2x 阈值（6000/12000）能收窄且不误杀**：部分 RSS 源把完整正文放 `description`（非 `descriptionHtml`），2x 阈值会误杀这些源的优质长文。**挑战**：阈值口径需区分"RSS 摘要" vs "RSS 全文"，仅靠 inputKind 不够。
- **[假设] DeepSeek V4 Flash 速览质量足够**：Flash 已用于 AI 分流（ai分流整体交付 plan），但速览任务（生成结构化摘要）与分流任务（分类打标）质量要求不同。**挑战**：Flash 速览质量未独立验证。

### 缺失场景

- **[场景] 用户清空缓存后重载**：firstSeenAt 重新填充=now，所有缓存 item 又过 24h 窗口，批量爆量重现。plan 未覆盖此场景。
- **[场景] 备份/恢复**：firstSeenAt 是否随 FeedItem 序列化保留？`FeedCacheDataStore` 缓存路径已知，但用户配置导入/导出路径（如 `个人配置与article_summaries清理` plan 涉及的导入）是否保留 firstSeenAt 未确认。
- **[场景] 老用户升级首次启动**：旧缓存 firstSeenAt=0 全部回退 pubDate。若老用户订阅大量 RSSHub 源，升级首次刷新仍 60+（pubDate=now 失效未根治），直到第二次刷新 firstSeenAt 才生效。**升级过渡期体验**未在 plan 验证清单。
- **[场景] 源更新但 link 不变**：RSS 源可能更新同 link 文章内容（如修正/补充），firstSeenAt 固定后 24h 后不再入选，即使内容已更新。这是预期（避免重复速览）还是 bug？

### 优先级疑问

- **R1-R7 + DeepSeek 一次性全做**：改动面 8 文件，风险叠加。R1（firstSeenAt）+ R2（diff）+ R3（未读）+ DeepSeek 是 P0 根治；R5（RSS_BODY 阈值）+ R6（熔断）+ R7（排序）是 P1 优化。**是否分阶段？** 一次性全做若 R1 firstSeenAt 字段引入回归，定位困难。
- **DeepSeek 切换是否独立 P0？** 切 Flash 纯降本，与判定修复无耦合，可独立先上（1 行改动 + 默认值同步）。

### 用户故事矛盾

- **[用户要求"不加批次上限"] vs [入批范围更精准]**：用户本轮明确"不调整"批次上限，靠 R1/R2/R3/R5/R6/R7 收窄。但如果用户订阅 100+ 源且 24h 内真有 30+ 长文，收窄后仍无上限保护，worker 长时运行 + Flash 成本累积。**矛盾**：用户既想"精准"又拒绝"上限兜底"。需确认用户是否理解"无上限 + 高订阅量"的尾部风险。
- **[entry_diff "只传新增"] vs [首页全量 feed 传 scheduleAiInsightForFeedItems]**：plan R2 选择"UI 层保持传全量，ViewModel 内部 diff"。这意味着 UI 层签名不变但语义变了（实际只调度新增）。**潜在矛盾**：未来其它调用方传全量时也会被 diff，可能误以为全量调度。需文档化语义。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] RSS_BODY 阈值需区分"RSS 摘要" vs "RSS 全文源"，仅 inputKind 不够（可能需源级白名单或 descriptionHtml 存在性判定）
- [ ] firstSeenAt 备份/恢复路径保留确认
- [ ] 老用户升级过渡期体验（首次刷新仍 pubDate 回退 60+）是否可接受
- [ ] DeepSeek Flash 速览质量独立验证（对比 Pro 输出）
- [ ] 高订阅量 + 无上限的尾部风险确认

### 记忆回归检查

| mem id | 本需求是否可能再犯 | 判定 |
|---|---|---|
| mem-005 image-cache-authoritative | 不适用 | accept-risk |
| mem-010 llm-prompt-quality | **潜在相关** — RSS_BODY 阈值提高减少 LLM 输入，但本质是"过滤不适合速览的"非"缩短正文换性能"。需确认 R5 不违背 | must-fix-before-propose |
| mem-015 unified-panel-gesture | 不适用 | accept-risk |
| mem-018 foreground-task-lease | 不动租约 | accept-risk |
| mem-022 ai-insight-debug-discipline | 已核对，先调查再改 | accept-risk |
| mem-029 capability-userstop-separation | 不动 userStopRequested/capability | accept-risk |
| mem-012 home-filter-after-external-nav | 不适用 | accept-risk |
| mem-020 ai-insight-batch-merge | 遵守，不动 merge 拼接 | accept-risk |
| mem-021 ai-insight-worker-claim | 遵守，不动 claim 时序 | accept-risk |
| mem-023 ai-insight-batch-scheduler | 遵守，VM 不裸 merge | accept-risk |
| mem-033 lazycolumn-key-dedup | 不适用 | accept-risk |

## caveman lite 查阅包

| 项 | 内容 |
|---|---|
| 核心挑战 | RSS_BODY 阈值口径（mem-010 must-fix）+ firstSeenAt 升级过渡期 + 无上限尾部风险 |
| 真正 must-fix | mem-010：R5 RSS_BODY 阈值需确认不违背"禁缩短正文换性能" |
| accept-risk | 其余 memory 均不适用或已遵守 |
| 待决策 | stop2-d-1（RSS_BODY 阈值口径）、stop2-d-2（无上限尾部风险确认）、stop2-d-3（一次性全做 vs 分阶段）、stop2-gate |
