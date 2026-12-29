## MODIFIED Requirements

### Requirement: Mini-player opens the full player from the bead

长按迷你播放器 MUST 打开现有全页播放器，并从这一颗长出。单击 MUST NOT 打开全页。手机 MUST 长成整屏，底岛收起。横屏 MUST 长进右栏。MUST NOT 新增从全页往下拖收回。收起 MUST 仍只走现有的收起按钮。长出过程中，被盖住的页面 MUST 保持可见，并与其它被盖住的页面一样缩小、压暗，MUST NOT 先变成空白。全页长满之后，背后 MUST NOT 再透出来。

#### Scenario: Long press the phone bead

- **WHEN** 用户长按手机底岛左边的迷你播放器，且没有形成拖拽
- **THEN** 全页播放器 MUST 从这一颗长成整屏
- **AND** 全页 MUST NOT 因向下拖动而收起

#### Scenario: Tap the phone bead

- **WHEN** 用户单击手机底岛左边的迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Tap the landscape bead

- **WHEN** 用户单击横屏光轨上的迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Tap does not open the full player

- **WHEN** 用户单击迷你播放器
- **THEN** 全页播放器 MUST NOT 打开

#### Scenario: Page behind stays visible while the full player grows

- **WHEN** 用户长按迷你播放器，全页还在从这一颗长出
- **THEN** 背后的页面 MUST 仍然可见，并缩小、压暗
- **AND** 背后 MUST NOT 先变成空白

#### Scenario: Long press the landscape bead

- **WHEN** 用户长按横屏光轨上的迷你播放器，且没有形成拖拽
- **THEN** 全页播放器 MUST 从这一颗长进右栏
- **AND** 全页 MUST NOT 因向下拖动而收起

### Requirement: Collapse stays visible as long as expand

播客全页从迷你播放器展开、再收回到这一颗时，眼睛能看到的整段收起 MUST 与整段展开一样长，两边都是 900 毫秒。收起 MUST 使用与展开同一条曲线，MUST NOT 把展开曲线倒放。收起 MUST NOT 先把内容淡没，让整段看起来更短。系统 MUST NOT 在这段共享时长结束前把页面内容卸掉。从卡片打开再收回的路径 MUST NOT 套上溶成迷你播放器的图标和玻璃。其它不从这一颗长出的收起，MUST 保持各自现有的时长。

#### Scenario: Exit is not visibly shorter

- **WHEN** 用户从迷你播放器打开播客全页，再把它收回到这一颗
- **THEN** 看得见的收起 MUST 与看得见的展开一样长
- **AND** 内容 MUST NOT 在收起前半段就淡没
