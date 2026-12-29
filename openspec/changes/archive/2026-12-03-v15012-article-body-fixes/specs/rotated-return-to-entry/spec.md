## ADDED Requirements

### Requirement: Article return theme update changes fill color only

文章收回开始前，若主题已与打开时不同，系统 MUST 把这一条增长源的填充色更新成当前卡片色，再播溶回。MUST NOT 改变这一条收回的落点。MUST NOT 用转屏前的截图代替当前画面里的入口。MUST NOT 在其它收回路径上加「位置差不多就别动」。

#### Scenario: Return uses the current card color

- **WHEN** 用户在资讯内切换明暗后收回首页卡片
- **THEN** 溶回的目标色 MUST 是当前卡片色
- **AND** 落点 MUST 仍是当前画面上的该入口

#### Scenario: Other returns keep their own landing rule

- **WHEN** 另一条收回（例如转屏后入口仍在眼前）正在播放
- **THEN** 系统 MUST NOT 因文章主题改色去改它的落点
