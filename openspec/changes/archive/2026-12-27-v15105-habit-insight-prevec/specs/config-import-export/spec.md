## ADDED Requirements

### Requirement: 阅读洞察子集随画像同一份数据导入导出

个人配置导出 MUST 带上阅读洞察子集，作为画像数据的一部分。导入 MUST 把洞察子集写回同一份画像数据。旧包没有洞察子集时 MUST 保留本机已有洞察子集。`CONFIG_VERSION` MUST 保持 1。

#### Scenario: 导出含阅读洞察子集

- **WHEN** 本机已有阅读洞察并导出个人配置
- **THEN** 导出文件 MUST 包含阅读洞察子集

#### Scenario: 导入写回画像

- **WHEN** 用户导入一份带阅读洞察子集的配置
- **THEN** 习惯页和书房摘要 MUST 能读到导入后的洞察

#### Scenario: 旧包不覆盖本机洞察

- **WHEN** 用户导入一份没有阅读洞察子集的旧配置
- **THEN** 本机阅读洞察子集 MUST 保持不变
