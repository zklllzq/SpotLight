## ADDED Requirements

### Requirement: Menu selection icons stay readable on glass

统一菜单单选/多选选中 icon 的样式与颜色 SHALL 在毛玻璃与液态玻璃背板上保持可读。实现 MUST 只改前景（icon 样式/tint/可选描边或容器）。MUST NOT 为提高对比而调整 Menu glass scrim、blur、Haze 或 Backdrop 参数。

#### Scenario: Selected icon uses strengthened foreground

- **WHEN** 菜单项被选中（单选或多选）
- **THEN** 选中 icon MUST 使用比本 change 前对比更强的前景样式或颜色
- **AND** `LiquidGlassSolutionCStyle.Menu` 与 Haze scrim 常量 MUST 保持不变

### Requirement: Setting row menu anchors to the value control

`UnifiedMenuSettingRow` 弹出的 `UnifiedMenu` MUST 锚定右侧当前值/箭头区域，MUST NOT 锚定整张卡片左缘。落点仍 MUST 走全站唯一 `resolveMenuCornerAlignment`，call site MUST NOT 传 `popupAlignment` 或用 `popupOffset` 硬凑水平位置。

#### Scenario: Menu opens at the trailing control

- **WHEN** 用户点击设置卡片右侧值区或箭头打开菜单
- **THEN** 菜单 MUST 相对该值区定位
- **AND** MUST NOT 贴在卡片左缘

#### Scenario: Single alignment pipeline

- **WHEN** 检查 SettingRow 的菜单调用
- **THEN** MUST NOT 出现 `popupAlignment` 实参
- **AND** 象限决策 MUST 仍调用唯一对齐函数

### Requirement: Selected tab and rail colors stay readable on glass

竖屏底栏与横屏 Rail 的已选中 icon 与文字颜色 SHALL 在玻璃背板上提高对比。未选中态 MUST 保持亮色模式黑 / 暗色模式白。MUST NOT 修改底栏 hazeSource 树或 BottomBar glass 参数。

#### Scenario: Phone tab and rail share selected color API

- **WHEN** 竖屏 TAB 或横屏 Rail 某项被选中
- **THEN** 其 icon 与文字 MUST 使用加强后的选中色
- **AND** 未选中项 MUST 仍为亮黑或暗白

#### Scenario: Bottom bar glass unchanged

- **WHEN** 检查底栏 chrome
- **THEN** `resolveBottomToolbarChromeHaze` 与 BottomBar 液态参数 MUST 不被本 change 改小或关掉
