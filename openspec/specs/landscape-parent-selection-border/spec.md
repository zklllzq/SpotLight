# landscape-parent-selection-border Specification

## Purpose
横屏父栏资讯卡的选中描边在子栏页面收回到位时开始淡出。卸掉正文仍等收回动画结束，避免为了描边提前拆页面。

## Requirements

### Requirement: Selection border fade starts when the child pane arrives

横屏父子栏下，父栏资讯卡的选中描边 MUST 在子栏对应页面的退出位移到位时开始淡出。淡出 MUST NOT 再额外等卸正文的那段时间。描边淡出的时长 MUST 保持现有的淡出时长。

#### Scenario: Border starts fading when the exit settles

- **WHEN** 用户关闭横屏子栏里的资讯页，退出位移已经到位
- **THEN** 父栏对应资讯卡的选中描边 MUST 开始淡出
- **AND** MUST NOT 先停一下再开始淡

### Requirement: Unloading the article does not move earlier

为了让描边开始淡出，系统 MUST NOT 提前卸掉正文，也 MUST NOT 提前清掉文章会话。卸正文 MUST 仍等收回动画播完，并保留现有的卸载提前量。

#### Scenario: Article content stays until the close animation finishes

- **WHEN** 选中描边已经开始淡出，收回动画尚未播完
- **THEN** 正文 MUST 仍留到收回动画结束
- **AND** 系统 MUST NOT 为了描边把正文提前拆掉

### Requirement: Selection fade stays on the one card

淡出进度 MUST 只在当前被选中的那一张资讯卡内部变化。列表项 MUST NOT 接收逐帧变化的淡出进度。系统 MUST NOT 为了描边改封面按视口预热、列表按单卡取值的重组收缩、速览共用快照、着色器缓存或来源 logo 缓存。

#### Scenario: Other cards do not animate the border

- **WHEN** 一张资讯卡的选中描边正在淡出
- **THEN** 其它资讯卡 MUST NOT 因这张卡的淡出进度而逐帧重组
- **AND** 封面预热、速览快照、着色器缓存和来源 logo 缓存的现有行为 MUST 保持不变
