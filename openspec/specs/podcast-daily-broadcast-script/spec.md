# podcast-daily-broadcast-script Specification

## Purpose
定义每日播客稿件在本版本之后的口播结构：采用新闻联播式的导语、分条重点和收束，并把说话方式改为正式播报。

## Requirements

### Requirement: 每日稿使用联播结构和正式播报

此版本之后新生成的每日播客稿子 MUST 以一句导语开始，接着若干条重点，并以一句收束结束。说话方式 MUST 是正式播报，而不是原有的随意口播。此版本之前已经生成的每日播客 MUST NOT 被改写。

#### Scenario: 新的每日稿有导语、分条和收束

- **WHEN** 用户在此版本之后生成一则每日播客
- **THEN** 稿子 MUST 包含导语、至少一条重点和一句收束
- **AND** 措辞 MUST 是正式播报

#### Scenario: 旧的每日稿保持原样

- **WHEN** 用户播放一则在此版本之前生成的每日播客
- **THEN** 其稿子 MUST 保持生成时的原文
