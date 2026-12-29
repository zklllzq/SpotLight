## ADDED Requirements

### Requirement: 界面显示组与横屏开关 release 化

设置页 HDR 显示开关所在组 SHALL 更名为「界面显示」；直板机横屏开关 SHALL 移入该组并在 release 构建同样生效（存储读取不再被 debug 条件清零）。

#### Scenario: release 横屏开关生效

- **WHEN** release 构建用户在「界面显示」组打开直板机横屏开关
- **THEN** 直板机可旋转进入横屏双栏布局，行为与 debug 一致

#### Scenario: 组标签更新

- **WHEN** 用户查看该设置组
- **THEN** 组标签显示「界面显示」，组内含 HDR 显示与直板机横屏开关（HDR 在上、横屏在下），设置横屏 L2 与竖屏 overlay 两种形态一致；开关行保持 `UnifiedSwitch` 原实现不动
