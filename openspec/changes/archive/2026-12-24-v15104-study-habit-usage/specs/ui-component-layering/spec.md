## MODIFIED Requirements

### Requirement: My Habits page group cards unified

The "我的习惯" (MyAiProfileScreen) page groups — 关注主题 / 关注标签 / 排斥主题 / 不感兴趣 / 近期阅读 — MUST use `UnifiedSectionLabel` group labels + `UnifiedCard` content cards (not `UnifiedCardContainer` with card-internal custom Row titles). Internal tags MUST continue using `UnifiedTag`. Recent reads list items MUST use `FeedCard` (Feed cache–backed, no duplicate FeedItem storage) with per-item navigation; subtitle shows read depth + diversion tags via `FeedCardMetaPreview`. 近期阅读 MUST 只外露最新三条；超过三条时其余 MUST 进入习惯页上的查看更多。并入本页的阅读洞察各组 MUST 同样使用 `UnifiedSectionLabel` + `UnifiedCard`。

#### Scenario: All groups use UnifiedSectionLabel + UnifiedCard

- **WHEN** the user opens the "我的习惯" page
- **THEN** each group MUST render a `UnifiedSectionLabel` group label followed by a `UnifiedCard` content card
- **AND** MUST NOT use card-internal custom Row titles for group headers
- **AND** 阅读洞察各组 MUST 使用同一套组标题和卡片

#### Scenario: Recent reads FeedCard per-item click

- **WHEN** the user taps an individual recent-read `FeedCard` inside the 近期阅读 card
- **THEN** the per-item click handler MUST fire (navigating to the article)
- **AND** the parent `UnifiedCard` MUST NOT use whole-card navigation that intercepts item clicks

#### Scenario: Recent reads preview only the latest three

- **WHEN** 我的习惯页有超过三条近期阅读
- **THEN** 习惯页 MUST 只外露最新三条
- **AND** 其余 MUST 能从查看更多进入
