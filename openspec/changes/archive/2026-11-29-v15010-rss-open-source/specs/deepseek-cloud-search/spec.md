## MODIFIED Requirements

### Requirement: 联网搜索只走 DeepSeek Search 与 Fetch

联网搜索开关打开时，检索 MUST 调用 DeepSeek 的 Search 与 Fetch。博查和 Serper 的实现、工厂分支和调用 MUST 删除，MUST NOT 留下空实现或恒不执行的分支。Search 与 Fetch MUST 是业务可调用的公共方法。`LlmTaskRouter` MUST NOT 因此增加搜索流水线，只改为调用该公共方法。Key MUST 只使用用户在云端大模型里保存的 DeepSeek API Key。用户未保存时 MUST NOT 回退任何内置默认密钥，调用 MUST 不可用。每次调用之后 MUST 用现有余额查询更新现有余额展示。构建产物和源码 MUST NOT 包含写死的 DeepSeek 密钥。

#### Scenario: 开关打开时走 DeepSeek

- **WHEN** 联网搜索开关打开，并且业务请求检索，且用户已保存 DeepSeek API Key
- **THEN** 系统 MUST 调用 DeepSeek Search 或 Fetch
- **AND** MUST NOT 调用博查或 Serper

#### Scenario: 未保存密钥

- **WHEN** 用户没有保存 DeepSeek API Key
- **THEN** 系统 MUST NOT 使用内置密钥调用
- **AND** MUST NOT 从构建配置读取一份默认密钥

#### Scenario: 调用后余额更新

- **WHEN** 一次 DeepSeek Search 或 Fetch 调用结束
- **THEN** 系统 MUST 用现有余额查询刷新云端设置里已经在显示的余额
