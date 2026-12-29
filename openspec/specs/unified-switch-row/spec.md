# unified-switch-row Specification

## Purpose
定义「说明文字加内嵌开关」这一行的统一空隙：各页使用同一间距，不单独设置，也不改开关本身或改成右侧按钮那种卡片行。

## Requirements

### Requirement: 开关行使用同一空隙

左文案、副标题或说明与内嵌开关组成的行，说明与开关之间的空隙 MUST 使用同一套间距。各页面 MUST NOT 再自行加上不同的空隙。开关组件的尺寸和手势 MUST NOT 改变。这类行 MUST NOT 改成左侧文案、右侧按钮所用的卡片行。

#### Scenario: AI 播客开关行与其它同类行空隙一致

- **WHEN** 用户查看 AI 播客能力卡上的开关行，以及设置里其它说明加开关的行
- **THEN** 说明与开关之间的空隙 MUST 一致
- **AND** 开关的外观和拨动方式 MUST 与改动前相同
