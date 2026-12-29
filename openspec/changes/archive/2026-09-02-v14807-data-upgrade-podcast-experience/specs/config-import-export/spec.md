## ADDED Requirements

### Requirement: Podcast BGM volume round-trips as an optional field

个人配置导出 MUST 包含播客 BGM 百分比。导入字段 MUST 为可选；旧配置缺少该字段时 MUST 保留设备当前值。导入值 MUST 归一到0%～30%，默认值仍为15%。`CONFIG_VERSION` MUST 保持1。

#### Scenario: Export BGM volume
- **WHEN** 用户把播客 BGM 比例设为20%并导出配置
- **THEN** 导出数据 MUST 包含20%的播客 BGM比例

#### Scenario: Import BGM volume
- **WHEN** 用户导入包含10% BGM比例的配置
- **THEN** 播客设置 MUST 更新为10%
- **AND** 正在播放的符合资格播客 MUST 平滑应用该值

#### Scenario: Legacy import without BGM field
- **WHEN** 用户导入14807以前、不含 BGM比例的配置
- **THEN** 导入 MUST 成功
- **AND** 设备当前 BGM比例 MUST 保持不变

#### Scenario: Imported value is out of range
- **WHEN** 导入值低于0%或高于30%
- **THEN** 系统 MUST 将其归一到合法范围
