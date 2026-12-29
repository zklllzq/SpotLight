## MODIFIED Requirements

### Requirement: Playing shows a mini-player bead

播放器装着一集时，手机底岛左边和横屏光轨上 MUST 各有一颗迷你播放器，暂停时也 MUST 仍显示，图标改为播放。它 MUST 显示进度环。离开文章所在的窗格或切到别的栏目时，MUST NOT 因窗格失活把这一集淡出暂停。MUST NOT 另做一条底部播放条。MUST NOT 增加光球、栏目段沉下去、下滑收成当前栏目或角标。岛的拖动吸附、光晕尺寸和玻璃 MUST 保持不变。这一颗 MUST 使用与底岛相同的玻璃，MUST NOT 再加一层模糊，也 MUST NOT 画进底岛玻璃层里面。

播放器里没有节目、且不在停止后的 3 秒倒计时中时，这一颗 MUST 消失。双击停止后的 3 秒内，即使播放器里已经没有节目，这一颗 MUST 仍显示，并用进度环展示剩余时间。3 秒结束 MUST 隐藏。倒计时期间这一集被换掉或播放器被清掉时，倒计时 MUST 结束并隐藏。

#### Scenario: Bead appears while an episode is loaded

- **WHEN** 播放器装着一集，包括暂停
- **THEN** 手机底岛左边 MUST 出现迷你播放器
- **AND** 横屏光轨上 MUST 也出现这一颗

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

## ADDED Requirements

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

手机上，底岛外条按压缩放时，迷你播放器 MUST 只按底板左缘的平移跟着动，以保住和底板的固定间距。播放器自身 MUST NOT 跟着滑块或外条缩放。底岛玻璃层上原有的按压缩放 MUST 留在玻璃层，MUST NOT 为了播放器被拆掉。横屏上，这一颗只跟随它所靠的那条已经存在的形变；那条没有形变时，系统 MUST NOT 为它新造一套位移。圆 MUST NOT 被拖到屏幕任意位置。

#### Scenario: Portrait plate motion moves the bead

- **WHEN** 手机底岛外条在按压中缩放，左缘因此挪动
- **THEN** 旁边的迷你播放器 MUST 只按左缘的平移跟着动，间距保持不变
- **AND** 圆自身 MUST NOT 缩放
- **AND** 圆 MUST 仍在玻璃层外面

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
