## ADDED Requirements

### Requirement: 菜单弹簧弹出且不画融球桥

菜单打开 MUST 用弹簧，时长 420ms，菜单项 MUST 错开 28ms 落下。触发按钮在菜单打开期间 MUST 保持点亮。四象限对齐、与屏幕边缘至少 32、归属栏和二级菜单规则 MUST 保持不变。系统 MUST NOT 绘制按钮与菜单之间的融球桥。锁住对齐或时长的测试 MUST 与这次动画在同一批更新，MUST NOT 删掉或放宽成新旧动画都算通过。

#### Scenario: 打开菜单

- **WHEN** 用户打开菜单
- **THEN** 菜单 MUST 从共享角以弹簧展开
- **AND** 触发按钮 MUST 保持点亮
- **AND** 对齐方式和边缘间距 MUST 与改动前相同

#### Scenario: 不画桥

- **WHEN** 菜单处于展开
- **THEN** 按钮和菜单之间 MUST NOT 出现融球桥
