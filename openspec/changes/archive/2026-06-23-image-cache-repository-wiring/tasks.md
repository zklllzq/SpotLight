# tasks — image-cache-repository-wiring

> TDD 补丁：每 task 含 RED / GREEN / BUILD / QA（UI）/ 本 task 完成。Phase 7 前 commit（可 bisect 2–3 个：实现 / 文档 / openspec+graphify）。

## 1. 门禁与基线

- [x] 1.1 **RED**：`ImageCacheUiWritePathTest` — 扫描 `ui/**` 无 `imageCacheDataStore.set|setAll|appendBatch`（当前应失败）
- [x] 1.2 **GREEN**：测试框架 + 失败信息列出违规文件
- [x] 1.3 **BUILD**：`:app:testDebugUnitTest` 含新测
- [x] 1.4 本 task 完成

## 2. UI 写路径迁移

### Task 2.1: HomeScreenComponents Feed 封面

- [x] **RED**：可选 — Fake Repository 断言 `set` 被调用（或依赖 1.1 扫尾）
- [x] **GREEN**：Coil `onSuccess` 内 `AppContainer.imageCacheRepository.set(primaryCoverUrl, b64)`
- [x] **BUILD**：compileDebugKotlin
- [x] 本 task 完成

### Task 2.2: ArticleContentAutoCache

- [x] **GREEN**：`persistImageToImageCacheDataStore` → `imageCacheRepository.set`（可重命名函数）
- [x] **BUILD**：相关单测若有则绿
- [x] 本 task 完成

## 3. UnifiedImage onImageCached 接线

- [x] 3.1 **GREEN**：`NativeArticleRenderer` 远程图 `onImageCached` → Repository
- [x] 3.2 **GREEN**：`VideoBlockView` / `VideoPlayerView`（按 design D3，避免与 AutoCache 双写）
- [x] 3.3 **BUILD**：`:app:compileDebugKotlin`
- [x] 3.4 **QA**：manual-qa #1–#2
- [x] 3.5 本 task 完成

## 4. 回归与文档

- [x] 4.1 **BUILD**：`:app:testDebugUnitTest` 全绿 + `ImageCacheRepositoryExportParityTest`
- [x] 4.2 **GREEN**：`ImageCacheUiWritePathTest` 通过
- [x] 4.3 编写 `manual-qa.md` 子集（封面 / 正文 / 导出）
- [x] 4.4 UPGRADE 补丁块 + README 一句（**版本 bump 须用户授权** — 已并入 1.4.6.16，未 bump）
- [x] 4.5 本 task 完成

## 测试命令

```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
./gradlew :app:installDebug   # manual-qa
```
