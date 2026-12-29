## ADDED Requirements

### Requirement: Dismiss buttons release glow faster and still show it

点弹窗上的按钮让弹窗消失、点面板上的按钮让面板收起时，该按钮的光晕 MUST 使用现成的离开更快一档，并且在收起过程中仍能看见它散完。按钮 MUST NOT 在光晕还没开始散时就被拆掉。关弹窗和收面板 MUST NOT 为了等光晕散完而推迟。点子页返回时，返回按钮的光晕 MUST 仍按平时的 640 毫秒消散，并沉在父栏下面，MUST NOT 被压到大约 220 毫秒。平时随便点一下、并不因此收起页面的光晕，时长 MUST 保持原样。系统 MUST NOT 为了加快而关掉模糊或按压形变。

#### Scenario: Back glow stays the ordinary duration and sits under the parent

- **WHEN** 用户点子页返回按钮，子页开始收起
- **THEN** 返回按钮的光晕 MUST 仍按 640 毫秒消散
- **AND** 这团光晕 MUST 沉在父栏下面

#### Scenario: Dialog dismiss glow is faster

- **WHEN** 用户点弹窗上的按钮，弹窗因此消失
- **THEN** 该按钮的光晕 MUST 比平时点击更快散完
- **AND** 弹窗开始消失时这团光晕 MUST 仍能看见

#### Scenario: Panel dismiss glow is faster

- **WHEN** 用户点面板上的按钮，面板因此收起
- **THEN** 该按钮的光晕 MUST 比平时点击更快散完
- **AND** 面板开始收起时这团光晕 MUST 仍能看见

#### Scenario: Ordinary tap stays the same

- **WHEN** 用户只是点一下按钮，页面、弹窗和面板都不因此收起
- **THEN** 光晕消散时长 MUST 与改动前相同
