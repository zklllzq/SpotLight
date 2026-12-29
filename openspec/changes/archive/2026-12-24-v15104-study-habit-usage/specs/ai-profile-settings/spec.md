## ADDED Requirements

### Requirement: 重新生成画像时一并生成阅读洞察

用户在我的习惯页重新生成画像时，系统 MUST 在同一条画像任务里生成阅读洞察。关掉 AI 画像后，自动和手动的画像刷新 MUST 一并停止洞察生成。

#### Scenario: 手动重新生成带上洞察

- **WHEN** 用户在我的习惯页触发重新生成
- **THEN** 画像与阅读洞察 MUST 作为同一条任务完成

#### Scenario: 关掉画像后不再生成洞察

- **WHEN** AI 画像能力被关掉
- **THEN** 系统 MUST NOT 再生成阅读洞察
