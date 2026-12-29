# summary-card-generation-states Specification

## Purpose
Summary card button states distinguish queue waiting from active generation, reusing the unified hourglass spin used by pull-refresh waiting.

## Requirements

### Requirement: Queued summary shows waiting for prior task

When a summary task is queued and has not obtained the generation lease, the summary card MUST show waiting copy for prior tasks and MUST show a rotating hourglass from the unified icon store using the shared pull-refresh spin degrees. It MUST NOT show generating copy or the capsule circular progress for that waiting state. When generation has started, the card MAY show generating copy.

#### Scenario: Queued is waiting not generating

- **WHEN** daily, weekly, or favorite summary is queued without an active generation lease
- **THEN** the button MUST show waiting-for-prior-task wording
- **AND** MUST use the unified hourglass with shared spin degrees
- **AND** MUST NOT show generating wording for that waiting state

### Requirement: Closing follow-up waits like the main task

日报、周报和展望摘要的收尾补全（补每日收尾、补展望或总结段）作为独立任务排队时，摘要卡 MUST 按补全任务号同样判定等待：补全排在别的任务后面时 MUST 显示等待前序任务，MUST NOT 显示生成中。等待判定 MUST 与前台租约门禁同源（只读判断前面是否有同车道持有者），任务进出、后端或依赖阶段变化时重判；独立车道和搜索任务 MUST NOT 让摘要卡显示等待。主任务重新绑定时 MUST 清掉该类摘要的补全任务号。

#### Scenario: Follow-up behind another task shows waiting

- **WHEN** 日报正文已生成，收尾补全排在另一个同车道任务之后
- **THEN** 摘要卡 MUST 显示等待前序任务

#### Scenario: Independent lane does not cause waiting

- **WHEN** 只有独立车道或搜索任务在运行
- **THEN** 摘要卡 MUST NOT 显示等待

