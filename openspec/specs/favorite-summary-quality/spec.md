# favorite-summary-quality

## Purpose

AI 收藏一句话 100–200 字目标（短句仍收）、标签非法符号黑名单，以及旧标签回扫写回。

## Requirements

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

### Requirement: Empty favorite JSON shell may retry once

On-device favorite one-line generation that returns a syntactically empty JSON shell (`{"摘要":"","标签":[]}` or equivalent empty fields) MUST allow at most one cheap regenerate in the same loaded session. The empty shell MUST NOT unload the model. The retry phase MUST be generation (`生成中（重新生成）`), not a model-load phase. A successful non-empty result MUST NOT schedule another automatic generate.

#### Scenario: First empty shell retries once

- **WHEN** the first favorite generate in a session returns an empty JSON shell
- **THEN** the router MUST run at most one more generate without unloading
- **AND** the visible phase MUST indicate regeneration, not model loading

#### Scenario: Success does not auto-retry

- **WHEN** favorite generate returns a valid non-empty summary
- **THEN** the system MUST NOT enqueue another automatic generate for that item

### Requirement: Parse failure is distinct from empty-shell regenerate

A favorite on-device result that cannot be parsed as a JSON object MUST follow the structured-parse force-unload retry policy. The existing empty JSON shell regenerate (empty fields inside a valid object) MUST remain limited to one cheap regenerate without unload.

#### Scenario: no_json_object is not empty-shell path

- **WHEN** favorite parse fails because no JSON object is present
- **THEN** the system MUST NOT treat that failure as the empty-shell single regenerate path
- **AND** MUST use the structured-parse recovery that force-unloads on retry

### Requirement: Favorite one-line must not carry a word-count tail

收藏一句话在入库、展示和回写的唯一出口 MUST 去掉末尾字数标注（中英文括号内的「字数：数字」或同等英文标注）。提示词 MUST 禁止模型输出字数统计，同时 MUST 仍写明不超过 200 字且尽量不少于 100 字的目标。系统 MUST NOT 为去掉字数而缩短送入模型的正文。已经存好的摘要在读出展示或回写时 MUST 去掉同一尾巴。MUST NOT 为此新增存储格式或迁移步骤。速览原文复用进收藏时，最终入库的 summary MUST 仍为速览原文，MUST NOT 被字数目标回写覆盖。

#### Scenario: New summary drops a trailing count

- **WHEN** 模型返回的一句话以「（字数：199）」或同等末尾字数标注结束
- **THEN** 入库的 summary MUST 不含该标注

#### Scenario: Stored summary drops the tail on display

- **WHEN** 已经存好的收藏一句话末尾带字数标注，并被读出展示或回写
- **THEN** 展示和回写的文本 MUST 不含该标注
- **AND** MUST NOT 新增迁移步骤

#### Scenario: Prompt forbids emitting the count without shortening the body

- **WHEN** 端侧或云端构建收藏一句话 prompt
- **THEN** prompt MUST 禁止输出字数统计
- **AND** 正文截断 MUST 不比本 change 前更短

#### Scenario: Speed-read reuse is not rewritten

- **WHEN** 收藏复用已有速览原文
- **THEN** 入库 summary MUST 为该速览原文
- **AND** MUST NOT 被收藏字数目标改写

### Requirement: PDF favorites summarize the PDF body

收藏的文章是 PDF 时，单篇、补跑和批量收藏摘要 MUST 读 PDF 逐页提取的正文（含 OCR），MUST NOT 回落到 RSS 速览或文章分支，即使正文为空也保留 PDF 身份。正文超过 12000 字时 MUST 按页、段均匀抽取，每段取开头，长文档前后都有覆盖。有未识别页时，入库摘要 MUST 以「仅依据可识别内容（有 N 页未识别）：」开头；模型返回空或只返回标题时 MUST NOT 入库。入库条目 MUST 标记 `fromPdf = true`；旧条目缺省为 false，按需重新读正文生成，MUST NOT 为此回填旧数据。

#### Scenario: Long PDF keeps coverage of later pages

- **WHEN** PDF 正文超过 12000 字
- **THEN** 送入模型的正文 MUST 含后半部分页面的片段
- **AND** 总长 MUST NOT 超过 12000 字

#### Scenario: Partially recognized PDF states the range

- **WHEN** PDF 有 3 页未识别
- **THEN** 入库摘要 MUST 以「仅依据可识别内容（有 3 页未识别）：」开头

