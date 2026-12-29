# podcast-cloud-doubao Specification

## Purpose
定义 AI 播客在「始终使用云端」时只走豆包播客大模型：由该模型同时产出稿子和音频，不再另选文本模型写稿。

## Requirements

### Requirement: 始终云端只使用豆包播客大模型

AI 播客设置为始终使用云端时，可选云端模型 MUST 只有豆包播客大模型，并且 MUST 默认选中它。生成 MUST 由该模型同时产出稿子和音频。该模式下 MUST NOT 再提供或调用单独的文本模型来写稿。

#### Scenario: 菜单只有豆包播客大模型

- **WHEN** 用户把 AI 播客设为始终使用云端并打开云端模型选择
- **THEN** 列表里 MUST 只有豆包播客大模型
- **AND** 它 MUST 处于选中状态

#### Scenario: 生成同时得到稿子和音频

- **WHEN** 用户在始终云端下生成一则播客
- **THEN** 稿子和音频 MUST 都来自豆包播客大模型
- **AND** MUST NOT 先用另一个文本模型写稿再交给语音合成

### Requirement: 火山私人字段只认用户保存的一套

火山播客使用的 API Key、应用编号、访问密钥和实例号 MUST 只来自用户在设置中保存的值。系统 MUST NOT 在源码或构建配置中写入这些字段的默认值。用户未保存时 MUST NOT 回退内置值。资源号 MUST 保持为播客语音合成的固定服务号。文档要求的固定 App-Key MUST 留在代码中，MUST NOT 进入设置。设置中 MUST NOT 再提供把上述私人字段恢复为内置值的按钮。保存时 MUST 把这四个私人字段作为一整套写入历史。删除历史 MUST 删除一整套，MUST NOT 按单个字段各记一条历史。

#### Scenario: 未保存时不使用内置私人值

- **WHEN** 用户没有保存火山 API Key、应用编号、访问密钥或实例号
- **THEN** 系统 MUST NOT 用构建配置或源码里的私人默认值去调用

#### Scenario: 历史按一整套记录

- **WHEN** 用户保存一组火山 API Key、应用编号、访问密钥和实例号
- **THEN** 历史中 MUST 新增这一整套
- **AND** MUST NOT 为每个字段单独增加一条历史

### Requirement: 未配置密钥用类型化失败表达

未配置云端密钥时，系统 MUST 用类型化异常表达（如 `CloudCredentialMissingException`），任务标签 MUST 显示「未配置密钥」。火山账号 MUST 在 API Key、应用编号、访问密钥和实例号四项齐全时才算可用。

#### Scenario: 缺一项即不可用

- **WHEN** 火山四项私人字段缺少任意一项
- **THEN** 播客云端调用 MUST 不可用
- **AND** MUST 以未配置密钥类失败呈现，不得静默回退内置值
