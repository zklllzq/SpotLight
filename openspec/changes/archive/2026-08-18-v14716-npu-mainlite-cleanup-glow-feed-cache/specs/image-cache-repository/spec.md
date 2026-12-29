## ADDED Requirements

### Requirement: Article cached phase uses repository authority

正文图片/视频封面的 Cached 判定 MUST 以 `ImageCacheRepository` / DataStore 为准，不得仅以 Coil 内存命中为准（mem-005）。Coil miss 时 MUST 能从 Repository 灌回再显示。

#### Scenario: Repository hit is Cached even if Coil misses

- **WHEN** Repository 有该 URL 的已缓存记录而 Coil 内存未命中
- **THEN** 正文块 MUST 按 Cached 路径显示
- **AND** MUST NOT 当作 FirstLoad 转圈
