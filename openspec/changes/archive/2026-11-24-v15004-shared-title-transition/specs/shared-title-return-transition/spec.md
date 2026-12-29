## Purpose

子页仍从被点的那一块长出再缩回。标题留在自己的位置，跟着页面内容一起显隐，不再单独飞、也不再单独改字号。返回时页面内容渐隐，页面底色收到入口卡片看出来的颜色。

## ADDED Requirements

### Requirement: Titles stay in place

资讯卡标题、正文标题、设置入口标题和子页顶栏标题 MUST 各自留在原处。打开和返回 MUST NOT 把标题藏起来做飞行或字号形变。返回结束后，入口上的标题 MUST 仍然显示。

#### Scenario: Open and return a feed card

- **WHEN** 用户从资讯卡打开正文再返回
- **THEN** 卡片标题和正文标题都留在各自的位置
- **AND** 返回后卡片标题 MUST 重新可见

#### Scenario: Open and return a settings entry

- **WHEN** 用户点开设置列表里的一项再返回
- **THEN** 列表标题和子页顶栏标题都留在各自的位置
- **AND** 返回后列表标题 MUST 重新可见

### Requirement: Return fades content and matches the entry color

子页 MUST 仍从被点的那一块长出，并缩回那一块。返回时页面内容 MUST 渐隐。同一段时间里，页面底色 MUST 从页面底色过渡到入口卡片看出来的底色。没有记到入口颜色时 MUST 使用统一卡片底色。

#### Scenario: Return from a child page

- **WHEN** 用户从资讯正文、设置子页或其他子页返回
- **THEN** 整页 MUST 缩回被点的那一块
- **AND** 页面内容 MUST 渐隐
- **AND** 缩回结束时页面底色 MUST 与入口卡片看出来的底色一致
