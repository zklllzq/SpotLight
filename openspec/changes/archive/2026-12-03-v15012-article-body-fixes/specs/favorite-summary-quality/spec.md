## ADDED Requirements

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
