## ADDED Requirements

### Requirement: 14901 declares no storage changes

版本 14901（1.4.9.01）MUST 在迁移清单中显式声明「无存储变化」。升级计划 MUST NOT 因 14810→14901 而刷新任一用户持久化存储。调试命令通道、观察窗与目录 MUST NOT 引入新的用户数据格式。

#### Scenario: Adjacent upgrade 14810 to 14901

- **WHEN** 用户从 14810 升级到 14901
- **THEN** 计划 MUST 合并 14901 的「无存储变化」声明
- **AND** MUST NOT 执行任何存储迁移步骤

#### Scenario: Fresh 14901 install skips empty rewrite

- **WHEN** 新安装直接进入 14901 且无遗留数据
- **THEN** 系统 MUST 建立 14901 基线
- **AND** MUST NOT 扫描空库或重写未变化存储
