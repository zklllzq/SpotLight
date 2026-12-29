## ADDED Requirements

### Requirement: diantv 直链视频内嵌播放

资讯内容页中 `diantv.tmtpost.com` 等直链 mp4 站点视频 SHALL 在内容页内嵌 ExoPlayer 播放，不得跳转浏览器。系统 SHALL 新建 `DiantvPlayInfoResolver` 网络请求 player URL 实时抽取真实 `.mp4?token=` 直链（不缓存），并新增 `VideoSource.DiantvEmbed` 类型承载 enriched 直链。`VideoSourceResolver` SHALL 识别 diantv 域名 player URL 为 `DiantvEmbed`。`VideoBlockView` SHALL 对 `DiantvEmbed` 走 ExoPlayer inline 或 `VideoPlayerActivity`，请求带 token query + Referer `https://www.tmtpost.com/` + 桌面 UA。

#### Scenario: diantv 视频块点击内嵌播放

- **WHEN** 用户在资讯内容页点击 diantv.tmtpost.com 视频块封面
- **THEN** 系统实时 enrich 获取真实 mp4 直链 + token，启动 ExoPlayer inline 播放，不跳转浏览器

#### Scenario: diantv token 过期实时刷新

- **WHEN** 用户点击视频时 URL 内 token 已过期
- **THEN** 系统重新请求 player 页获取新 token URL（不缓存旧直链），用新直链播放

#### Scenario: diantv 解析失败降级

- **WHEN** `DiantvPlayInfoResolver` 解析真实直链失败（站点改版/网络异常）
- **THEN** 系统 fallback 到原 Unsupported 路径提示外开浏览器，不阻塞文章阅读

### Requirement: 正文链接打开本地缓存文章

正文内命中本地文章缓存的链接 SHALL 打开资讯详情页，动效与层级与正常进入资讯一致（经 `ArticleDetailOverlay` 横向 slide 300ms）。`collectInlineArticleLinks` SHALL 联合 `ArticleBlockCacheFileStore` 反查仅 block 缓存无 FeedItem 的 link 纳入 `cachedArticleMap`。`onLinkClick` 优先级链 SHALL 为：视频 → FeedItem 命中 → block 缓存命中（构造 `cachedFromStore` 调 `openArticle`）→ 外开浏览器。

#### Scenario: 正文链接命中 block 缓存打开详情页

- **WHEN** 用户点击正文内一个链接，该 link 在 `ArticleBlockCacheFileStore` 有缓存但不在当前 Feed 列表
- **THEN** 系统构造 `cachedFromStore` 调 `viewModel.openArticle`，经 `ArticleDetailOverlay` 横向 slide 进入资讯详情页，动效与从 Feed 列表点入一致

#### Scenario: 正文链接未命中缓存外开浏览器

- **WHEN** 用户点击正文内一个链接，本地无任何缓存
- **THEN** 系统外开浏览器

### Requirement: 图片全屏过渡 GIF 圆角动态化

图片全屏 hero 过渡 SHALL 沿用容器四角插值形变（`computeHeroDisplayRect` + 圆角 morph），禁用 `graphicsLayer` scale/pivot 替代（mem-053）。GIF 与静态图 SHALL 统一进同一 hero 管线。hero 阶段圆角 clip SHALL 跟随 `computeHeroCornerMorphProgress` 输出动态 `RoundedCornerShape(heroCornerRadius)`，确保 GIF 进出全屏时圆角与静态图一致过渡。PhotoView 附加缩放 SHALL 保留 hero 阶段 addon=1 + 屏宽×3 放大（mem-054）。

#### Scenario: GIF 点击进入全屏圆角连续过渡

- **WHEN** 用户点击正文 GIF 块进入全屏查看
- **THEN** GIF 位置/尺寸/圆角连续过渡无跳变，圆角与静态图一致，无方角闪烁

#### Scenario: GIF 退出全屏圆角连续过渡

- **WHEN** 用户从全屏 GIF 退出回正文
- **THEN** GIF 圆角与位置连续过渡回正文图块，无方角闪烁
