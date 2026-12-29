## ADDED Requirements

### Requirement: 书房和习惯页经本页 ViewModel 读画像里的洞察子集

书房主列表和我的习惯页 MUST 只订阅本页 ViewModel。洞察周期快照 MUST 从画像存储经该 ViewModel 读出。MUST NOT 再订独立洞察库。Screen MUST NOT 直接读取应用容器里的洞察或画像存储。

#### Scenario: 书房摘要从画像读本周洞察

- **WHEN** 书房摘要卡展示本周读过、平均深度、盲点和主题占比
- **THEN** 这些数字 MUST 经书房本页 ViewModel 从画像存储读出
- **AND** MUST NOT 再走独立洞察库

#### Scenario: 习惯页洞察从画像读

- **WHEN** 用户打开我的习惯页并切换周期
- **THEN** 洞察内容 MUST 经习惯页 ViewModel 从画像存储读出
- **AND** Screen MUST NOT 直接读取应用容器

### Requirement: 书房摘要卡顶部小字写本周我的习惯

书房摘要卡顶部小字 MUST 写「本周我的习惯」。MUST NOT 再写 AI 画像或阅读洞察。

#### Scenario: 打开书房看到摘要卡小字

- **WHEN** 用户打开书房且摘要卡已有本周洞察
- **THEN** 摘要卡顶部小字 MUST 是「本周我的习惯」
