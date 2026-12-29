## MODIFIED Requirements

### Requirement: My Habits page group cards unified

The "我的习惯" (MyAiProfileScreen) page groups — 阅读洞察 / 近期阅读 — MUST use `UnifiedSectionLabel` group labels + `UnifiedCard` content cards (not `UnifiedCardContainer` with card-internal custom Row titles). 关注主题、关注标签、排斥主题、不感兴趣样例 MUST NOT 再各自单独成组。阅读洞察组标签右侧 MUST 走统一组标签右侧能力，显示当前周期档位。Internal tags MUST continue using `UnifiedTag`. Recent reads list items MUST use `FeedCard` (Feed cache–backed, no duplicate FeedItem storage) with per-item navigation; subtitle shows read depth + diversion tags via `FeedCardMetaPreview`. 近期阅读 MUST 只外露最新三条；超过三条时其余 MUST 进入习惯页上的查看更多。并入本页的阅读洞察各组 MUST 同样使用 `UnifiedSectionLabel` + `UnifiedCard`。

#### Scenario: All groups use UnifiedSectionLabel + UnifiedCard

- **WHEN** the user opens the "我的习惯" page
- **THEN** each remaining group MUST render a `UnifiedSectionLabel` group label followed by a `UnifiedCard` content card
- **AND** MUST NOT use card-internal custom Row titles for group headers
- **AND** 阅读洞察各组 MUST 使用同一套组标题和卡片
- **AND** MUST NOT 再单独成组展示关注主题、关注标签、排斥主题、不感兴趣样例

#### Scenario: Recent reads FeedCard per-item click

- **WHEN** the user taps an individual recent-read `FeedCard` inside the 近期阅读 card
- **THEN** the per-item click handler MUST fire (navigating to the article)
- **AND** the parent `UnifiedCard` MUST NOT use whole-card navigation that intercepts item clicks

#### Scenario: Recent reads preview only the latest three

- **WHEN** 我的习惯页有超过三条近期阅读
- **THEN** 习惯页 MUST 只外露最新三条
- **AND** 其余 MUST 能从查看更多进入

## ADDED Requirements

### Requirement: 统一数字栅格按个数和卡宽排布

书房摘要卡、习惯页首卡、阅读洞察里的数字和标签 MUST 走同一套统一数字栅格。该栅格 MUST 放在纯视觉层，MUST NOT 依赖业务数据。列数 MUST 按数据个数和卡片宽度自适应。MUST NOT 把三处都改成固定三格。数字和标签 MUST 垂直居中。首卡仍是主题、标签、不感兴趣、向量。摘要卡仍是本周读过、平均深度、盲点。洞察卡仍是读过、平均深度、盲点。本周计算 MUST 保持原口径。首卡和摘要卡的极光过渡和圆角 MUST NOT 因这次排布改动。该栅格 MUST NOT 自建玻璃采样源。

#### Scenario: 窄卡少列宽卡多列

- **WHEN** 同一组数字在窄卡和宽卡上展示
- **THEN** 列数 MUST 随卡片宽度变化
- **AND** 数字和标签 MUST 垂直居中

#### Scenario: 三处走同一套栅格

- **WHEN** 书房摘要卡、习惯页首卡、阅读洞察都展示数字
- **THEN** 三处 MUST 使用同一套统一数字栅格
- **AND** MUST NOT 各写一套排布

### Requirement: 统一组标签右侧可切换文字按钮或单选菜单

统一组标签右侧 MUST 能按业务显示文字按钮或当前档位。当前档位 MUST 能点开单选统一菜单。分流分组右侧和阅读洞察右侧 MUST 都走这个统一组件，MUST NOT 各做一套。菜单 MUST 走全站统一菜单，MUST NOT 按页面分叉落点。

#### Scenario: 洞察右侧打开单选菜单

- **WHEN** 用户点阅读洞察组标签右侧的当前档位
- **THEN** MUST 弹出单选统一菜单
- **AND** 选中一项后菜单 MUST 收起

#### Scenario: 分流右侧仍走同一组件

- **WHEN** 分流分组组标签右侧显示关注或已关注
- **THEN** 它 MUST 仍走统一组标签右侧
- **AND** MUST NOT 因为洞察改菜单就拆掉分流右侧
