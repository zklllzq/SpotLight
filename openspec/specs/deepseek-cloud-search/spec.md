# deepseek-cloud-search Specification

## Purpose
TBD - created by archiving change v15008-detail-optimizations. Update Purpose after archive.

## Requirements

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

### Requirement: Flash 展示名与接口 ID

新产生的 Flash 展示名 MUST 为「DeepSeek V4.1 Flash」。Flash 的接口 ID MUST 为 `deepseek-flash`。已经保存的能力档位 `deepseek-v4-flash` 在读取时 MUST 被认成 `deepseek-flash`。已经写入推理历史的模型名称 MUST 按存下来的原文展示，MUST NOT 替换成新名字。`deepseek-v4-pro` MUST 保持不变。

#### Scenario: 旧档位仍能用

- **WHEN** 某能力保存的云端模型 ID 仍是 `deepseek-v4-flash`
- **THEN** 系统 MUST 按 `deepseek-flash` 调用
- **AND** 用户看到的名字 MUST 是 DeepSeek V4.1 Flash

#### Scenario: 推理历史保持旧名字

- **WHEN** 一条已完成的推理记录里存着「DeepSeek V4 Flash」
- **THEN** 界面展示 MUST 仍为 DeepSeek V4 Flash
