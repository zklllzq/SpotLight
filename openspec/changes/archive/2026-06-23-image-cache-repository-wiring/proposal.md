## Why

1.4.6.16 完成 `ImageCacheRepository` 与 `UnifiedImage` 回调契约，但 pre-QA 已记录：**Feed 封面、正文自动缓存仍直写 `ImageCacheDataStore`**，`onImageCached` 无调用方。C4「cache-repo-parity」只保证行为/导出一致，**调用链未 enforce**，UI 层无法 grep 禁止直写，后续换存储策略仍要全仓扫 `set()`。

## What Changes

- **UI 写路径统一**：`HomeScreenComponents` Feed 封面持久化改为 `AppContainer.imageCacheRepository.set`
- **正文自动缓存**：`ArticleContentAutoCache.persist*` 改为经 Repository（仍 `appScope` + IO）
- **UnifiedImage 接线**：正文/视频/播放器 Remote 图加载成功处传入 `onImageCached`，内部 `repository.set`（可抽 `ImageCachePersistCallbacks` 小 helper 避免重复 launch 块）
- **门禁**：单元测试或源码扫描 — `ui/**` 禁止 `imageCacheDataStore.set` / `.setAll` / `.appendBatch`
- **文档**：UPGRADE 补丁条目（版本 **Phase 7 再定**，须用户授权 bump）；README 一句维护者说明（可选）

## NOT in scope

- `ConfigExportImport` / 导入导出 API 签名重构（继续接受 `ImageCacheDataStore`；与 Repository 同盘）
- Coil 磁盘策略、压缩质量、LRU 上限变更
- 将 Feed 封面从 Coil `AsyncImage` 迁到 `UnifiedImage`
- `ImageCacheMemory.init` 仍用 DataStore（内存索引层）
- 版本号变更（proposal 阶段 **不** 改 `build.gradle`；交付前 Ask）

## Capabilities

### Modified Capabilities

- `image-cache-repository`: 从「Repository 存在 + parity」扩展为「UI 持久化必须经 Repository + onImageCached 必接」

## Impact

- `ui/screens/HomeScreenComponents.kt`
- `data/source/ArticleContentAutoCache.kt`
- `ui/article/NativeArticleRenderer.kt`
- `ui/article/video/VideoBlockView.kt`
- `ui/business/VideoPlayerView.kt`（若封面需持久化）
- 新增/扩展单测（grep 门禁或 `ImageCacheWritePathTest`）
- `openspec/specs/image-cache-repository/spec.md`（sync 于 Phase 7）

## 版本变更

- **待定**：建议补丁 `1.4.6.17` / `14617`（实现完成 + 用户书面授权后再改 `app/build.gradle.kts`）

## 文档刷新

- UPGRADE：新补丁块 —「图片缓存写路径统一经 Repository（无用户可见变化）」
- README：可选一句 — UI 禁止直写 `imageCacheDataStore`

## Mitigation

- 行为不变：Repository 1:1 包装 DataStore；复跑 `ImageCacheRepositoryExportParityTest`
- manual-qa 子集：Feed 封面、正文大图、配置导出含 `image_cache_data`
