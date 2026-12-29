# feed-cover-coordination

## Purpose

Global feed cover load coordination: shared failure/retry state, DataStore-authoritative cache, and cross-screen `FeedCard` consistency.

## Requirements

### Requirement: Feed cover load coordination across screens

The app MUST use a single global coordinator so all `FeedCard` instances sharing a cover URL observe the same load generation, failure state, and recovery.

#### Scenario: Cover succeeds on home list

- **WHEN** a feed cover URL loads successfully on the home screen
- **THEN** any other screen showing the same URL via `FeedCard` MUST display that cover without initiating a redundant network fetch if `ImageCacheRepository` already holds the image

#### Scenario: Cover fails then retries with backoff while visible

- **WHEN** a cover URL fails (Coil error after referer retry) and the card shows source logo fallback
- **THEN** the coordinator MUST schedule a retry when the card becomes visible again and the backoff interval has elapsed
- **AND** the UI MAY keep showing logo while retry runs in background

#### Scenario: Permanent logo after repeated failure

- **WHEN** a cover URL exhausts the configured maximum retry rounds without success
- **THEN** all `FeedCard` instances for that URL MUST show logo fallback until the user manually refreshes the feed list or a feed refresh completes that bumps the URL generation

#### Scenario: FeedItem metadata consistency

- **WHEN** two screens render `FeedCard` for the same `FeedItem.id`
- **THEN** title, cover URL, and displayed cover pixels MUST derive from the same `FeedItem` fields without screen-local alternate sources

### Requirement: DataStore authoritative cache for feed covers

When `ImageCacheRepository` contains an entry for a cover URL, the app MUST treat the image as cached even if Coil memory/disk caches were cleared.

#### Scenario: Coil cleared but DataStore hit

- **WHEN** Coil caches for a cover URL are empty but `ImageCacheRepository.getSync(url)` returns data
- **THEN** the feed cover loader MUST populate Coil from repository data and MUST NOT download from the network except during an active timeout-retry window for that URL

### Requirement: List scroll session must not break cold-start feed defer

Changes to home list scroll session / FastScrolling wiring MUST NOT alter the cold-start stable window contract: list full replacement remains deferred for the stable window; background `refreshFeeds` network fetch MUST NOT be deferred by scroll-session work.

#### Scenario: Cold start still defers full list replace only

- **WHEN** the app cold-starts within the feed stable window
- **THEN** full list replace deferral behavior MUST remain as before this change
- **AND** scroll session providers MUST NOT mark feeds loaded early or cancel background refresh solely due to scroll wiring

### Requirement: 封面命中即禁网展示

资讯卡片封面在本地图片仓库已有正确缓存时，SHALL 同步 warm 磁盘缓存并以禁网策略展示，不得在竞态窗口内对封面 URL 发起网络请求；该契约 SHALL 覆盖所有展示资讯卡片的位置（首页、稍后读、收藏、搜索、播客等）。

#### Scenario: 已缓存封面零网络

- **WHEN** 封面字节已在本地仓库且列表重新组合
- **THEN** 封面直接展示且无任何网络请求

### Requirement: 导入后封面缓存态保持

配置导入完成后 SHALL NOT 无差别清空封面「已缓存」标记；导入写入的图片字节 SHALL 与读取路径使用同一缓存键，导入后首屏命中本地缓存。

#### Scenario: 导入配置后封面不转圈

- **WHEN** 用户导入含封面缓存数据的配置并回到列表
- **THEN** 已随配置导入的封面直接命中本地缓存展示，不重新联网

### Requirement: 禁网门控翻转须重建加载请求

仓库检查 pending 期以禁网策略发起展示请求时，若盘/内存 miss，该次失败 SHALL 被记录且不计入失败退避；pending 结束放行网络或更换请求头（如 Referer 重试）时，SHALL 通过重建 painter（或等价机制）强制重新执行请求——图片加载库的 model 相等判定不包含网络策略与请求头，仅改策略不重发。

#### Scenario: 新封面放行后真实联网

- **WHEN** 刷新后出现从未缓存的封面 URL，pending 期禁网请求 miss，随后仓库检查完成未命中
- **THEN** 展示层重建加载请求并真实发起网络加载，封面无需列表重组或回顶即出现

#### Scenario: 已显示封面不因门控翻转而重载

- **WHEN** 封面在 pending 期已从盘/内存命中显示，随后 pending 结束或仓库持久化完成
- **THEN** 加载请求不重建、不二次联网，已显示封面无闪烁
