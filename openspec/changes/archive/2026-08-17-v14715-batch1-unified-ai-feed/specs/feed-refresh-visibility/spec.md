## ADDED Requirements

### Requirement: Collapse window does not replay feed placement

资讯 TAB 中 AI 分流或 AI 摘要卡因横滑切换而自动收起后，系统 MUST NOT 让资讯列表头几张卡片再播放一次额外的列表位移动画。`animateItem` MUST 保留；收起时间窗内 feed 项 placement MUST 被抑制。MUST NOT 用改 padding/行高或改 Lazy key 来消除该动画。

#### Scenario: Vertical scroll after pager collapse

- **WHEN** 用户展开摘要或分流卡后横滑切到其它卡（自动收起），再上下滑动资讯列表
- **THEN** 头几张资讯卡 MUST NOT 再出现一轮额外的 `animateItem` placement
- **AND** 列表项 MUST 仍使用 `animateItem`（placement 可在该窗内为 null）

### Requirement: Cleanup restart first refresh is visible

清理资讯缓存并重启后的首次资讯刷新 MUST 跳过 1 分钟冷却，且成功后 MUST 更新可见列表。

#### Scenario: First refresh after cleanup restart

- **WHEN** 用户在清理重启后第一次点刷新且距上次成功刷新不足 1 分钟
- **THEN** 刷新 MUST 被允许
- **AND** 成功后可见列表 MUST 反映新数据或空列表，MUST NOT 只把更新留到第二次冷启动
