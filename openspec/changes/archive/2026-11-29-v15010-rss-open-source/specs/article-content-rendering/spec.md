## ADDED Requirements

### Requirement: 正文行内图按行拆成懒列表项

正文段落和列表里的行内图 MUST 按行拆成懒列表项。屏外 MUST NOT 排版、MUST NOT 解码。视口内 HDR 解码 MUST 优先于屏外预取。

#### Scenario: 屏外不解码行内图

- **WHEN** 行内图所在行不在视口内
- **THEN** 系统 MUST NOT 为该行内图做排版测高外的解码工作
