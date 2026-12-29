## ADDED Requirements

### Requirement: 无生成内容的摘要卡与收起时一样高

摘要卡在没有生成内容时，整张卡的高度 MUST 与同一张卡在已有生成内容且处于收起状态时的高度一致。MUST NOT 只留一条比收起内容区更矮的空带。这次 MUST NOT 给摘要卡加采样层或高动态层，也 MUST NOT 改封面预热和列表重组收缩。

#### Scenario: 空内容与收起同高

- **WHEN** 摘要卡没有生成内容
- **THEN** 整张卡的高度 MUST 等于已有内容且收起时的整张卡高度
