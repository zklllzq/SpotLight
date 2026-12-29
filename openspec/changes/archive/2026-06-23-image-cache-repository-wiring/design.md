---
surface: mobile-native
req-deliver-change: image-cache-repository-wiring
parent: unified-component-separation (1.4.6.16)
---

## Context

Android Compose；图片持久化由 `ImageCacheDataStore`（Preferences + 文件）承载，配置导出字段 `image_cache_data` 依赖其 JSON 形态。

1.4.6.16 新增 `ImageCacheRepository` → `DataStoreImageCacheRepository` 薄包装；`UnifiedImage` 通过 `onImageCached` 回调委托写入。**实际写入仍分散在 UI Coil listener 与 `ArticleContentAutoCache`。**

## Goals / Non-Goals

**Goals:**

- 所有 **UI 层** 与 **ArticleContentAutoCache** 的缓存 **写** 操作经 `ImageCacheRepository`
- 需要持久化的 `UnifiedImage` 调用方接入 `onImageCached`
- 可自动化验收：`ui/**` 无 `imageCacheDataStore` 写 API
- 导出/导入 parity 不回退（现有单测绿）

**Non-Goals:**

- 改 `ConfigExportImport` 函数签名或导出格式
- 改 JPEG 质量 85、Coil cache key、Fast scroll 解码策略
- 删 `AppContainer.imageCacheDataStore`（data 层与内存 init 仍需要）

## Decisions

### D1 — UI 写入口：仅 Repository

**选择**：`AppContainer.imageCacheRepository.set(url, b64)`（suspend，在 `appScope.launch(IO)` 内）。

**理由**：与 1.4.6.16 契约一致；便于 Fake 注入测试。

### D2 — 共享 persist helper（可选小对象）

**选择**：`data/source/ImageCachePersist.kt` 内 `fun CoroutineScope.persistImageBase64(repo, url, b64)` 或 `ImageCacheRepository.persistFromBitmap(...)` — **仅当 3+ 处重复相同 launch+compress 块时抽取**；否则各点 1 行 `repository.set` 即可。

**理由**：避免 over-engineering；Home 与 Article 已有各自 compress 逻辑。

### D3 — UnifiedImage `onImageCached` 接线范围

**选择**：仅 **远程 HTTP(S) 图** 且 **现有逻辑曾写 DataStore 或等价 offline 需求** 的路径：

- `NativeArticleRenderer` 正文块
- `VideoBlockView` / `VideoPlayerView` 封面（与 ArticleContentAutoCache 重叠处去重：AutoCache 已扫 URL 时 Image 回调可 no-op 或 dedupe by URL）

**理由**：装饰性/icon 图不写盘；`enableDataUriCache=false` 默认保持。

### D4 — ConfigExportImport 保持 DataStore

**选择**：data 层继续 `imageCacheDataStore: ImageCacheDataStore` 参数；Repository 与 DataStore 同一实例 backing。

**理由**：导出管线已稳定；改签名波及面大、无用户收益。

### D5 — 门禁测试

**选择**：`ImageCacheUiWritePathTest` — 读 `app/src/main/java/.../ui` 下 `.kt` 源码，断言不含 `imageCacheDataStore.set` / `.setAll` / `.appendBatch`（允许 `imageCacheRepository` 与只读 `get` 若未来出现）。

**理由**：比 CI grep 脚本更贴近 Android 模块路径。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 双写（AutoCache + onImageCached 同 URL） | 同 URL `set` 幂等；或 Image 侧仅在 AutoCache 未启用时回调 |
| 行为无可见变化难测 | parity 单测 + manual-qa 封面/正文/导出 |
| `ArticleContentAutoCache` 在 data 包却用 AppContainer | 本 change 只换 `repository` 字段，不拆 AppContainer（非目标） |

## Migration Plan

1. RED：UI 写路径门禁测试（当前应失败）
2. GREEN：`HomeScreenComponents` + `ArticleContentAutoCache` → Repository
3. GREEN：`UnifiedImage` 调用方 `onImageCached`
4. BUILD + `ImageCacheRepositoryExportParityTest` + 全量 unit test
5. manual-qa 子集
6. Phase 7：sync spec + archive + commit（版本 Ask）

## Open Questions

- 是否在 `HomeViewModel.backfillCoverImagesForFavorites` 改传 Repository — **defer**（data API 未改则仍传 DataStore）

## 测试覆盖图

| 项 | 自动化 | 手工 |
|----|--------|------|
| UI 无直写 DataStore | `ImageCacheUiWritePathTest` | — |
| 导出 parity | `ImageCacheRepositoryExportParityTest` | 配置导出含封面 URL |
| Feed 封面落盘 | 可选 Fake repo 集成测 | 列表滚动后离线仍见封面 |
| 正文远程图 | — | 文章页 WiFi 下图后飞行模式 |
