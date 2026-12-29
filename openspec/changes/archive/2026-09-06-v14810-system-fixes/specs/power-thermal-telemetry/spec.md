## ADDED Requirements

### Requirement: 推理运行时快照写入热控口径

推理任务完成时的运行时快照 SHALL 写入电池温度、CPU 限频比与热档等级（与热控 Governor 同一来源同一时机口径），快照采集 SHALL 在任务完成同步点执行而非异步滞后。

#### Scenario: 快照含温度三要素

- **WHEN** 端侧推理任务完成并写入历史记录
- **THEN** 快照含电池温度、限频比、热档三要素，且与任务结束时刻对应
