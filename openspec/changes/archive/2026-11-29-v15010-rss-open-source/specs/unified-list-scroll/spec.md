## ADDED Requirements

### Requirement: 回顶圆钮只在玻璃层裁圆

回顶圆钮 MUST 只在玻璃层裁成圆形。阴影层 MUST NOT 裁圆，以免 HDR 验证页等场景出现外切正方形阴影。

#### Scenario: 阴影不被裁成方块外框

- **WHEN** 回顶圆钮显示且带平台阴影
- **THEN** 玻璃层 MUST 圆形裁切
- **AND** 阴影层 MUST NOT 被同样裁成正方形外轮廓
