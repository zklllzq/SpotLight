## ADDED Requirements

### Requirement: 书房主列表订阅本页 ViewModel

书房主列表 MUST 新建并只订阅本页 ViewModel。使用时长和习惯摘要卡数据 MUST 经该 ViewModel。MUST NOT 在书房主列表 Screen 里直接读写应用容器里的存储或仓库。

#### Scenario: 书房主列表组合

- **WHEN** 书房主列表组合
- **THEN** 使用时长和摘要卡 MUST 经书房本页 ViewModel
- **AND** Screen MUST NOT 直接读取应用容器里的时长存储或画像仓库
