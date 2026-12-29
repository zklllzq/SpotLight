## MODIFIED Requirements

### Requirement: Bottom capsule is outer bar plus sliding island

The system SHALL render every `UnifiedBottomCapsuleBar` as a non-press-transform outer glass capsule plus a selected island. The island SHALL host press spring, Solution C/B glass, and HDR glow. The outer bar MUST NOT apply `unifiedInteractiveChromeOuterTransform`. The landscape navigation rail MUST keep its existing tab motion, glass, and hit testing. While audio is playing, a mini-player bead MUST sit beside the portrait island and on the landscape rail. That bead MUST NOT be a descendant of `layerBackdrop` or the outer bar's layer source. The system MUST NOT add another glass sampling layer for the bead.

#### Scenario: Tab bar shows persistent island on selected index

- **WHEN** the portrait tab capsule is visible and `selectedIndex` is i
- **THEN** the island MUST rest on slot i without a finger down

#### Scenario: Edit bar has no island until press

- **WHEN** the capsule is an action bar (not tab navigation) and no pointer is down
- **THEN** the island MUST NOT be visible

## ADDED Requirements

### Requirement: Playing shows a mini-player bead

播放器装着一集时，手机底岛左边和横屏光轨上 MUST 各有一颗迷你播放器，暂停时也 MUST 仍显示，图标改为播放。它 MUST 显示进度环。播放器里没有节目时 MUST NOT 显示这颗。离开文章所在的窗格或切到别的栏目时，MUST NOT 因窗格失活把这一集淡出暂停。MUST NOT 另做一条底部播放条。MUST NOT 增加光球、栏目段沉下去、下滑收成当前栏目或角标。岛的拖动吸附、光晕尺寸和玻璃 MUST 保持不变。这一颗 MUST 使用与底岛相同的玻璃，MUST NOT 再加一层模糊。

#### Scenario: Bead appears while an episode is loaded

- **WHEN** 播放器装着一集，包括暂停
- **THEN** 手机底岛左边 MUST 出现迷你播放器
- **AND** 横屏光轨上 MUST 也出现这一颗

#### Scenario: Bead hides when nothing is loaded

- **WHEN** 播放停止，播放器里没有节目
- **THEN** 迷你播放器 MUST 消失

#### Scenario: Leaving the article does not pause playback

- **WHEN** 文章里的一集正在播放，用户离开这篇文章或切到别的栏目
- **THEN** 这一集 MUST NOT 被淡出暂停
- **AND** 迷你播放器 MUST 仍在
