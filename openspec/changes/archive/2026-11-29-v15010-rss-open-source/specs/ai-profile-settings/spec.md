## ADDED Requirements

### Requirement: 缺端侧模型或云端密钥时自动纠偏运行方式

端侧模型未就绪或云端密钥缺失时，进程 MUST 自动纠偏相关能力的运行方式。设置页 MUST 提示缺什么，MUST NOT 静默保持不可用的选择。

#### Scenario: 缺密钥时提示

- **WHEN** 某能力依赖云端且用户未配置可用密钥
- **THEN** 系统 MUST 纠偏该能力运行方式
- **AND** 设置页 MUST 说明缺少密钥
