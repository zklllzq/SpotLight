## ADDED Requirements

### Requirement: 画像不感兴趣主题剔除 RSS 源名

AI 画像的不感兴趣主题 SHALL 以用户选择的类型与手动输入为主；RSS 订阅名 SHALL NOT 作为主题进入画像；历史画像中的 RSS 源名 SHALL 在清理流程中剔除。

#### Scenario: 画像主题无 RSS 源名

- **WHEN** 画像生成或刷新后查看不感兴趣主题
- **THEN** 主题列表不含任何 RSS 订阅名
