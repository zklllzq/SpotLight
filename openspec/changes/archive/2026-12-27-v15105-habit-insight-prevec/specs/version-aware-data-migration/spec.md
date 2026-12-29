## ADDED Requirements

### Requirement: 15105 declares reading insight merge into profile storage

版本 15105（1.5.1.05）MUST 在迁移清单中声明本版持久化变化：阅读洞察周期快照从独立洞察库并进画像同一份物理存储。升级计划 MUST 登记对应迁移步骤。`15105` MUST 接在 `15104` 后面，MUST NOT 跳号。覆盖安装 MUST 走现有版本升级框架，MUST NOT 另写一套升级流程。inspect 发现没有旧洞察库、或已经迁完时 MUST 跳过该步。校验成功前 MUST NOT 清理旧洞察库。不感兴趣向量库 MUST NOT 并进这份画像存储。

#### Scenario: Adjacent upgrade 15104 to 15105

- **WHEN** 用户从 15104 覆盖安装到 15105，且设备上仍有独立洞察库快照
- **THEN** 计划 MUST 合并 15105 的洞察并库步骤
- **AND** 步骤 MUST 把已有周期快照写入画像存储
- **AND** 校验成功后 MUST 去掉独立洞察库入口

#### Scenario: Fresh 15105 install skips empty rewrite

- **WHEN** 新安装直接进入 15105 且没有旧洞察库
- **THEN** 系统 MUST 建立 15105 基线
- **AND** MUST NOT 扫描空库或重写未变化存储

#### Scenario: Already merged skips work

- **WHEN** 覆盖安装后检查发现洞察快照已在画像存储，独立洞察库已不存在
- **THEN** 该步 MUST 跳过
- **AND** MUST NOT 再次全量写回画像
