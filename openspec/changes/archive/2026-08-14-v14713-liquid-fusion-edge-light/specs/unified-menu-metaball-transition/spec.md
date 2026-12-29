## ADDED Requirements

### Requirement: 按钮与菜单融球桥

`UnifiedMenu` 由 `UnifiedButton` / `UnifiedCapsuleButton` / `UnifiedCircleButton` 触发展开或收起时，系统 SHALL 在触发按钮与菜单卡片之间绘制融球颈部桥。桥 SHALL 与菜单出入场进度共享同一驱动值，使形态与缩放同步。桥 SHALL 绘制在 `UnifiedMenuOverlayEntry` 所在的 Activity 级 overlay 层内，z 序位于菜单卡片之下、页面内容之上，MUST NOT 新建独立窗口或第二个 overlay。桥的精确按钮几何 SHALL 经 `InteractiveFieldRegistry` 取得，MUST NOT 由各 call site 传入。

#### Scenario: 展开时生成桥

- **WHEN** 用户点击触发按钮弹出 `UnifiedMenu`
- **THEN** 系统 SHALL 在按钮与菜单之间绘制融球颈部桥
- **AND** 桥的粗细与形态 SHALL 随出场进度连续变化

#### Scenario: 收起时桥回缩

- **WHEN** `UnifiedMenu` 收起
- **THEN** 桥 SHALL 随入场进度反向回缩至消失
- **AND** 桥与菜单卡片 SHALL 使用同一进度值，MUST NOT 各自独立计时

#### Scenario: 桥的 z 序

- **WHEN** 桥与菜单卡片同时可见
- **THEN** 桥 SHALL 渲染于菜单卡片之下、页面内容之上

### Requirement: 菜单出入场改为 spring 驱动

`UnifiedMenu` 的出入场 SHALL 由 tween 改为与 `UnifiedInteractiveChrome` 同源的 spring 体系驱动，缩放与阴影联动 SHALL 保留。

#### Scenario: spring 出场

- **WHEN** `UnifiedMenu` 展开
- **THEN** 缩放与透明度 SHALL 由 spring 驱动，MUST NOT 使用固定时长 tween

#### Scenario: 缩放与阴影联动保留

- **WHEN** 菜单在 spring 出入场过程中
- **THEN** 阴影 SHALL 随缩放联动，视觉层次 SHALL NOT 弱于改造前

### Requirement: 四象限对齐全站唯一决策函数

系统 SHALL 提供唯一函数 `resolveMenuCornerAlignment(anchorRect, menuSize, windowSize, insets)`，按菜单实际落点所在屏幕象限返回左上 / 右上 / 左下 / 右下角对齐，并据此推导 `TransformOrigin` 供缩放与融球桥共享。`UnifiedMenu` 的 `popupAlignment` 入参 SHALL 从公开 API 移除，call site MUST NOT 传入对齐值。系统 MUST NOT 按 Screen 分叉 overlay 或 anchor 逻辑（mem-049）。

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

### Requirement: 桥的背板采样复用菜单角色

融球桥的背板采样 SHALL 复用菜单已有的 `MenuSample` 角色 backdrop，与菜单卡片取同一采样源，MUST NOT 新起采样环。嵌套于 Dialog / Panel 内的菜单 SHALL 沿用 `OverlayCaptureStack` 压栈规则，深度超过 2 时按既有约定降级 TintOnly。桥 MUST NOT 通过关闭 lens 或降低 blur 来消除与菜单卡片的接缝（mem-089）。

#### Scenario: 桥与菜单同源采样

- **WHEN** 方案 C（液态玻璃开）下菜单展开
- **THEN** 桥 SHALL 使用与菜单卡片相同的 `MenuSample` backdrop 源
- **AND** MUST NOT 引入自采样环

#### Scenario: 嵌套深度降级

- **WHEN** 菜单位于嵌套深度超过 2 的 overlay 内
- **THEN** 桥 SHALL 按既有 `OverlayCaptureStack` 约定降级 TintOnly

#### Scenario: 不以关 lens 修接缝

- **WHEN** 桥与菜单卡片交界出现视觉接缝
- **THEN** 修复手段 MUST NOT 为关闭 lens 或降低 blur
