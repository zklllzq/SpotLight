## ADDED Requirements

### Requirement: News cache cleanup clears Coil and repository together

清理资讯缓存时，系统 MUST 同时清除 Coil 磁盘缓存与 `ImageCacheRepository` / 对应 DataStore 权威记录。MUST NOT 只删 Coil 目录而留下「已缓存」记录。

#### Scenario: Authoritative cache matches disk after cleanup

- **WHEN** 用户确认清理资讯缓存
- **THEN** Coil 磁盘缓存 MUST 被清空
- **AND** ImageCacheRepository 中对应资讯封面/图片记录 MUST 被删除或标记为不存在
- **AND** 随后「已缓存」判定 MUST 与磁盘一致（mem-005）
