## ADDED Requirements

### Requirement: Mini-player progress stays off the HDR layer

迷你播放器进度环里，还没播放的部分 MUST 比改动前更淡。已经播放的部分 MUST 使用普通主题色，MUST NOT 画进高动态层。真机看过之后，进度环的高动态效果已拿掉。系统 MUST NOT 为进度环再加一层高动态，也 MUST NOT 把主窗口改成高动态。未播放部分的减淡 MUST 仍然减淡。

停止后的 3 秒倒计时，进度环 MUST 改用错误色（与播客全页停止按钮同一类颜色）。圆内的停止图标 MUST 保持与播放、暂停相同的前景色，MUST NOT 改成红色。

#### Scenario: Played arc is ordinary theme color

- **WHEN** 迷你播放器正在显示播放进度
- **THEN** 已播放弧 MUST 为普通主题色
- **AND** 未播放弧 MUST 更淡
- **AND** 画面上 MUST NOT 因此多出高动态绘制

#### Scenario: Stop countdown ring uses the stop color

- **WHEN** 双击停止后的 3 秒倒计时正在走
- **THEN** 进度环 MUST 使用错误色
- **AND** 圆内图标 MUST 仍是与播放、暂停相同的前景色

#### Scenario: The existing HDR layer is not used for the ring

- **WHEN** 迷你播放器画出进度环或停止倒计时环
- **THEN** 它 MUST NOT 登记到高动态光晕层
- **AND** 系统 MUST NOT 新增高动态表面、采样源或常驻绘制层

### Requirement: Mini-player chrome adds no glass sample

迷你播放器的按压、缘光和进度环 MUST NOT 新增模糊或液态玻璃的采样层。圆 MUST 继续留在底岛玻璃层外面，并继续使用底岛现有的采样。上下缘光 MUST 只作为现有外条缘光的附加装饰，MUST NOT 自建着色器或新的采样源。

#### Scenario: No new sample source

- **WHEN** 迷你播放器显示按压光晕、上下缘光或进度环
- **THEN** 模糊和液态玻璃的采样层数量 MUST 与改动前相同
- **AND** 高动态绘制层数量 MUST 仍是现有的一层
