## ADDED Requirements

### Requirement: Mini-player opens the full player from the bead

点迷你播放器 MUST 打开现有全页播放器，并从这一颗长出。手机 MUST 长成整屏，底岛收起。横屏 MUST 长进右栏。MUST NOT 新增从全页往下拖收回。收起 MUST 仍只走现有的收起按钮。长出过程中，被盖住的页面 MUST 保持可见，并与其它被盖住的页面一样缩小、压暗，MUST NOT 先变成空白。全页长满之后，背后 MUST NOT 再透出来。

#### Scenario: Tap the phone bead

- **WHEN** 用户点手机底岛左边的迷你播放器
- **THEN** 全页播放器 MUST 从这一颗长成整屏
- **AND** 全页 MUST NOT 因向下拖动而收起

#### Scenario: Page behind stays visible while the full player grows

- **WHEN** 用户点迷你播放器，全页还在从这一颗长出
- **THEN** 背后的页面 MUST 仍然可见，并缩小、压暗
- **AND** 背后 MUST NOT 先变成空白

#### Scenario: Tap the landscape bead

- **WHEN** 用户点横屏光轨上的迷你播放器
- **THEN** 全页播放器 MUST 从这一颗长进右栏
- **AND** 全页 MUST NOT 因向下拖动而收起
