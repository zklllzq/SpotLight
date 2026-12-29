# bottom-capsule-island

## Purpose

Bottom capsule bar island chrome: outer glass bar plus sliding selected island with press spring, Solution B/C glass dispatch, dual-backdrop sampling, and island-scoped HDR glow.

## Requirements

### Requirement: Bottom capsule is outer bar plus sliding island

The system SHALL render every `UnifiedBottomCapsuleBar` as a non-press-transform outer glass capsule plus a selected island. The island SHALL host press spring, Solution C glass, and HDR glow. The outer bar MUST NOT apply `unifiedInteractiveChromeOuterTransform`. The landscape left tab chrome MUST be this same capsule oriented vertically, and MUST NOT keep a full-height navigation-rail plate. It MUST reuse that capsule's existing sibling sample stack and combined island backdrop. It MUST NOT add a `rememberLayerBackdrop` site, a second HDR render layer, or a glass recipe. Press glow MUST keep registering on the existing single glow overlay. Tab icons and labels on that vertical capsule MUST keep the current rail direction: icon above a horizontal label. While audio is playing, a mini-player bead MUST sit to the left of the portrait island and above the landscape vertical island. That bead MUST NOT be a descendant of `layerBackdrop` or the outer bar's layer source. The system MUST NOT add another glass sampling layer for the bead.

#### Scenario: Tab bar shows persistent island on selected index

- **WHEN** the portrait tab capsule is visible and `selectedIndex` is i
- **THEN** the island MUST rest on slot i without a finger down

#### Scenario: Edit bar has no island until press

- **WHEN** the capsule is an action bar (not tab navigation) and no pointer is down
- **THEN** the island MUST NOT be visible

#### Scenario: Landscape left chrome is the vertical capsule

- **WHEN** the wide parent-child shell shows the left tab chrome
- **THEN** that chrome MUST be the portrait capsule island oriented vertically
- **AND** the full-height navigation-rail plate MUST NOT be drawn

### Requirement: Island drag snaps with preview haptic

The system SHALL allow horizontal damped drag of the island with velocity squash. When the island aligns to a slot the system MUST preview that slot and call `performUnifiedInteractiveChromePreviewHaptic`. On release the system MUST activate that slot. The outer bar MUST NOT use whole-panel HitZone preview.

#### Scenario: Drag island to adjacent tab

- **WHEN** the user drags the tab island onto the next slot and releases
- **THEN** that tab MUST become selected and a unified preview haptic MUST have fired on snap

### Requirement: Island samples page plus hidden tinted icon layer

Solution C island glass MUST sample a combined page backdrop and a hidden tinted duplicate of slot icons via sibling `layerBackdrop` (or equivalent dual `Backdrop`). The island MUST NOT be a descendant of that `layerBackdrop` or the outer bar's layer source. Solution B MUST use Haze and MUST NOT fake Solution C.

#### Scenario: No self-sample

- **WHEN** Solution C is on and the island draws
- **THEN** the island MUST NOT sample a LayerBackdrop that contains the island node

### Requirement: Island glow is clipped to island shape

HDR/SDR press glow for the island MUST use the island bounds as `shapeMask`. Glow MUST NOT be sized from the full outer bar. The system MUST NOT shrink glow to reveal neighboring labels.

#### Scenario: Neighbors stay visible beside island

- **WHEN** the island slides between tabs with glow active
- **THEN** unselected tab labels beside the island MUST remain visible outside the island outline

### Requirement: Playing shows a mini-player bead

播放器装着一集时，手机底岛左边和横屏竖向底岛的上端 MUST 各有一颗迷你播放器，暂停时也 MUST 仍显示，图标改为播放。它 MUST 显示进度环。离开文章所在的窗格或切到别的栏目时，MUST NOT 因窗格失活把这一集淡出暂停。MUST NOT 另做一条底部播放条。MUST NOT 增加光球、栏目段沉下去、下滑收成当前栏目或角标。岛的拖动吸附、光晕尺寸和玻璃 MUST 保持不变。这一颗 MUST 使用与底岛相同的玻璃，MUST NOT 再加一层模糊，也 MUST NOT 画进底岛玻璃层里面。

播放器里没有节目、且不在停止后的 3 秒倒计时中时，这一颗 MUST 消失。双击停止后的 3 秒内，即使播放器里已经没有节目，这一颗 MUST 仍显示，并用进度环展示剩余时间。3 秒结束 MUST 隐藏。倒计时期间这一集被换掉或播放器被清掉时，倒计时 MUST 结束并隐藏。

