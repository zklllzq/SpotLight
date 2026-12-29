# Phase 5 · tasks 3b–6 证据

Using change: `v14720-island-livephoto-article-media`

## RED
- 状态：源码锁 / 纯函数先红后绿（本批已落地）
- 命令：`CatalogLiquidControlsRegressionTest`、`ArticleMediaGalleryTableWalkTest`、`ArticleContentParserTableFixturesTest`、`ImageCacheOriginalBytesPolicyTest`、`MediaCapabilityBadgePolicyTest`、`LivePhotoDetectorTest`、`LivePhotoEmbeddedSampleTest`、`LivePhotoCrossfadeRegressionTest`
- 要点：禁 Catalog 绿/蓝硬编码与 `InteractiveHighlight`；表 walk 禁 `else -> Unit` 丢图；视频永不 HDR/Live 标；未知容器静图；debug 六厂商样本须有 ftyp；Cached 静图路径禁 `crossfadeDurationMs`

## GREEN
- 状态：通过（64 tests，0 failures，100%）
- 命令：`./gradlew :app:testReleaseUnitTest`（上列 + 玻璃五件套 + `UnifiedDialogWidthRegressionTest` + `UnifiedTagPressTransformRegressionTest`）
- 输出：`BUILD SUCCESSFUL`；报告 64 tests / 0 failures / 1.131s

## BUILD
- 状态：通过
- 命令：`./gradlew :app:assembleDebug`
- 输出：`BUILD SUCCESSFUL in 7s`（44 actionable：12 executed, 32 up-to-date）

## 自检
- 3b：C 开关/滑条 CombinedBackdrop + DampedDrag；按钮只换 `LiquidButton` 玻璃；按压仍统一 chrome
- 4：`orderedMediaGalleryItems` walk `TableBlock` + caption；表单元格可点进 gallery
- 5：`MediaCapabilityBadgeFlags` 视频永不标；角标 `DisplayText`、禁 Popup
- 6：debug 样本 JPEG+XMP+嵌入 MP4；Live 叠 VideoView，松手卸层回 Cached 封面（不闪 static crossfade）
- **未** bump `1.4.7.20` / `14720`；**未** `installDebug`；厂商**播放**过关仍待 task 9 真机
