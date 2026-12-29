## ADDED Requirements

### Requirement: 异常组资讯画在证据链里且冷启动不截断

异常组资讯 MUST 画在证据链里，不得再用旧的异常组卡片主体冒充。旧异常组在冷启动时 MUST 完整保留，MUST NOT 截断成员。证据链时间轴 MUST 随卡片数伸缩。

#### Scenario: 证据链展示异常成员

- **WHEN** 首页 AI 分流存在异常组
- **THEN** 异常组资讯 MUST 出现在证据链中
- **AND** 冷启动后该异常组成员 MUST 仍完整

### Requirement: 云端分流整批空响应视为整次失败

每一批云端分流都没有回内容时，整次分流 MUST 失败，MUST NOT 用本地启发式冒充分流结果。单批失败时仍可用启发式补齐其余批次。

#### Scenario: 全部云端批次空

- **WHEN** 本轮所有云端分流批次都没有可用内容
- **THEN** 整次分流 MUST 记为失败
- **AND** MUST NOT 用纯本地启发式写成一次成功分流

#### Scenario: 单批失败可启发式补齐

- **WHEN** 某一批云端失败，其它批次有内容
- **THEN** 系统 MAY 用启发式补齐失败批次
- **AND** MUST NOT 因此把整次标成「全部云端空响应失败」