#### Scenario: Bead appears while an episode is loaded

- **WHEN** 播放器装着一集，包括暂停
- **THEN** 手机底岛左边 MUST 出现迷你播放器
- **AND** 横屏竖向底岛的上端 MUST 也出现这一颗

#### Scenario: Bead hides when nothing is loaded

- **WHEN** 播放停止，播放器里没有节目，且不在停止后的 3 秒倒计时中
- **THEN** 迷你播放器 MUST 消失

#### Scenario: Bead stays for the stop countdown

- **WHEN** 用户双击迷你播放器停止播放
- **THEN** 这一颗 MUST 再显示 3 秒
- **AND** 进度环 MUST 随这 3 秒走完
- **AND** 3 秒后 MUST 隐藏

#### Scenario: Leaving the article does not pause playback

- **WHEN** 文章里的一集正在播放，用户离开这篇文章或切到别的栏目
- **THEN** 这一集 MUST NOT 被淡出暂停
- **AND** 迷你播放器 MUST 仍在

### Requirement: Bead uses the same press chrome as buttons

迷你播放器 MUST 使用与统一按钮相同的按压、拖拽、形变、位移、点击光晕和松手消散。按下时形变和光晕 MUST 立即开始。系统 MUST NOT 只做一次放大来代替这套反馈，也 MUST NOT 为这一颗另挂弹出层或另写一套阴影。

#### Scenario: Press shows button chrome

- **WHEN** 用户按下迷你播放器
- **THEN** 圆 MUST 出现与统一按钮相同的形变、位移和光晕
- **AND** 松手后光晕 MUST 按统一按钮的方式消散

### Requirement: Bead edge light matches the island plate

迷你播放器 MUST 有上下内缘光，外观与底岛外条现有的上下内缘光一致。系统 MUST NOT 恢复邻居之间的内缘光或融球。系统 MUST NOT 为了这圈光把圆放进玻璃层，也 MUST NOT 砍掉岛自己的光晕。

#### Scenario: Edge light is the plate kind

- **WHEN** 迷你播放器可见
- **THEN** 圆的上沿和下沿 MUST 有与底岛外条相同的内缘光
- **AND** 相邻控件之间 MUST NOT 出现融球或邻居内缘光

### Requirement: Bead follows the plate it sits beside

手机上，底岛外条按压缩放时，迷你播放器 MUST 只按底板左缘的平移跟着动，以保住和底板的固定间距。播放器自身 MUST NOT 跟着滑块或外条缩放。底岛玻璃层上原有的按压缩放 MUST 留在玻璃层，MUST NOT 为了播放器被拆掉。横屏上，播放器在竖岛上端；竖岛按压缩放时，播放器 MUST 只按竖岛上缘的平移跟着动，间距保持不变，自身 MUST NOT 缩放。圆 MUST NOT 被拖到屏幕任意位置，也 MUST NOT 画进玻璃层里面。

#### Scenario: Portrait plate motion moves the bead

- **WHEN** 手机底岛外条在按压中缩放，左缘因此挪动
- **THEN** 旁边的迷你播放器 MUST 只按左缘的平移跟着动，间距保持不变
- **AND** 圆自身 MUST NOT 缩放
- **AND** 圆 MUST 仍在玻璃层外面

#### Scenario: Landscape vertical island motion moves the bead

- **WHEN** 横屏竖向底岛在按压中缩放，上缘因此挪动
- **THEN** 上端的迷你播放器 MUST 只按上缘的平移跟着动，间距保持不变
- **AND** 圆自身 MUST NOT 缩放

### Requirement: Bead gestures have one priority

迷你播放器的单击、双击、长按和拖拽 MUST 由同一处判定，优先级如下：拖拽超过阈值时只跟着外条动，不打开全页；时限内的第二下是双击停止，并取消尚未生效的单击；按住超过长按时限且没有形成拖拽时打开全页；否则单击在双击等待结束后切换播放或暂停。单击因此会晚一拍。系统 MUST 接受这一拍，MUST NOT 让单击在第二下可能到来之前就切换播放。

停止后的 3 秒内，单击 MUST 取消停止并回到播放或暂停。这 3 秒内长按 MUST 仍打开全页。

#### Scenario: Single tap toggles after the double-tap window

- **WHEN** 用户只点一下迷你播放器，并在双击时限内没有第二下
- **THEN** 播放或暂停 MUST 在这个时限结束后切换
- **AND** 全页 MUST NOT 因此打开

#### Scenario: Double tap stops and starts the countdown

