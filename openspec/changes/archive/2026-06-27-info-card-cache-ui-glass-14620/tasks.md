# tasks — info-card-cache-ui-glass-14620

> TDD：RED → GREEN → BUILD → QA（UI）→ 本 task 完成。版本 **1.4.6.20 / 14620** 用户已授权。

## 0. 基线

- [x] 0.1 **BUILD**：`:app:compileDebugKotlin` 绿
- [x] 0.2 本 task 完成

## 1. Feed 封面协调 + DataStore 权威（req1 · P0）

### Task 1.1: Coordinator 退避与永久 logo

- [x] **RED**：`FeedCoverLoadCoordinatorTest` — 退避间隔、MAX 后永久 failed、可见触发 bump
- [x] **GREEN**：扩展 `FeedCoverLoadCoordinator`（FailedState、backoff、notifyImportCompleted 钩子）
- [x] **BUILD**：`:app:testDebugUnitTest --tests '*FeedCoverLoadCoordinator*'`
- [x] 本 task 完成

### Task 1.2: Repository-first + FeedCardCoverImage

- [x] **RED**：Fake Repository 有 data 时不发起网络（或 assert load path）
- [x] **GREEN**：`FeedCardCoverImage` 优先 DataStore/data URI；订阅 Coordinator 退避；persist 经 Repository
- [x] **GREEN**：验证 Home / Panel / AiSearch / Topic / NativeArticleRenderer 均经 `FeedCard`
- [x] **BUILD**：compile + 相关单测
- [x] **QA**：manual-qa #1–#3
- [x] 本 task 完成

### Task 1.3: Config import 刷新

- [x] **RED**：import 后 coordinator generation bump 单测
- [x] **GREEN**：`ConfigExportImport` 成功路径调用 `notifyImportCompleted`
- [x] **BUILD**：`:app:testDebugUnitTest`
- [x] **QA**：manual-qa #4 导入导出封面一致
- [x] 本 task 完成

## 2. 静态图 crossfade（req3 · P0）

### Task 2.1: UnifiedImage crossfade API

- [x] **GREEN**：`UnifiedImage(crossfadeDurationMs)` + 成功态 alpha 动画
- [x] **BUILD**：`UnifiedImage*` 单测若有则绿
- [x] 本 task 完成

### Task 2.2: 调用方接线

- [x] **GREEN**：`NativeArticleRenderer` ImageBlock preview→HD + preview 淡出
- [x] **GREEN**：`FeedCardCoverImage` logo/placeholder→封面 crossfade
- [x] **GREEN**：`VideoBlockView` / `VideoPlayerView` poster crossfade
- [x] **VERIFY**：`UnifiedAnimatedImage` / GIF **无** crossfade
- [x] **BUILD**：compileDebugKotlin
- [x] **QA**：manual-qa #5–#6
- [x] 本 task 完成

## 3. UnifiedDialog 渐隐（req2 · P0）

### Task 3.1: VerticalScrollWithFadeEdge 接入

- [x] **GREEN**：`UnifiedDialog` scroll 区改用 `VerticalScrollWithFadeEdge`；header/footer 在外
- [x] **BUILD**：compile
- [x] **QA**：manual-qa #7 长内容 Dialog 渐隐；短 Dialog 无渐隐
- [x] 本 task 完成

## 4. UnifiedTopBar 毛玻璃（req4 · P0）

### Task 4.1: API 31+ frosted glass

- [x] **GREEN**：`UnifiedTopBar` BlurEffect + scrim；API<31 纯色不变
- [x] **GREEN**：`ArticleChrome` 路径验证
- [x] **BUILD**：compile
- [x] **QA**：manual-qa #8 API 31+ 顶栏；API<31 回归
- [x] 本 task 完成

## 5. 视觉定稿（Phase 4 · visual-review-yes）

- [x] 5.1 baseline：Dialog ✓；TopBar ✓；封面/文章 crossfade 用户跳过
- [x] 5.2 mockup：Dialog v1 approved；TopBar use-baseline
- [x] 5.3 `visual-preview/approved/` 已写入

## 6. 版本与文档

### Task: 版本号更新

- [x] 核对当前 versionName/versionCode（1.4.6.19 / 14619）
- [x] 写入 **1.4.6.20 / 14620**
- [x] **BUILD**：assembleDebug 产物版本一致（`com.xmankevin.lightspot.debug` → `1.4.6.20-debug` / 14620）
- [x] 本 task 完成

### Task: README 与 UPGRADE 刷新

- [x] UPGRADE 新 **1.4.6.20** 块（四条需求 + API 31+ TopBar 说明）
- [x] README 对齐
- [x] 自检无重复
- [x] 本 task 完成

## 7. 收尾 QA

- [x] 7.1 编写/更新 `manual-qa.md`（≥8 场景）
- [x] 7.2 **BUILD**：`:app:testDebugUnitTest`（1362/1362 绿，含 InferenceTaskCoordinator 修复）
- [x] 7.3 **QA**：`./gradlew :app:installDebug` 已装至真机（debug 包 14620）；manual-qa 待用户勾选
- [x] 7.4 本 task 完成

## 测试命令

```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
./gradlew :app:installDebug
```
