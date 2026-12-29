## ADDED Requirements

### Requirement: 火山私人字段整套导入导出

个人配置导出 MUST 在用户已保存时包含火山 API Key、应用编号、访问密钥和实例号这一整套。MUST NOT 导出未保存时的内置回退。导入 MUST 按这一整套写回。只改动其中一部分再导入时，历史规则 MUST 与设置页保存同一套的规则一致。

#### Scenario: 已保存的一整套被导出

- **WHEN** 用户已经保存火山 API Key、应用编号、访问密钥和实例号
- **THEN** 导出的个人配置 MUST 包含这四个值

#### Scenario: 未保存不导出内置值

- **WHEN** 用户没有保存这些私人字段
- **THEN** 导出 MUST NOT 写入一份内置默认值
