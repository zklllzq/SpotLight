## ADDED Requirements

### Requirement: Favorite one-line length targets

AI 收藏一句话总结的生成目标 SHALL 为至多 200 字（与云端及速览 narrative 对齐）且 prompt 底线 100 字。系统 MUST NOT 因输出短于 100 字而拒收或判失败。系统 MUST NOT 为凑字数截短送入模型的正文。

#### Scenario: Prompt states both bounds

- **WHEN** 端侧或云端构建收藏一句话 prompt
- **THEN** prompt MUST 写明目标不超过 200 字且尽量不少于 100 字

#### Scenario: Short summary is accepted

- **WHEN** 模型返回非空、非垃圾、非仅复述标题且长度小于 100 的一句话
- **THEN** 系统 MUST 收下并落库
- **AND** MUST NOT 仅因长度不足而重试或标记任务失败

#### Scenario: Body is not shortened for the floor

- **WHEN** 构造收藏 prompt
- **THEN** 正文截断策略 MUST 不比本 change 前更短（mem-010）

### Requirement: Favorite tag symbol denylist

收藏标签 MUST NOT 含 `/` 或句读/JSON 结构符（与 `looksLikeFavoriteTag` 及 `ContentOutputGuard` 同一黑名单）。云端与端侧校验 MUST 对齐。

#### Scenario: Slash is rejected on both paths

- **WHEN** 云端或端侧解析出含 `/` 的标签
- **THEN** 该标签 MUST 被丢弃或去掉非法字符后若仍合法才保留

#### Scenario: Guard matches salvage

- **WHEN** 检查 `isValidFavoriteTag` 与 `looksLikeFavoriteTag`
- **THEN** 二者对 `/` 与句读/结构符的判定 MUST 一致

### Requirement: Existing illegal tags are rewritten

已入库标签中的非法字符 SHALL 被去掉，结果写回存储，且所有展示点 MUST 显示规范化后的标签。

#### Scenario: Store and UI stay in sync

- **WHEN** 收藏标签存储中存在含 `/` 的旧标签
- **THEN** 系统 MUST 去掉非法字符并更新该条存储
- **AND** 收藏页、文章页、聚合标签等展示 MUST 使用更新后的值
- **AND** Screen 层 MUST NOT 各自实现第二套过滤
