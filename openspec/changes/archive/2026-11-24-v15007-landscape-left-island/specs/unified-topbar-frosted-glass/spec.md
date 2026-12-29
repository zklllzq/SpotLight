## ADDED Requirements

### Requirement: Landscape parent top plate reaches the screen's left edge

在横屏父子级里，父栏顶部底板 MUST 延伸到屏幕左边缘。顶板里的标题、按钮和其它内容的位置 MUST 保持不变。延伸段 MUST 保持顶板原有强度，只在竖向底岛和迷你播放器的形状上镂空；镂空边缘 MUST 只有 1 像素抗锯齿，MUST NOT 留渐隐过渡带。岛和播放器按压时的拉伸、缩放和位移 MUST 同步体现在镂空形状上。镂空 MUST 做在现有顶板这一层上，经统一的着色器缓存取用，MUST NOT 新增采样层或高动态渲染层。右栏子页的顶板 MUST NOT 越过父子级分割线。

#### Scenario: Parent plate extends left

- **WHEN** 横屏父栏顶板可见
- **THEN** 底板 MUST 铺到屏幕左边缘
- **AND** 顶板内容 MUST 仍停在原来的位置

#### Scenario: Plate is hollow exactly at the island and the bead

- **WHEN** 竖向底岛或迷你播放器可见
- **THEN** 顶板 MUST 在二者形状内为空、形状外为实
- **AND** 边缘 MUST 只有 1 像素抗锯齿，MUST NOT 有渐隐带
- **AND** MUST 仍使用原来的顶板采样，不得新开采样层或高动态层

#### Scenario: Hollow follows the press deformation

- **WHEN** 用户按住竖向底岛或迷你播放器，使其拉伸、缩放或位移
- **THEN** 顶板镂空 MUST 跟着变成同样的形状和位置

#### Scenario: Child top plate stays in its pane

- **WHEN** 右栏子页有自己的顶板
- **THEN** 该顶板 MUST NOT 画过父子级分割线

### Requirement: Under-rail parent content follows the tab switch

横屏父栏伸进左栏带的内容（顶栏筛选行、列表、顶板）在切换 TAB 的换栏动画期间 MUST 跟着父栏一起位移和淡入淡出，MUST NOT 在动画期间被父栏边界裁掉、到位后才出现。实现 MUST 让承载换栏透明度的图层本身向 start 伸出左栏宽度，MUST NOT 为此修改边距、行高或去掉筛选行的伸出。

#### Scenario: Filter row stays visible while switching tabs

- **WHEN** 横屏父栏顶栏的筛选行有一段在左栏带内，用户切换 TAB
- **THEN** 这一段 MUST 在整个换栏动画中跟着父栏移动和淡入淡出
- **AND** MUST NOT 在动画期间消失
