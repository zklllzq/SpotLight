## ADDED Requirements

### Requirement: 使用时长随配置导入导出

个人配置导出 MUST 带上累计使用时长。导入文件里有时长时，MUST 与本机已有时长叠加。导入文件里没有时长时，MUST 保留本机时长。

#### Scenario: 导入有时长则叠加

- **WHEN** 用户导入一份带使用时长的配置，且本机已有时长
- **THEN** 导入后的使用时长 MUST 等于本机原时长加上文件里的时长

#### Scenario: 导入无时长则保留本机

- **WHEN** 用户导入一份没有使用时长字段的旧配置
- **THEN** 本机使用时长 MUST 保持不变

### Requirement: 不感兴趣独立向量库随配置导入导出

个人配置导出 MUST 带上不感兴趣独立向量库的全部条目，字段与主库收藏向量分开。导入 MUST 把这些条目写回不感兴趣向量库，MUST NOT 写入主向量库。旧包没有该字段时 MUST 保留本机不感兴趣向量库。`CONFIG_VERSION` MUST 保持 1。

#### Scenario: 导出含不感兴趣向量

- **WHEN** 本机不感兴趣向量库里已有向量并导出个人配置
- **THEN** 导出文件 MUST 包含 `not_interested_vector_store_entries`

#### Scenario: 导入写回不感兴趣库

- **WHEN** 用户导入一份带不感兴趣向量条目的配置
- **THEN** 这些向量 MUST 出现在不感兴趣向量库
- **AND** MUST NOT 仅因为这次导入被写进主向量库

#### Scenario: 旧包不覆盖本机不感兴趣向量

- **WHEN** 用户导入一份没有不感兴趣向量字段的旧配置
- **THEN** 本机不感兴趣向量库 MUST 保持不变
