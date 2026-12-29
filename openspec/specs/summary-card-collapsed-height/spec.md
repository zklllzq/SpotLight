# summary-card-collapsed-height Specification

## Purpose
TBD - created by archiving change v15008-detail-optimizations. Update Purpose after archive.

## Requirements

### Requirement: 无生成内容的摘要卡与收起时一样高

摘要卡在没有生成内容时，整张卡的高度 MUST 与同一张卡在已有生成内容且处于收起状态时的高度一致。MUST NOT 只留一条比收起内容区更矮的空带。这次 MUST NOT 给摘要卡加采样层或高动态层，也 MUST NOT 改封面预热和列表重组收缩。

#### Scenario: 空内容与收起同高

- **WHEN** 摘要卡没有生成内容
- **THEN** 整张卡的高度 MUST 等于已有内容且收起时的整张卡高度

### Requirement: 收起按钮与展开按钮距内容区边缘一致

摘要卡内容区展开后的收起按钮，距离内容区底边和右边的间距 MUST 与收起态展开按钮距离内容区顶边和右边的间距相同。系统 MUST NOT 在该间距之外再把收起按钮向右或向下偏移。系统 MUST NOT 为此改摘要卡玻璃来源、采样层或高动态层。

#### Scenario: 展开后的收起按钮

- **WHEN** 摘要卡内容区处于展开状态
- **THEN** 收起按钮距内容区底边和右边的间距 MUST 等于展开按钮距内容区顶边和右边的间距
