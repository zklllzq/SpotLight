## ADDED Requirements

### Requirement: 三个栏目显示名为聚光、听见、书房

底栏三个栏目的用户可见名称 MUST 分别为聚光、听见、书房。横屏竖向底岛 MUST 使用同一套名称，MUST NOT 另画一列栏目。凡是指这三个栏目的界面文案和命令说明 MUST 使用这三个名称。路由标识 MUST 仍为 home、podcast、settings。每个栏目的选中图标和未选中图标 MUST 一起更新；没有合适的标准图标时 MUST 自绘。底岛的拖动、玻璃配方、采样方式和光晕尺寸 MUST 保持不变。图标 MUST 用矢量，MUST NOT 新建着色器，MUST NOT 改着色器缓存和来源 logo 缓存。

#### Scenario: 竖屏底栏显示新名称

- **WHEN** 用户查看竖屏底栏
- **THEN** 三个栏目 MUST 显示为聚光、听见、书房

#### Scenario: 横屏用同一套名称

- **WHEN** 用户查看横屏左侧竖向底岛
- **THEN** 栏目名称 MUST 与竖屏相同
- **AND** 系统 MUST NOT 另画一列栏目
