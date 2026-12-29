## 1. Parser — 正文边界与结构

- [x] 1.1 RED: fixture tests — ifanr morning merge, ithome related reading, tmtpost hero, heading heuristic
- [x] 1.2 GREEN: `isEditorialRelatedReadingSection` + refine `isProbablyNonContentContainer`
- [x] 1.3 GREEN: `tryPromoteToHeadingBlock` with safety valves
- [x] 1.4 GREEN: hero image promotion + `mergeIconHeadlinePairs` (ifanr) + site selectors
- [x] 1.5 GREEN: `ArticleContentQualityGate` heading signal; `ARTICLE_BLOCK_CACHE_VERSION` 4→5
- [x] 1.6 BUILD: `./gradlew :app:testDebugUnitTest --tests '*ArticleContentParser*'`

## 2. Renderer — 图片与平滑 merge

- [x] 2.1 RED: test or manual checklist for merge transition (no hard swap)
- [x] 2.2 GREEN: `ImageBlockView` small HTML dimension fallback + `ArticleBodyImage` 三阶段管线（静态/GIF）
- [x] 2.3 GREEN: `ArticleScreen`/`rememberArticleBlocksState` smooth full-text swap — `_pv`/`_ft` fade；preview until ready
- [x] 2.4 BUILD: `./gradlew :app:assembleDebug`

## 3. Video — Launcher + 优酷/爱奇艺

- [x] 3.1 RED: `VideoSourceResolverYoukuIqiyiTest`, `VideoPlatformLauncherTest`, `VideoProviderCoverFetcherYoukuIqiyiTest`
- [x] 3.2 GREEN: `VideoPlatformLauncher` + wire **ArticleScreen.onOpenExternalUrl** 与 `VideoBlockView`/`onOpenExternalState`
- [x] 3.3 GREEN: `YoukuEmbed`/`IqiyiEmbed` + Resolver + `parseIframeAsVideo` iqiyi whitelist
- [x] 3.4 GREEN: `VideoPlayerActivity` YOUKU/IQIYI WebView + `VideoProviderCoverFetcher`
- [x] 3.5 BUILD: `./gradlew :app:testDebugUnitTest --tests '*Video*'`
- [x] 3.6 BUILD: `./gradlew :app:assembleDebug`

## 4. 版本号更新

- [x] 4.1 核对当前 versionName `1.4.6.20` / versionCode `14620`
- [x] 4.2 写入 `1.4.6.21` / `14621`（仅授权字段）
- [x] 4.3 BUILD: 产物版本与目标一致
- [x] 4.4 本 task 完成

## 5. README 与 UPGRADE 刷新

- [x] 5.1 UPGRADE：新增 **1.4.6.21** 版本块（正文解析 + 视频 App 优先 + 优酷/爱奇艺）
- [x] 5.2 README：与本 change 行为对齐
- [x] 5.3 自检：无重复、与实现一致
- [x] 5.4 本 task 完成

## 6. Manual QA（mem-012 / mem-014 / stop2-d-4）

- [x] 6.1 正文 4 URL：清块缓存后对比浏览器（ifanr×2、ithome、tmtpost）
- [x] 6.2 视频真机矩阵：B站/优酷/爱奇艺/腾讯 — 已装 App → 按钮进 App；卸载 → 浏览器
- [x] 6.3 mem-012：爱范儿/视频外跳 → 返回 → 首页「全部来源」筛选恢复全量
- [x] 6.4 mem-014：腾讯视频 v.qq.com 封面仍显示
- [x] 6.5 全文 merge：打开长文观察无硬切闪变（仅平滑过渡）
- [x] 6.6 填写 `manual-qa.md` 证据列

## 7. 交付

- [x] 7.1 `./gradlew :app:installDebug`（设备 `31715590`；**1.4.6.21-debug** / 14621）
- [x] 7.2 Phase 6 evidence + req-to-deliver 过关（`user-verified-ok`）

本 change 跳过视觉 mockup 审阅（visual-review-no）。
