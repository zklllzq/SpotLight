## ADDED Requirements

### Requirement: 14905 declares inbox merge and ignore storage

版本 14905（1.4.9.05）MUST 在迁移清单中声明本版持久化变化：inbox triage 增加用户合并规则与已忽略骤增话题名，且这两键进入配置导入导出。升级计划 MUST 登记 `inbox_triage_merge_ignore_v14905`。inspect MUST 认定缺键为合法空规则，MUST NOT 改写已有分流快照，MUST NOT 为补空规则整表刷库。

#### Scenario: Adjacent upgrade 14904 to 14905

- **WHEN** 用户从 14904 覆盖安装到 14905
- **THEN** 计划 MUST 合并 14905 的合并/忽略存储步骤
- **AND** 已有分流快照与列表模式 MUST 原样保留
- **AND** 磁盘上没有合并/忽略键时 MUST 当作空规则

#### Scenario: Fresh 14905 install

- **WHEN** 新安装直接进入 14905
- **THEN** 系统 MUST 建立 14905 基线
- **AND** 合并与忽略 MUST 都按空规则对待，直到用户改过后落盘
