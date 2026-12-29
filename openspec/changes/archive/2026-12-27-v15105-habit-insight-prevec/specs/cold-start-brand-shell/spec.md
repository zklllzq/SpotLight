## ADDED Requirements

### Requirement: 15105 insight merge uses the existing database upgrade page

覆盖安装到 15105 且升级计划包含待迁的阅读洞察快照时，应用 MUST 使用现成的无卡片全屏数据库升级页展示真实进度。MUST NOT 另做升级弹窗、卡片或玻璃面板。检查阶段发现没有待迁数据时 MUST NOT 展示该升级页，MUST NOT 为凑进度人为延迟启动。

#### Scenario: Pending insight merge shows upgrade page

- **WHEN** 从仍有独立洞察库的旧版本覆盖安装到 15105，且本次计划含洞察并库步骤
- **THEN** 升级页 MUST 从 0% 显示真实进度
- **AND** MUST 显示当前阶段及可用的处理数量

#### Scenario: No pending insight merge hides upgrade page

- **WHEN** 15105 冷启动检查后所有候选步骤均可跳过
- **THEN** 系统 MUST NOT 展示数据库升级页