- **WHEN** 用户在时限内点第二下
- **THEN** 播放 MUST 先暂停并进入 3 秒倒计时，圆环走完且消失动画结束之后才真正停止
- **AND** 倒计时开始时 MUST NOT 先调用会让之后无法再播放的停止
- **AND** 第一下 MUST NOT 再去切换播放或暂停

#### Scenario: Long press opens the full player

- **WHEN** 用户按住超过长按时限，且手指没有形成拖拽
- **THEN** 播客全页 MUST 从这一颗打开
- **AND** 这一下 MUST NOT 再执行单击的播放切换

#### Scenario: Drag follows the plate and does not open

- **WHEN** 用户按住并拖过拖拽阈值
- **THEN** 圆 MUST 只跟着外条已有的形变移动
- **AND** 全页 MUST NOT 打开

#### Scenario: Tap during countdown cancels the stop

- **WHEN** 停止后的 3 秒内用户再单击一次
- **THEN** 停止倒计时 MUST 取消
- **AND** 播放 MUST 回到播放或暂停，而不是保持停止

### Requirement: Landscape vertical island rests 32dp above the bottom

横屏竖向底岛和其上方的迷你播放器 MUST 作为一组贴着屏幕底边排布，岛的下沿 MUST 离屏幕底边 32dp。按压放大时岛 MUST 可以越过这 32dp，MUST NOT 被裁切。迷你播放器出现和消失时 MUST 在岛上方长出和收起，岛自身 MUST NOT 为播放器挪位置。

#### Scenario: Island stays put while the bead appears

- **WHEN** 横屏播放器装上一集，迷你播放器在竖岛上方出现
- **THEN** 竖岛 MUST 仍离屏幕底边 32dp
- **AND** 迷你播放器 MUST 出现在岛的上方

### Requirement: Vertical island length uses the portrait width rule

竖向底岛的长度 MUST 使用竖屏底岛宽度的同一套算法：两端留白至少 16dp；岛未达到最窄时留白可以大于 96dp；96dp 只在岛已经最窄时作为封顶。每一格 MUST NOT 小于迷你播放器的直径。

#### Scenario: Wide landscape screen

- **WHEN** 竖向可用高度足以让岛保持在最宽槽宽
- **THEN** 两端留白 MUST 大于把岛拉满后的最小留白
- **AND** MUST NOT 被 96dp 截断

### Requirement: Tab options dodge the camera inside their own slot

竖向底岛的玻璃、按下光晕和选中滑块 MUST 保持连续，MUST NOT 为了避开摄像头被拆成上下两截。只有选项 TAB 的图标和文字 MUST 在自己那一格内移开摄像头挖孔；挪不出挖孔时 MUST 保持原位，MUST NOT 挪出本格（滑块采样的是格内那一份，挪出去会出现两套字）。竖向可用高度低于 480dp 时 MUST NOT 做这一避让。

#### Scenario: Tabs dodge the camera

- **WHEN** 横屏左侧有摄像头挖孔，竖向可用高度不低于 480dp，且某一格的图标和文字与挖孔重叠
- **THEN** 该格的图标和文字 MUST 在本格内移开挖孔
- **AND** 岛的玻璃、光晕和滑块 MUST 仍连成一块

#### Scenario: Short landscape does not dodge

- **WHEN** 竖向可用高度低于 480dp
- **THEN** 选项的图标和文字 MUST 留在各自格子的中心

### Requirement: 三个栏目显示名为聚光、听见、书房

底栏三个栏目的用户可见名称 MUST 分别为聚光、听见、书房。横屏竖向底岛 MUST 使用同一套名称，MUST NOT 另画一列栏目。凡是指这三个栏目的界面文案和命令说明 MUST 使用这三个名称。路由标识 MUST 仍为 home、podcast、settings。每个栏目的选中图标和未选中图标 MUST 一起更新；没有合适的标准图标时 MUST 自绘。底岛的拖动、玻璃配方、采样方式和光晕尺寸 MUST 保持不变。图标 MUST 用矢量，MUST NOT 新建着色器，MUST NOT 改着色器缓存和来源 logo 缓存。

#### Scenario: 竖屏底栏显示新名称

- **WHEN** 用户查看竖屏底栏
- **THEN** 三个栏目 MUST 显示为聚光、听见、书房

#### Scenario: 横屏用同一套名称

- **WHEN** 用户查看横屏左侧竖向底岛
- **THEN** 栏目名称 MUST 与竖屏相同
- **AND** 系统 MUST NOT 另画一列栏目
