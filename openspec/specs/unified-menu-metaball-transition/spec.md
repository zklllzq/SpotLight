# unified-menu-metaball-transition

## Purpose

`UnifiedMenu` 落点与缩放原点的全站唯一决策。v14713 交付四象限对齐；按钮↔菜单融球桥与 spring 出入场**未做**，STOP_5 已关闭，本 spec **不**要求绘制融球桥。

## Requirements

### Requirement: 四象限对齐全站唯一决策函数

系统 SHALL 提供唯一函数 `resolveMenuCornerAlignment(anchorRect, menuSize, windowSize, insets)`，按菜单实际落点所在屏幕象限返回左上 / 右上 / 左下 / 右下角对齐，并据此推导 `TransformOrigin` 供缩放使用。`UnifiedMenu` 的 `popupAlignment` 入参 SHALL 从公开 API 移除，call site MUST NOT 传入对齐值。系统 MUST NOT 按 Screen 分叉 overlay 或 anchor 逻辑（mem-049）。

本需求 **不** 要求菜单从触发按钮的按压形变中生长，也 **不** 要求按钮与菜单之间绘制融球桥。

#### Scenario: 左上象限对齐

- **WHEN** 菜单落点位于窗口左上象限
- **THEN** 按钮与菜单 SHALL 按左上角对齐
- **AND** `TransformOrigin` SHALL 取左上

#### Scenario: 右下象限对齐

- **WHEN** 菜单落点位于窗口右下象限
- **THEN** 按钮与菜单 SHALL 按右下角对齐
- **AND** `TransformOrigin` SHALL 取右下

#### Scenario: call site 不得覆盖

- **WHEN** 检查全部 `UnifiedMenu` 调用点
- **THEN** MUST NOT 存在传入对齐参数的调用
- **AND** 单测 SHALL 断言 `popupAlignment` 不在公开参数列表中

#### Scenario: 不按 Screen 分叉

- **WHEN** 不同 Screen（首页 / 文章页 / 播客 / 设置）触发 `UnifiedMenu`
- **THEN** 全部 SHALL 走同一 `resolveMenuCornerAlignment` 管线，MUST NOT 出现按 Screen 判断的分支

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
