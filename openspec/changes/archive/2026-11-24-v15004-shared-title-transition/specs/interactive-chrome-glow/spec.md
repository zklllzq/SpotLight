## ADDED Requirements

### Requirement: Return glow fades with child content

从子页返回父级时，子页上的按压光晕，包括更亮的那一层，MUST 跟着子页内容一起变淡。返回 MUST NOT 为等光晕结束而推迟。平时随便点一下、并不因此返回的光晕，时长 MUST 保持原样，MUST NOT 被这次改短。进入下一级的既有消散要求保持不变。系统 MUST NOT 为了让光晕变淡而把松手状态拨回按压，也 MUST NOT 关掉模糊或按压形变。

#### Scenario: Back does not wait for glow

- **WHEN** 用户在子页上点过带光晕的控件后返回
- **THEN** 返回动画 MUST 立即开始
- **AND** 光晕 MUST 与子页内容的渐隐一起变淡，而不是在返回开始前单独播完

#### Scenario: Brighter glow layer follows the fade

- **WHEN** 返回时更亮的那层光晕还在
- **THEN** 这层 MUST 与页面内容一起变淡
- **AND** MUST NOT 在内容已经淡掉之后仍单独留在画面上

#### Scenario: Ordinary press duration stays

- **WHEN** 用户只是点一下按钮或标签，并不因此返回
- **THEN** 光晕消散时长 MUST 与改动前相同
