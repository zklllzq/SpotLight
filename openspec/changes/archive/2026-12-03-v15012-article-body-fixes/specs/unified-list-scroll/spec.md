## ADDED Requirements

### Requirement: Theme change reseeds one frozen home frame

文章盖住首页且首页正在只贴冻结画面时，主题变化 MUST 通过现有的单帧重录闸门再请求一帧。正常滚动时的直接绘制 MUST 保持不变。系统 MUST NOT 改回每帧重录。封面视口预热、列表重组收缩、速览快照、着色器缓存和来源 logo 缓存 MUST NOT 因这一帧重录被改掉。

#### Scenario: Theme change while blitting requests one reseed

- **WHEN** 文章盖住首页，绘制模式是只 blit 冻结画面，用户切换明暗主题
- **THEN** 系统 MUST 再录一帧然后继续 blit
- **AND** MUST NOT 在主题未变时每帧重录

#### Scenario: Normal scroll stays direct draw

- **WHEN** 首页列表在正常滚动，不在冻结窗
- **THEN** 绘制模式 MUST 仍是 DirectDraw
