# image-cache-repository

## Purpose

Image cache persistence boundary: `UnifiedImage` stays in the visual layer while read/write goes through `ImageCacheRepository` with export/import parity.

## Requirements

### Requirement: UI layer persists only via ImageCacheRepository

All image cache **write** operations initiated from `app/src/main/java/**/ui/**` MUST use `ImageCacheRepository` and MUST NOT invoke `ImageCacheDataStore.set`, `setAll`, or `appendBatch` directly.

#### Scenario: Feed cover persists after load

- **WHEN** the home feed cover Coil listener persists a downloaded cover
- **THEN** it MUST call `ImageCacheRepository.set` (or equivalent suspend API) and MUST NOT reference `AppContainer.imageCacheDataStore.set`

#### Scenario: Static scan of UI sources

- **WHEN** CI or unit test scans `ui/**` Kotlin sources
- **THEN** no matches for `imageCacheDataStore.set` / `.setAll` / `.appendBatch` MUST remain

### Requirement: UnifiedImage callers wire onImageCached when offline persistence is required

When a composable uses `UnifiedImage` for remote content that should survive offline or configuration export, the caller MUST supply `onImageCached` that persists through `ImageCacheRepository`.

#### Scenario: Article body remote image

- **WHEN** `NativeArticleRenderer` displays a remote image that participates in article offline cache
- **THEN** `onImageCached` MUST be set and MUST write via `ImageCacheRepository`

### Requirement: Repository-first feed cover resolve

Feed cover loading MUST consult `ImageCacheRepository` before issuing a network Coil request for the same URL.

#### Scenario: Repository hit skips network

- **WHEN** `FeedCardCoverImage` resolves a cover URL and repository contains valid image data
- **THEN** the loader MUST decode from repository data into Coil without a network fetch outside active retry policy

### Requirement: Image cache repository parity

The app MUST provide an `ImageCacheRepository` (or equivalent) that preserves existing `imageCacheDataStore` behavior including configuration export/import fields.

#### Scenario: UnifiedImage loads remote image

- **WHEN** `UnifiedImage` successfully decodes a remote image and the caller requires persistence
- **THEN** it MUST NOT write to DataStore directly and MUST invoke `onImageCached` such that the caller persists via `ImageCacheRepository`

#### Scenario: DataStore authoritative after Coil eviction

- **WHEN** Coil disk or memory cache for a URL is cleared but repository still holds the entry
- **THEN** UI loaders MUST repopulate Coil from repository and MUST NOT treat the URL as uncached for network purposes

#### Scenario: Configuration export unchanged

- **WHEN** the user exports app configuration after migration
- **THEN** image cache entries MUST serialize identically to pre-migration exports for the same cached URLs

#### Scenario: Article auto-cache path

- **WHEN** `ArticleContentAutoCache` persists a fetched image
- **THEN** it MUST use `ImageCacheRepository` rather than `ImageCacheDataStore` directly

#### Scenario: Not-interested cover URLs retained on import

- **WHEN** configuration import includes `not_interested_feed_snapshots` with cover URLs and matching `image_cache_data` entries
- **THEN** stream import MUST NOT delete those image cache entries during post-import allowlist cleanup

### Requirement: UnifiedImage visual layer only

`UnifiedImage` composable MUST remain in the unified visual layer without `data.*` imports after migration.

#### Scenario: Static analysis of UnifiedImage

- **WHEN** reviewing `UnifiedImage` source after migration
- **THEN** it MUST NOT import `com.xmankevin.lightspot.data.*`

### Requirement: HDR 图片原字节保留 Gainmap 元数据

`ImageCacheRepository` 持久化 SHALL 继续按原字节流保存（不转码），确保 Ultra HDR JPEG / HEIC / AVIF 等 HDR 源的 gainmap 元数据在缓存字节中保留。展示层再解码时 SHALL 走 HDR 感知路径（保留 `Bitmap.hasGainmap()`），不因 `toBitmap().copy()` 丢 gainmap。缓存层行为不改（仍原字节），仅展示层 HDR 感知。

#### Scenario: Ultra HDR JPEG 缓存保留 gainmap 字节

- **WHEN** Ultra HDR JPEG 经 `ImageCacheWriter.persistFromCoilDisk` 持久化
- **THEN** 缓存文件 SHALL 保留原字节（含 gainmap MPF 条目），不二次压缩

#### Scenario: 缓存再解码保留 gainmap

- **WHEN** 从 Repository 缓存读取 Ultra HDR JPEG 并经 Coil 再解码
- **THEN** 解码后 `Bitmap.hasGainmap()` SHALL 为 true（HDR 感知路径，不丢 gainmap）

### Requirement: News cache cleanup clears Coil and repository together

清理资讯缓存时，系统 MUST 同时清除 Coil 磁盘缓存与 `ImageCacheRepository` / 对应 DataStore 权威记录。MUST NOT 只删 Coil 目录而留下「已缓存」记录。

#### Scenario: Authoritative cache matches disk after cleanup

- **WHEN** 用户确认清理资讯缓存
- **THEN** Coil 磁盘缓存 MUST 被清空
- **AND** ImageCacheRepository 中对应资讯封面/图片记录 MUST 被删除或标记为不存在
- **AND** 随后「已缓存」判定 MUST 与磁盘一致（mem-005）

### Requirement: Article cached phase uses repository authority

正文图片/视频封面的 Cached 判定 MUST 以 `ImageCacheRepository` / DataStore 为准，不得仅以 Coil 内存命中为准（mem-005）。Coil miss 时 MUST 能从 Repository 灌回再显示。

#### Scenario: Repository hit is Cached even if Coil misses

- **WHEN** Repository 有该 URL 的已缓存记录而 Coil 内存未命中
- **THEN** 正文块 MUST 按 Cached 路径显示
- **AND** MUST NOT 当作 FirstLoad 转圈

### Requirement: 仓库到磁盘缓存的同步 warm

图片仓库命中时，系统 SHALL 在展示前同步完成磁盘缓存 warm 并登记命中标记，使展示层禁网判定与仓库真实内容一致；backfill 类任务 SHALL 先查命中再决定是否联网下载。

#### Scenario: backfill 不重复下载

- **WHEN** 封面 backfill 任务处理某 URL 且仓库已存在该字节
- **THEN** 直接登记命中并 warm，不发起下载

### Requirement: 超长图的糊缓存不得再当最终图

超级长图（含订阅正文里的长图，不限于单条链接）在缓存之后打开，MUST 显示清楚、能看的图。已经存在设备上的糊结果 MUST NOT 再作为这张图的最终画面。这一次还没有换成清楚的图时，画面 MUST 按还在加载显示，MUST NOT 把糊的那张继续当成最终图。系统 MUST NOT 为了清楚而按每一个像素宽度另建一把缓存钥匙。

#### Scenario: 打开已经存过的糊长图

- **WHEN** 用户打开一篇含超级长图的正文，而这张图此前缓存下来的结果是糊的
- **THEN** 系统 MUST NOT 把那份糊结果当成最终画面
- **AND** 在清楚的图就绪之前，画面 MUST 表现为还在加载

#### Scenario: 清楚的图就绪

- **WHEN** 同一张超级长图已经换成清楚的结果
- **THEN** 用户 MUST 能看清这张图
- **AND** 之后再次打开 MUST 仍是清楚的结果，而不是旧的糊结果
