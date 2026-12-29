---
type: Session Memory Digest
title: Session — v14809-home-subscription-settings-vm
description: Phase artifact (session-memory-digest.md) for change v14809-home-subscription-settings-vm.
tags: [req-to-deliver, memory, phase-7, v14809-home-subscription-settings-vm]
timestamp: 2026-09-05T14:58:22Z
change: v14809-home-subscription-settings-vm
---
# Session Memory Digest

- change：v14809-home-subscription-settings-vm
- 时间：2026-09-05
- 分支：feat/v14809-home-subscription-settings-vm

## 整段会话做了什么

从「项目架构是否符合 MVVM」的问答起，用户逐步收敛到「不整仓改造，只收紧订阅与设置页」。经 req-to-deliver 七关：

- INIT：定项目根、change 名、先看代码再讲需求；版本 1.4.8.09 已明示。
- Phase 1 探索：核对首页/设置现状与 20 条记忆；graphify 已有 graph 直接 query；investigator 跳过（用户已点名文件）。
- Phase 2 挑刺：5 条遗留（VM 作用域、导入导出存活、速览去重、分流时序、豁免清单）全部「写方案前必须先改」。
- Phase 3 立项：proposal/design/5 个 delta spec/12 组 tasks；规格检查通过；切功能分支。
- Phase 4 审计：VERDICT 可实施；安卓手机；不出效果图。
- Phase 5 实现：12 任务全完成；45 项守卫/回归测全绿；debug+release error 0；warning 从 68 清到 1（基线既有 UnifiedPanel 抑制，用户确认保留）。
- Phase 6 验收：debug 装机（1.4.8.09-debug）；用户选「已看过、没问题」。
- Phase 7 首轮：archive + memory + graphify + 4 commits（工作区曾干净）。

**归档后同分支续作（本轮 Phase 7 补收尾）**：

- 首页资讯时间：钛媒体等「今天 HH:mm」与用户记忆入库钟点不符；落地 `parsePubDateForLabel`（拆词+GMT Calendar，禁 ICU/半截 SDF）+ `FeedPubDateRetentionPolicy`（同 link 仅标题/摘要/HTML 变才跟 RSS pubDate；只改钟点保留已入库时间）；接入 merge；删掉无效的 raw 覆盖/清 304/sidecar 全量修/单源硬编码特例。
- Screen 只订本页 VM：稍后读/主题分类/推理列表收窄 + 扩展不感兴趣、关注对象、问题盒子、研究简报、阅读洞察、播客主题切片；新建多个 `*ViewModel`；铁律 `screen-no-appcontainer.mdc`；守卫扩列表页。
- `TopicTagSelectionRepository`：主题页与标签面板共用缓存；主题 Screen 不再碰 AppContainer；Home/Podcast 改走仓库；去掉冷启动主题缓存预热。
- 主题页滑动卡顿：计算下沉 VM；`TopicTagChipWithMenuGrid` 分页测宽改 `TextPaint` 估算（去掉 `TextMeasurer`）。
- UPGRADE 1.4.8.09 扩写上述主题；真机 debug/release 多轮装包验证。

## 踩坑与回退

- `HomeScreenComponents.kt:422`「Condition is always true」：加 `coverLoadFailed` / `coverUi.coverLoadFailed` 均仍报恒真，最终 `@Suppress("USELESS_CAST", "SENSELESS_COMPARISON")`。
- `UnifiedPanel.kt:220`：误加 `"UNSUPPORTED"` / `"UNSPECIFIED_COMPARISON"` 抑制名引入第二条告警，回退为原 `INVISIBLE_MEMBER + INVISIBLE_REFERENCE`。
- `ConfigExportStreamEncoding.kt`：把 `response.body ?: run {...}` 误改成 `response.body` 导致语法错误，立即修复（删掉残留 run 块）。
- `GlassSampleBridge.kt`：去掉 `as? LayerBackdrop` 后 `topBarBackdrop` 类型不匹配（`shell?.activeTopBarBackdrop` 是 `Backdrop?`），补回该分支的 `as? LayerBackdrop`。
- 首页 pubDate：raw 强制覆盖 / 清 304 / sidecar 启动全量修 / 钛媒体单篇硬编码均被用户否决；最终口径为通用解析 + 入库保留策略，禁止源级特例。
- 主题页卡顿：启动预热主题缓存反而加重冷启动；去掉预热；测宽勿用 Compose `TextMeasurer` 在滚动路径。

## 真机与单测债务

- 真机：多轮 debug/release 装机（1.4.8.09 / 14809）；用户反馈冷启动变慢、主题页上划再下滑标签进视野前卡顿、资讯列表掉帧；去掉预热 + VM 下沉 + TextPaint 后称「貌似好了些」；该时段 log 未见应用层 Skipped frames（拉 log 过程曾过慢被抱怨）。
- 单测：原 45 项 + PubDateParse / FeedPubDateRetention / Guard 扩列表页；编译门禁仍 error 0、warning 1（UnifiedPanel 基线）。
- 已知：主题页若再卡，优先查 Lazy 重组 `topics_and_tags` + 玻璃标签首组成本，禁止降视觉/动效。

## 建议写入 memory 的候选

- [流程偏好] 「Screen 禁直读 AppContainer」覆盖设置子页 + 首页 + 列表页（稍后读/主题/推理/不感兴趣/关注/问题盒/简报/洞察/播客切片）；铁律 `screen-no-appcontainer.mdc`；守卫 `HomeScreenSubscriptionGuardTest` / `SettingsScreenNoAppContainerGuardTest`；豁免仅三条进程门控 | scene: screen-no-appcontainer-direct | confidence: high
- [架构锚点] 主题标签选择缓存走 `TopicTagSelectionRepository`（主题页与面板共用）；Screen/冷启动禁止直读 DataStore 预热该缓存 | scene: topic-tag-selection-repo | confidence: high
- [实现陷阱] RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateFormat`/`DateTimeFormatter` 半截回退；同 link 刷新仅内容变才跟 RSS 时间（`FeedPubDateRetentionPolicy`）；禁止单源硬编码修时 | scene: feed-pubdate-retention | confidence: high
- [实现陷阱] 主题标签网格分页测宽用 `TextPaint` 估算，禁止在滚动/进视野路径用 Compose `TextMeasurer` | scene: topic-tag-chip-measure | confidence: medium
- [实现陷阱] Compose 快照态判空被编译器误报「Condition is always true」时用 `@Suppress("SENSELESS_COMPARISON")`，不要为消警告加冗余条件 | scene: compose-snapshot-senseless-comparison | confidence: medium
- [实现陷阱] 压 M3 internal（INVISIBLE_MEMBER/INVISIBLE_REFERENCE）告警不要再加抑制名（UNSUPPORTED/UNSPECIFIED 等），会引入第二条「UNSPECIFIED」告警；保留原有一对即可 | scene: m3-internal-suppress-names | confidence: medium
