## Purpose

转屏之后返回，入口还在眼前就缩回那一块；不在眼前就按方向飞出，距离有上限。设置一行、播客一条和再下一层与资讯卡同一套。

## ADDED Requirements

### Requirement: In-view entry still receives the page

转屏后按返回时，若入口有任何一部分落在列表眼前这一截里，页面 MUST 缩回那一块。投影、父级缩放和压暗、圆角 MUST 与未转屏时的收回相同。MUST 使用当前界面上的页面，MUST NOT 用转屏前的截图拉伸。

#### Scenario: Portrait after landscape with the card still visible

- **WHEN** 用户在横屏左边点开入口，转到竖屏后该入口仍有一部分在列表眼前，然后返回
- **THEN** 页面 MUST 缩回该入口
- **AND** 父级缩放、压暗和圆角 MUST 随收回一起退回

#### Scenario: Landscape after portrait with the card still visible

- **WHEN** 用户在竖屏点开入口，转到横屏后该入口仍有一部分在左边眼前，然后返回
- **THEN** 页面 MUST 缩回左边那一块

### Requirement: Landscape to portrait flies toward the off-screen side

横屏转竖屏后，入口完全不在竖屏眼前时，页面 MUST 缩放并朝入口所在的上或下飞出。边界是屏幕上边或下边。飞出屏幕外的距离 MUST NOT 超过屏幕高度的四分之一。

#### Scenario: Card is above the portrait viewport

- **WHEN** 转到竖屏后入口在列表眼前这一截的上面，用户返回
- **THEN** 页面 MUST 朝上飞
- **AND** 超出屏幕上边的距离 MUST NOT 大于屏幕高度的四分之一

#### Scenario: Card is below the portrait viewport

- **WHEN** 转到竖屏后入口在列表眼前这一截的下面，用户返回
- **THEN** 页面 MUST 朝下飞
- **AND** 超出屏幕下边的距离 MUST NOT 大于屏幕高度的四分之一

### Requirement: Portrait to landscape flies toward the parent pane

竖屏转横屏后，入口完全不在左边眼前时，页面 MUST 缩放并朝父栏飞。方向 MUST 按入口超出的那一侧。垂直偏移 MUST NOT 超过父栏高度的四分之一。

#### Scenario: Card is outside the left pane

- **WHEN** 转到横屏后入口不在左边眼前，用户返回
- **THEN** 页面 MUST 朝父栏、并朝入口超出的那一侧飞
- **AND** 垂直偏移 MUST NOT 超过父栏高度的四分之一

### Requirement: Same rule for every parent entry

设置列表的一行、播客列表的一条，以及再打开的下一层入口，MUST 使用与资讯卡相同的「在眼前就缩回、不在就飞出」规则。每一层返回 MUST 对紧挨着的那一层入口。入口在父栏时，MUST 落到父栏那一块。

#### Scenario: Settings row after rotation

- **WHEN** 用户从设置的一行打开子页，转屏后返回
- **THEN** 收场 MUST 与资讯卡在同样的「在不在眼前」条件下相同

#### Scenario: Nested page returns to its own parent

- **WHEN** 用户打开子页再打开下一层，转屏后从最上一层返回
- **THEN** 收场 MUST 对这一层自己的入口，而不是跳到更底下的栏目
