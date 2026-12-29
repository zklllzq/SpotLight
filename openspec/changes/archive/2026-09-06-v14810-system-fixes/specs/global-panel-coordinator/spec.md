## ADDED Requirements

### Requirement: 统一面板沉浸适配手势导航条

统一面板（GlobalPanel 体系）SHALL 显式处理导航栏 insets：沉浸延伸至手势导航小白条区域或对内容做正确避让，不得把面板底边停在小白条上方形成系统色断层；面板所在 Dialog window 的 edge-to-edge 策略 SHALL 与 Activity 一致。

#### Scenario: 手势导航下面板沉浸

- **WHEN** 手势导航设备打开任意统一面板
- **THEN** 面板背景正确延伸/避让小白条区域，无面板悬在小白条上方的断层

### Requirement: 面板圆角跟随系统曲率

统一面板圆角 SHALL 来自公共屏幕圆角组件：直板机全宽面板四角与屏幕一致；折叠屏大屏/平板上两角与屏幕一致；窄于屏宽的面板底角保持直角（产品已决）。

#### Scenario: 折叠屏大屏上两角对应

- **WHEN** 折叠屏展开态或平板打开面板
- **THEN** 面板上两角曲率与屏幕实际圆角一致

#### Scenario: 窄面板底角直角

- **WHEN** 面板宽度小于屏宽（如平板居中窄面板）
- **THEN** 底角保持直角
