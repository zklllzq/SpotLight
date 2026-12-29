# Implementation Retrospective

## Bug 修复链

- 无 QA 缺陷修复（本波一次通过编译与 45 项守卫/回归测）。
- 归档后续：首页 pubDate「今天 HH:mm」与入库钟点不符 → 通用 `parsePubDateForLabel` + `FeedPubDateRetentionPolicy`；无效路径（raw 覆盖/清 304/sidecar 全量/单源硬编码）已删。
- 主题页滑动卡顿 / 冷启动变慢 → 去掉主题缓存冷启动预热；计算下沉 `TopicClassificationViewModel`；chip 分页测宽改 `TextPaint`。

## 组件回归风险

- 无「改 A 坏 B」回归（守卫测 + 既有 InboxTriage/ReadLater/HomeAiInsight/SettingsCardRow 回归测全绿）。
- 列表 Screen 收窄 AppContainer：`SettingsScreenNoAppContainerGuardTest` 扩覆盖；主题标签共用 `TopicTagSelectionRepository`，Home/Podcast 改走仓库。

## 反复修改与试错

- `HomeScreenComponents.kt:422`「Condition is always true」：先后尝试加 `coverLoadFailed` / `coverUi.coverLoadFailed` 均仍报恒真，最终 `@Suppress("USELESS_CAST", "SENSELESS_COMPARISON")`；勿再犯：Compose 快照态判空编译器误报恒真时，直接 suppress，不要为消警告加冗余条件。
- `UnifiedPanel.kt:220` `INVISIBLE_REFERENCE`：曾误加 `"UNSUPPORTED"` / `"UNSPECIFIED_COMPARISON"` 抑制名引入第二条告警，最终回退为原有 `INVISIBLE_MEMBER + INVISIBLE_REFERENCE`（基线既有，保留）；勿再犯：不要为压一条告警乱加抑制名。
- pubDate：用户否决 raw/304/sidecar/单源特例；最终口径为通用解析 + 入库保留。

## 最终行为

- 首页只订 VM 切片；速览 per-link；稍后读整表下沉；分流候选 VM 单源；设置子页全部经 VM；删死页 DeepSeekSettingsScreen；版本 1.4.8.09 / 14809；迁移 noStorageChanges；README/UPGRADE 刷新；debug+release 编译 error 0、warning 1（基线既有 UnifiedPanel 抑制）。
- 列表页（稍后读/主题/推理/不感兴趣/关注/问题盒/简报/洞察/播客切片）只订本页 VM；铁律 `screen-no-appcontainer.mdc`。
- Feed pubDate：拆词+GMT Calendar 解析；同 link 仅内容变才跟 RSS 时间。
- 主题标签：`TopicTagSelectionRepository` 共用；无冷启动预热。
