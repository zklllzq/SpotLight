# unified-button-state-morph Specification

## Purpose
胶囊按钮和圆形按钮在原文案、进行中、结果之间过渡。进行中沿用现有加载参数。按钮不拥有业务成败。

## Requirements

### Requirement: 按钮状态过渡不新增所有者

胶囊按钮和圆形按钮 MUST 能在原文案、进行中、结果三种外观之间过渡。进行中 MUST 使用现有的加载参数和加载文案。结果 MUST 由调用方传入，按钮 MUST NOT 自行判断任务成功或失败。筛选胶囊，以及正在显示进行中或结果文案时，文字 MUST 整段上下交换。其它文案变化 MUST 保持原有的小幅交换。过渡 MUST NOT 改变命令终点或页面所有者。

#### Scenario: 进入进行中再回到原文案

- **WHEN** 调用方把加载参数从否改成是，之后再改回否
- **THEN** 按钮外观 MUST 经过渡进入进行中，再经过渡回到原文案
- **AND** 按压反馈 MUST 仍走统一交互，MUST NOT 另画一套高亮

#### Scenario: 调用方给出结果

- **WHEN** 调用方传入结果外观
- **THEN** 按钮 MUST 经过渡显示该结果
- **AND** 按钮 MUST NOT 自己发起或结束业务任务
