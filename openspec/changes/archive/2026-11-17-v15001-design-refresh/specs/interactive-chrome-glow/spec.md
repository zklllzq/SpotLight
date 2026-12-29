## ADDED Requirements

### Requirement: 选中描边已撤回

可交互标签 MUST NOT 为这次焕新另加选中描边或选中光环。按下和松手 MUST NOT 额外出现光环。现有按压光晕的淡入、峰值和形变 MUST 保持不变。系统 MUST NOT 新增点击光环或松手光环。

#### Scenario: 选中后

- **WHEN** 标签处于选中
- **THEN** 外观 MUST 与这次焕新之前的选中态相同
- **AND** 用户松手后 MUST NOT 再播放一次点击光环或松手光环

#### Scenario: 按压

- **WHEN** 用户按下或松开标签
- **THEN** 按压形变 MUST 与改动前相同
