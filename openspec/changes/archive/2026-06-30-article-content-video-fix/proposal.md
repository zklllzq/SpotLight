## Why

资讯内容页与浏览器原文在正文排版（标题/图片/相关阅读）及视频外链体验上存在系统性差距；用户已在多站点复现（ifanr、IT之家、钛媒体）并要求视频按钮优先打开已安装平台 App。需在现有 `ArticleBlock` / `VideoSource` 架构内修复，而非引入 WebView 正文新栈。

## What Changes

- 扩展 `ArticleContentParser`：正文边界白名单（相关阅读）、标题启发式、hero 图片提升、ifanr 摘要行合并、站点容器选择器；lazy 图 `data-original` 与 `w`/`h`
- `ArticleBlock` 缓存版本 4→5；全文 merge **平滑过渡**（禁止 RSS→全文硬切闪变）
- `ArticleBodyImage` 正文图三阶段管线（静态/GIF 统一）：ratio 缓存、二次直出、HTML 可信尺寸无 crossfade
- `ArticleScreen` 全屏 PhotoView 长图单指拖拽优化
- 新增 `VideoPlatformLauncher`：全平台 App deep link 优先，未安装回退浏览器
- 扩展 `VideoSource`/`VideoSourceResolver`/`VideoProviderCoverFetcher`/`VideoPlayerActivity`：优酷、爱奇艺全链路
- 版本 **1.4.6.21**（versionCode **14621**）；README + UPGRADE 刷新
- **NOT in scope**：WebView 整页正文、Readability、chip 边距改动、DRM 破解

## 项目记忆合规

| memory | 遵守方式 |
|--------|----------|
| mem-004 chip 边距 | 不改 padding/margin/contentPadding/行高 |
| mem-002 GIF crossfade | 正文图沿用 UnifiedImage/UnifiedAnimatedImage 既有规则 |
| mem-005 缓存权威 | 视频封面走 ArticleVideoCoverCacheHelper + sidecar |
| mem-012 视频外跳后筛选 | manual-qa 必测；Launcher 改 Intent 后回归 |
| mem-014 腾讯封面+筛选 | 扩优酷/爱奇艺时一并回归腾讯封面与首页筛选 |

## Capabilities

### New Capabilities

- `article-content-rendering`: 资讯正文 HTML 解析为 ArticleBlock、全文 merge 平滑过渡、文章内视频块解析与 App 优先外链

### Modified Capabilities

- （无）— 不修改既有 OpenSpec capability 的 normative 行为；feed-cover 等仍按原 spec

## Impact

- `ArticleContentParser.kt`, `ArticleContentQualityGate.kt`, `ArticleContentEngine.kt`
- `ArticleBodyImage.kt`, `ArticleImageBlockLayout.kt`, `NativeArticleRenderer.kt`, `ArticleScreen.kt`
- `VideoSource.kt`, `VideoSourceResolver.kt`, `VideoPlatformLauncher.kt`（新）
- `VideoProviderCoverFetcher.kt`, `VideoBlockView.kt`, `VideoPlayerActivity.kt`
- 单测：Parser fixture + Video Resolver/Launcher/Cover
- `app/build.gradle.kts` versionName/versionCode
