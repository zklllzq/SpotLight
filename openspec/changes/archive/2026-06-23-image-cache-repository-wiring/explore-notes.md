# explore-notes — image-cache-repository-wiring

**基线版本**：`1.4.6.16` / `14616` | **父 change**：`unified-component-separation`（已 archive）| **surface**：mobile-native

---

## 问题

1.4.6.16 已引入 `ImageCacheRepository` + `UnifiedImage.onImageCached`，但 **UI 写路径未统一**（pre-QA R2）。底层仍写同一 `ImageCacheDataStore`，导出 parity 已测，架构未闭合。

## 直写 `imageCacheDataStore.set` 清单（grep 2026-06-23）

| 文件 | 层 | 场景 | 本 change |
|------|-----|------|-----------|
| `ui/screens/HomeScreenComponents.kt` | UI | Feed 封面 Coil `onSuccess` | **改 → Repository** |
| `data/source/ArticleContentAutoCache.kt` | data | 正文/封面 WiFi 自动缓存 | **改 → Repository** |
| `data/prefs/ConfigExportImport.kt` | data | 导出/回填/下载写盘 | **不改**（data API 保留 DataStore 参数） |
| `data/prefs/ConfigExportImportStreamImport.kt` | data | 流式导入写盘 | **不改** |

## `UnifiedImage` 调用方（`onImageCached` 均未接）

| 文件 | 持久化意图 |
|------|------------|
| `ui/article/NativeArticleRenderer.kt` | 正文远程图 → 应接 Repository |
| `ui/article/video/VideoBlockView.kt` | 视频块封面 |
| `ui/business/VideoPlayerView.kt` | 播放器封面 |

## 只读 / 传参 DataStore（本 change 可选 follow-up）

- `ConfigImportExportScreen` → `ConfigExportImport.export*(..., imageCacheDataStore)`
- `HomeViewModel` → `backfillCoverImagesForFavorites(..., imageCacheDataStore, ...)`

可后续让 data 层 API 接受 `ImageCacheRepository`；**非本 change 阻塞**。

## 结论

小范围 follow-up：UI + `ArticleContentAutoCache` 写路径经 `AppContainer.imageCacheRepository`；补 `onImageCached` 接线 + grep/单测门禁；**无** Coil 策略变更、**无** 导出格式变更。
