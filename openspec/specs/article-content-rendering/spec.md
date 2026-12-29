# article-content-rendering

## Purpose

Parse site HTML into `ArticleBlock` trees for native article rendering, including smooth preview-to-full-text transitions, faithful images/headings, and in-article video blocks with platform-aware external open.

## Requirements

### Requirement: Article body preserves editorial related-reading links

The system SHALL parse in-body sections labeled related reading (相关阅读 / 延伸阅读) as normal paragraph or list content with clickable links, while continuing to exclude sidebar recommendation widgets from the article body.

#### Scenario: IT Home related reading link visible

- **WHEN** the user opens an IT Home article whose HTML contains a related-reading heading followed by a linked article title
- **THEN** the article content page SHALL display the link text as a clickable hyperlink in the body

#### Scenario: Sidebar recommendations excluded

- **WHEN** the HTML places recommendation cards in aside/sidebar containers outside the main article body
- **THEN** those recommendation blocks SHALL NOT appear in ArticleBlock output

### Requirement: Article body renders section headings and hero images faithfully

The system SHALL map semantic heading tags and eligible standalone bold lines to HeadingBlock, and SHALL promote hero images with captions to full-width ImageBlock rather than inline thumbnails.

#### Scenario: ifanr morning summary single-line items

- **WHEN** the parser encounters consecutive small icon or emoji raster blocks followed by short headline paragraphs in an ifanr morning report summary
- **THEN** the rendered body SHALL show emoji/icon and headline on the same logical line

#### Scenario: tmtpost hero image full width

- **WHEN** the parser encounters a paragraph containing a hero image and a caption such as "图片来自 AI 生成"
- **THEN** the content page SHALL render an ImageBlock at full content width with the caption

### Requirement: Full-text merge replaces preview blocks smoothly

The system SHALL NOT abruptly swap RSS preview blocks to full-text blocks without a smooth transition when full-text fetch completes during an active article view.

#### Scenario: No flash on full-text arrival

- **WHEN** the user is reading an article and full-text blocks become available with higher quality than the current preview
- **THEN** the UI SHALL either keep showing preview blocks until crossfade completes OR animate the content change without a visible one-frame layout jump

#### Scenario: Cached full-text reopen

- **WHEN** the user reopens an article whose full-text blocks are already cached at block version 5 or later
- **THEN** the content page SHALL load full-text blocks directly without a second merge flash

### Requirement: In-article video opens platform app when installed

The system SHALL attempt to open the native video platform application for recognized video sources before falling back to the system browser.

#### Scenario: Bilibili app installed

- **WHEN** the user taps the external-open control on a Bilibili video block and the Bilibili app is installed
- **THEN** the system SHALL launch the Bilibili app targeting the same video

#### Scenario: Platform app not installed

- **WHEN** the user taps the external-open control and no handler exists for the platform deep link
- **THEN** the system SHALL open the HTTPS original URL in the browser

### Requirement: Youku and iQiyi video blocks are first-class

The system SHALL recognize Youku and iQiyi page and iframe URLs as VideoBlock sources, resolve covers through VideoProviderCoverFetcher, attempt in-app WebView embed playback, and expose the same external-open control as other embed providers.

#### Scenario: iQiyi iframe in article HTML

- **WHEN** article HTML contains an iframe whose src matches iQiyi embed patterns
- **THEN** the parser SHALL emit a VideoBlock with provider iqiyi

#### Scenario: Youku cover cached

- **WHEN** a Youku video block is displayed and cover fetch succeeds
- **THEN** the cover image SHALL be shown and persisted via the existing article video cover sidecar cache

#### Scenario: WebView embed blocked

- **WHEN** in-app WebView playback fails due to provider embed restrictions
- **THEN** the user SHALL still see the cover thumbnail and MAY open the video via the external-open control

### Requirement: HTML tables render as native TableBlock grid

The system SHALL parse HTML `<table>` structures (including IT Home `#paragraph` tables with `<td><p>…</p></td>` cells) into a single `ArticleBlock.TableBlock` per table, render them as a native grid with Material semantic styling, support horizontal scrolling for wide tables, and share horizontal scroll offset between intro, column header, and body sections.

#### Scenario: IT Home survey table parses as grid

- **WHEN** article HTML contains a table such as the IT Home 971/376 “标的物调查表” with multiple columns and rows
- **THEN** the parser SHALL emit one TableBlock preserving row/column structure and SHALL NOT flatten cells into consecutive ParagraphBlock items

#### Scenario: Wide table horizontal scroll

- **WHEN** a TableBlock has more columns than fit on screen
- **THEN** the user SHALL be able to scroll horizontally to view all columns

#### Scenario: Table sections share column widths

- **WHEN** a TableBlock is split into intro, column header, and body sections for rendering
- **THEN** all sections SHALL use the same column width measurements so header and body columns align during horizontal scroll

### Requirement: Article scroll-to-top reaches true top without extra motion

Article content scroll-to-top MUST snap to **true top** defined as `firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0` in one operation. MUST NOT leave visible offset drift after scroll-to-top, including when AI insight, favorite summary, or podcast blocks are present.

#### Scenario: Long scroll then back to top

- **WHEN** the user scrolls far down an article with AI insight, favorite summary, and podcast blocks
- **AND** taps back-to-top
- **THEN** list MUST reach index 0 offset 0 without stopping at intermediate header offset
- **AND** MUST NOT play an extra slide-down animation on body images or text blocks after arrival

#### Scenario: Programmatic scroll suppresses list item motion

- **WHEN** back-to-top scroll is in progress
- **THEN** body block `animateItem` placement animation MUST be suppressed
- **AND** suppression MUST extend through layout settle cooldown (≥320ms) after scroll completes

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

### Requirement: 正文内联 HDR 图片局部 HDR 渲染

正文 `ArticleImageBlockContent` SHALL 对 HDR 源（`hasGainmap()` / HDR colorSpace / heic/avif/jpeg_r 格式）走 `HdrImageSurfaceView` 局部 HDR 渲染路径，SDR 源走原 Compose Image。HDR 分支 SHALL 在 `ArticleImageBlockContent` 统一入口内（mem-031），不分叉 `ImageBlockView`。HDR 渲染受 HDR 显示总开关与 `HdrCapabilitiesRepository` 双层门控，关闭或不 capable 则降级 SDR Compose Image。

#### Scenario: 正文内联 Ultra HDR 图片按 HDR 显示

- **WHEN** 文章正文 `ArticleImageBlockContent` 渲染 Ultra HDR 图片且 HDR 开关开且设备 HDR capable 且 API >= 34
- **THEN** SHALL 渲染 `HdrImageSurfaceView`，图片按 HDR 显示 gainmap

#### Scenario: HDR 开关关时正文内联 HDR 图片降级 SDR

- **WHEN** HDR 开关关且正文出现 Ultra HDR 图片
- **THEN** `ArticleImageBlockContent` SHALL 走原 Compose Image SDR 路径，gainmap 不应用

### Requirement: 正文内联 HDR 视频 SurfaceView + per-layer HDR

`VideoBlockView` 内联视频 SHALL 改用 SurfaceView 载体，通过 `HdrLayerController` 调 per-layer HDR API（主窗口保持 SDR）。ExoPlayer 通过 `Format.colorInfo` 检测 HDR 决定是否启用 per-layer HDR。叠层（封面 crossfade/缓冲/error 蒙层）SHALL 重构以适配 SurfaceView 打洞。受 HDR 显示总开关门控。

#### Scenario: 内联 HDR 视频走 per-layer HDR

- **WHEN** `VideoBlockView` 内联播放 HDR 视频且 HDR 开关开且设备 capable
- **THEN** SHALL 用 SurfaceView + per-layer HDR，主窗口 SDR

#### Scenario: 内联 SDR 视频不调 per-layer HDR

- **WHEN** 内联播放 SDR 视频
- **THEN** SHALL 不调 per-layer HDR API，按 SDR 显示

### Requirement: Cached article media shows without viewport spinner

资讯内容页图片与视频封面，若已按 `ImageCacheRepository` 判定为 Cached，MUST 在进入可视区之前或划入时立即显示，MUST NOT 等到划入可视区才转圈加载。Cached 路径 MUST 可在列表滑动中显示（绕过仅-idle 才 decode 的门控）。FirstLoad MUST 仍可 defer。相对本版本改动前基线，滑动掉帧 MUST NOT 更差。进入/退出文章动画流畅性 MUST NOT 变差。Cached 直出 MUST 无 static crossfade（mem-002）。实现 MUST 走 `ArticleImageBlockContent` 统一入口（mem-031）。系统 MUST NOT 为加速显示降 glass/形变（mem-076）。

#### Scenario: Cached image visible while scrolling

- **WHEN** 正文图片 URL 在 ImageCacheRepository 中已 Cached 且用户正在上下滑动
- **THEN** 该块 MUST 显示已缓存内容
- **AND** MUST NOT 仅因尚未停滑或尚未进入视口而展示转圈

#### Scenario: First load may still defer

- **WHEN** 图片尚未 Cached
- **THEN** 系统 MAY 推迟 decode 以护滚动
- **AND** 进入视口后的首次加载行为 MUST 仍可用 loading 指示

### Requirement: Jsoup bump preserves existing parse contracts

将 jsoup 升级到 1.23.1 MUST NOT 破坏既有 ArticleBlock 解析、相关阅读链接、译文 HTML 对齐与去标签纯文本契约。MUST NOT 以「surface=no-ui」为由跳过 jsoup 相关单元测试与资讯正文块手测。展示文案 MUST 仍经 `DisplayCopyGateway`。

#### Scenario: Existing jsoup unit tests stay green

- **WHEN** jsoup 钉为 1.23.1 且执行既有 `ArticleContentParser` / `HtmlLinkParser` / `TranslatedHtmlParagraphRealign` / `TranslationPostProcessor` 以及 `IthomeTableRegressionTest` / `IthomeTableHeaderHeuristicTest` / `IthomeTableParseReproTest`
- **THEN** 上述测试 MUST 通过
- **AND** MUST NOT 删除或空断言这些测试以使批次变绿

#### Scenario: Display copy still goes through gateway

- **WHEN** jsoup 解析结果用于 Feed 或正文展示文案
- **THEN** 格式化 MUST 仍经 `DisplayCopyGateway`
- **AND** Screen / business / unified MUST NOT 因此次升级改为直调 `DisplayCopyFormatter`

### Requirement: Table nested images use unified image and gallery hero

The parser MUST retain cell `<img>` URLs for tables such as the LeiPhone SenseNova U1.5 Lite article. `orderedMediaGalleryItems` MUST include table/inline images. Tap MUST open the existing fullscreen gallery. Enter/exit MUST use container-corner hero interpolation (`computeHeroDisplayRect`). Empty cells from dropped images, missing hero, or no-click thumbs MUST fail this version.

#### Scenario: Table image opens gallery with hero

- **WHEN** the user taps a table cell image in a parsed article
- **THEN** fullscreen gallery MUST open with mem-053 container morph and the image MUST be in the gallery item list

#### Scenario: LeiPhone table images not empty

- **WHEN** the LeiPhone industrynews fixture HTML is parsed
- **THEN** table cells that contain images in HTML MUST yield image URLs in TableBlock, not empty cells

### Requirement: 正文缓存命中唯一门槛

资讯正文/附件/图片/视频在已有正确缓存时 SHALL 直接命中本地，命中判定 SHALL 以统一的版本化门槛为准；版本过旧的缓存 SHALL 走迁移而非直接判 miss 联网。

#### Scenario: 已缓存正文离线可读

- **WHEN** 正文块缓存版本有效且内容完整，用户离线打开资讯
- **THEN** 正文与媒体全部本地渲染，无网络请求

### Requirement: 自动缓存覆盖媒体预取

自动缓存文章内容为「始终 / 仅 WLAN」时，系统 SHALL 按设置主动缓存符合条件的资讯正文与媒体；已缓存正文的文章 SHALL 仍离线预取其正文图片与视频封面；后台预取 SHALL NOT 被 UI 性能保护窗整体阻塞（仅让路主线程合成）。

#### Scenario: 始终模式下后台自动缓存

- **WHEN** 设置为「始终」且存在近 7 天未缓存资讯
- **THEN** 后台自动完成正文与媒体缓存，用户无需滑动列表或进入详情

### Requirement: 自动缓存触发链路健壮性

自动缓存的触发层与运行层 SHALL 分离：触发层只做节流判定并把任务并入运行层队列（合并、串行、长运行不阻塞后续触发，运行结束后以最新快照补轮）；前后台生命周期副作用 SHALL 以稳定态为准（瞬态 ON_STOP/ON_START 闪烁不得取消前台触发或误启动后台运行）；运行因网络条件受限而跳过（如冷启动撞上 OEM 后台联网防火墙窗口）时，前台状态下 SHALL 延迟补偿重试（有连续次数上限）。

#### Scenario: 冷启动网络受限后补偿生效

- **WHEN** 冷启动早期触发自动缓存时应用尚未完成前台切换、系统判定网络不可用而跳过
- **THEN** 前台稳定后延迟补偿一轮（最新快照），该次触发不永久丢失

#### Scenario: 前后台闪烁不误伤触发

- **WHEN** 保活浮层摘除等引起瞬态 ON_STOP/ON_START 闪烁
- **THEN** 已排程的前台触发不被取消，且不产生后台收尾运行

#### Scenario: 长运行不阻塞后续触发

- **WHEN** 一轮自动缓存运行耗时数分钟，期间发生刷新或前台触发
- **THEN** 新触发立即并入队列（最新者胜），运行结束后以最新快照补一轮，不排队阻塞

### Requirement: Source-site verification tip closes when full text is already present

The in-article source-site verification tip MUST hide as soon as full article text is already in the holder or in preloaded full-text blocks. The tip MUST NOT stay on a WAF unlock countdown after the body is already full text. The article page MUST NOT add a separate tip-only API or switch to close that banner.

#### Scenario: Body already full while unlock still running

- **WHEN** the user opens an article whose holder or preloaded blocks already contain full text, and a source-site unlock task is still in progress
- **THEN** the verification tip MUST NOT remain visible
- **AND** MUST NOT keep counting down to the unlock deadline

#### Scenario: Partial body still waiting on unlock

- **WHEN** the article body is still not full text and source-site unlock is in progress
- **THEN** the existing verification tip MAY remain until full text arrives

### Requirement: Article body PNG images do not leave bottom rectangles

Article-body PNG images, including transparent PNGs and already-cached images, MUST size their layout box to the decoded content. The page MUST NOT keep a taller HTML or 16:9 placeholder that shows large empty rectangles under the pixels. Opening the same article link later MUST still use this layout. The cache MUST NOT be wiped on upgrade. Cached stills MUST NOT gain a crossfade. Animated GIF MUST keep the existing animated path.

#### Scenario: Transparent PNG no longer shows bottom rectangles

- **WHEN** the user opens an article whose body contains a transparent PNG
- **THEN** the image block MUST not show large empty rectangles below the visible pixels

#### Scenario: Same link later still correct

- **WHEN** the user leaves and reopens the same article link after the new decode path exists
- **THEN** that PNG MUST still not show the bottom rectangles
- **AND** the image disk cache MUST NOT have been cleared as the upgrade step

### Requirement: 同一篇正文的多段容器要接上

解析一篇资讯正文时，同一个正文容器选择器在同一篇文章里出现多次，且彼此不是嵌套关系时，MUST 按出现顺序接成一篇。MUST NOT 只留下第一段。

#### Scenario: 后半段段落仍在

- **WHEN** 一篇文章的正文被拆在同一个文章容器里的前后两段
- **THEN** 资讯内容页 MUST 同时显示前半段和后半段

### Requirement: 装饰性小图标不作为正文图

没有内嵌照片、用于翻页箭头或小图标的 SVG，MUST NOT 作为可放大的正文图显示。

#### Scenario: 图库箭头不放大

- **WHEN** 正文 HTML 里有图库用的箭头或小图标 SVG
- **THEN** 资讯内容页 MUST NOT 把它放大成一张正文图

### Requirement: 标题里的插图拆出来且图说链接可点

标题标签里夹着的图片、图说，MUST 拆成标题文字和单独的正文图。图说里的链接 MUST 可以点击。翻译后的图说若仍带链接，链接 MUST 保留。

#### Scenario: 图说链接可打开

- **WHEN** 原文把图片和带链接的图说放在一个标题里
- **THEN** 资讯内容页 MUST 先显示标题，再显示可点开的图片，图说在图下方且链接可点

### Requirement: 旧缓存本地修结构，不为此重新联网

已经缓存的正文若把插图收在标题里，或含装饰性小图标，读取时 MUST 在本地修好。MUST NOT 仅因这种结构就重新请求原网页。

#### Scenario: 离线打开旧缓存

- **WHEN** 设备离线，打开一篇修复前缓存的、标题里夹着图片的文章
- **THEN** 图片 MUST 作为正文图显示
- **AND** 应用 MUST NOT 为此去请求原网页

### Requirement: 正文超长图不得把缩小结果当成成图

正文里的超级长图 MUST 以能看清的清晰度显示。系统 MUST NOT 把按栏宽缩小到无法辨认的结果当成这张图的成图。动图、全屏查看和表格里的超长图适用同一条。系统 MUST NOT 为此新增模糊采样层或高动态绘制层。

#### Scenario: 订阅正文里的长图

- **WHEN** 用户从订阅打开一篇正文，其中有一张超级长图
- **THEN** 显示出来的图 MUST 清楚到能看
- **AND** MUST NOT 只是一张被放大的小图

### Requirement: 正文行内图按行拆成懒列表项

正文段落和列表里的行内图 MUST 按行拆成懒列表项。屏外 MUST NOT 排版、MUST NOT 解码。视口内 HDR 解码 MUST 优先于屏外预取。

#### Scenario: 屏外不解码行内图

- **WHEN** 行内图所在行不在视口内
- **THEN** 系统 MUST NOT 为该行内图做排版测高外的解码工作

### Requirement: Visible captcha WebView recreate does not blindly expire WAF cookies

When elevating a WAF human captcha to the visible dialog, the host MUST continue to create a new full-viewport WebView (MUST NOT move the 1dp silent WebView into the dialog). Whether to expire AWS WAF token cookies before load MUST be decided by `ArticleWafUnlockPolicy` with real branching; the WebView layer MUST NOT unconditionally expire on every visible create.

#### Scenario: Policy gates expire on visible recreate

- **WHEN** a visible captcha WebView is created
- **THEN** cookie expiry MUST follow Policy decision for that challenge state
- **AND** the host MUST NOT use movable content to relocate the silent 1dp WebView into the dialog

### Requirement: Non-HTML challenge resources exit empty DOM keep-visible loops

When the main challenge resource is non-HTML (for example `application/pdf`) or otherwise not a document that can complete via HTML DOM polling, Policy MUST end the visible keep-alive empty-poll loop and either complete via cookie-backed fetch or fail with a clear tip. The system MUST NOT keep polling empty DOM indefinitely for that class of resource.

#### Scenario: PDF stops empty DOM keep-visible

- **WHEN** the challenge main resource is classified as non-HTML such as PDF
- **THEN** the system MUST NOT keep visible captcha open solely on empty DOM poll rounds
- **AND** MUST complete or fail through the Policy-owned non-HTML path

### Requirement: Client-render failure shells are not persisted as article body

Browser-rendered HTML that is a client application error or diagnostic shell (boot/download failure, diagnostics stage without readable article structure) MUST NOT be treated as ready article HTML and MUST NOT be successfully persisted as full text. Such outcomes MUST go through the client-render failure path.

#### Scenario: BootError shell not saved

- **WHEN** browser rendering produces a diagnostic or boot-error shell without readable article structure
- **THEN** Policy MUST NOT mark the document article-ready
- **AND** the engine MUST NOT persist that HTML as successful full text

### Requirement: In-app PDF reader keeps reading position and unified chrome

When an article body is an in-app PDF, the reader MUST fill the article content area with content padding under the top bar and above the navigation bar so content can scroll under frosted chrome. Page indicator and scrubber MUST use the unified scroll indicator (fade only). Back-to-top MUST use the unified control with the same scroll duration as article lists, and MUST stop fling before scrolling to the top. Across portrait/landscape remounts of the same open article, reading-line page and in-page fraction MUST be restored without flashing a non-PDF title page or alpha-hiding the viewer. Closing the article from all surfaces MUST clear the session; release of the held document MUST wait until exit animation hosts detach. Release builds that use reflection into the PDF library MUST keep reflected member names under R8.

#### Scenario: Rotation restores reading line without title flash

- **WHEN** the user rotates while a PDF article remains open
- **THEN** the reader MUST reopen at the remembered reading-line page and in-page fraction
- **AND** MUST NOT briefly show a non-PDF title-only body before the PDF

#### Scenario: Back to top matches list motion and stops fling

- **WHEN** the user taps back-to-top during or after PDF scrolling
- **THEN** any fling MUST be stopped
- **AND** scroll-to-top MUST use the unified back-to-top duration and easing

### Requirement: Article image display size follows decoded pixels

正文图片的展示尺寸 MUST 以解码后的像素为准，MUST NOT 仅凭网页标出的很小宽高把内容图拉成整栏。网页尺寸很小但解码长边明显高于行内阈值的，MUST 按内容图铺栏宽，只缩小，MUST NOT 放大超过解码像素。解码后仍是小图标的，MUST 按固有尺寸显示，宽度不超过栏宽，MUST NOT 拉成整栏。SVG MUST NOT 以零尺寸解码。解码失败或超时后 MUST 结束转圈，槽位用固有尺寸。srcset 没有更大位图、只剩 SVG 时 MUST 保留该 SVG。近白或透明的正常插图 MUST NOT 被空白检测丢弃；只有明确的占位图可以丢。正文图 MUST 仍走现有单一入口，不得另开一套图画法。调整展示尺寸 MUST NOT 改变现有手势：单击进入全屏，长按播放实况，优先级保持现状。

#### Scenario: Mislabeled content image stays visible in the body

- **WHEN** 网页把一张图标成约 40px，但解码长边明显高于行内阈值
- **THEN** 正文 MUST 按内容图铺栏宽显示该图
- **AND** MUST NOT 只在全屏里才看得见

#### Scenario: True icon is not stretched

- **WHEN** 解码后仍是小图标
- **THEN** 正文 MUST 按固有尺寸显示
- **AND** MUST NOT 拉成整栏灰框

#### Scenario: SVG decode uses a positive size

- **WHEN** 正文解码 SVG
- **THEN** 请求宽高 MUST 大于 0
- **AND** 失败或超时后 MUST 结束转圈

#### Scenario: Tap and long-press stay the same

- **WHEN** 正文图只是改了展示尺寸
- **THEN** 单击 MUST 仍进入全屏
- **AND** 长按 MUST 仍播放实况
- **AND** MUST NOT 对调这两种手势

#### Scenario: Srcset with only an SVG keeps that SVG

- **WHEN** srcset 里没有更大的位图，只剩一个 SVG
- **THEN** 系统 MUST 保留该 SVG 作为候选
- **AND** MUST NOT 因域名丢掉唯一图标

### Requirement: Duplicate leading heading is removed once

交给正文列表之前，若开头标题块与页面展示标题在折叠空白后相同，系统 MUST 去掉这份标题块，只留页面大标题。连续相同的开头标题同样只留页面大标题。MUST NOT 按站点判断。

#### Scenario: Same opening heading is not shown twice

- **WHEN** 正文第一块标题与页面展示标题规范化后相同
- **THEN** 列表 MUST 只显示页面大标题
- **AND** MUST NOT 再画一份相同标题块

### Requirement: Fullscreen handoff pauses the embedded video without clearing owner

内嵌直链视频进入全屏前 MUST 先暂停，并记下进度，MUST NOT 用只清 owner 的 release 代替暂停。全屏回来后 MUST NOT 自动把内嵌播放器播回去。一篇里的其它视频块不受这一条的暂停影响以外的状态改写。

#### Scenario: Embedded video is paused before fullscreen

- **WHEN** 用户从正在播放的内嵌直链视频打开全屏
- **THEN** 内嵌播放 MUST 先暂停
- **AND** owner MUST 仍在，直到全屏播放器按既有规则接管

#### Scenario: Return does not autoplay the embed

- **WHEN** 用户从全屏回到正文
- **THEN** 该内嵌视频 MUST NOT 自动继续播放

### Requirement: External video open uses the unified circle button

不支持应用内播放时，外部打开入口 MUST 使用现成统一圆形按钮，放在封面上，走现成按压形变和现成毛玻璃。MUST NOT 新加 Backdrop 或 HDR 层，MUST NOT 给视频封面打 HDR 角标。没有封面时 MUST 仍使用同一圆钮，不得另做一套按钮。文案「外部打开 / 此来源暂不支持应用内播放」MUST 保留。外开 MUST 仍走现有的平台外链路径。

#### Scenario: External open is a unified circle on the cover

- **WHEN** 视频块不能在应用内播放且有封面
- **THEN** 外部打开 MUST 是统一圆形按钮
- **AND** MUST 采该封面，而不是私有灰底图标

### Requirement: YouTube embed uses the article origin and falls back to external open

YouTube 嵌入 MUST 用文章页来源作为 iframe 文档基址，MUST NOT 用与文档来源不一致的伪造 Referer 做顶层导航。播放器回调 100、101、150、152 或 153 时，全屏页 MUST 改为外部打开，使用同一统一圆钮。系统 MUST NOT 把停在错误页当成播放成功。不保证应用内能播成。

#### Scenario: Embed base is the article URL

- **WHEN** 全屏打开一条 YouTube 嵌入
- **THEN** iframe 文档基址 MUST 来自该文章链接
- **AND** MUST NOT 只靠伪造的 youtube.com Referer

#### Scenario: Player error becomes external open

- **WHEN** 播放器回调 152、150 或 153
- **THEN** 全屏页 MUST 显示外部打开
- **AND** MUST NOT 停在错误页

### Requirement: PDF loading uses the unified empty illustration

PDF 正在下载或阅读器尚未画出首页时，正文区 MUST 使用统一空页（`UnifiedEmptyState` 加载插画，灯只在活动窗格动）。需要联网下载时文案为「正在下载并加载 PDF 文件」；本地已缓存时只显示「正在加载 PDF」，判断缓存 MUST NOT 在主线程读盘。MUST NOT 在这一阶段画出文章标题，MUST NOT 用透明度把阅读器藏起来；首屏画出后空页交叉淡出。下载失败为「无法加载 PDF 文件」，打开失败为「无法打开这份 PDF」，都用失败插画。普通文章没有可读预览时同样用统一空页（「正在加载正文」「暂无正文内容」「正文加载失败」），已有可读摘要时 MUST 保留摘要，不得盖成空页。阅读线页内比例、关篇释放 MUST 保持现有契约。

#### Scenario: PDF download does not show the article title

- **WHEN** PDF 正在下载或阅读器尚未画出第一帧
- **THEN** 正文区 MUST 显示统一空页和「正在下载并加载 PDF 文件」
- **AND** MUST NOT 显示文章标题

#### Scenario: Cached PDF shows only the loading state

- **WHEN** PDF 已在本地缓存、阅读器尚未画出首页
- **THEN** 正文区 MUST 只显示「正在加载 PDF」
- **AND** MUST NOT 先闪下载文案或标题页

#### Scenario: Readable preview is kept

- **WHEN** 普通文章全文未就绪但已有可读的 RSS 摘要
- **THEN** 正文 MUST 显示该摘要
- **AND** MUST NOT 换成加载空页

#### Scenario: Body ready during enter appears directly

- **WHEN** 进场等待期间正文已就绪（缓存命中，没有前序空页）
- **THEN** 正文 MUST 在下一帧整页直接显示
- **AND** MUST NOT 有淡入、缩放或尺寸展开（含从左上角裁剪展开）；正文、原译文与空页之间的切换都不得带尺寸过渡

### Requirement: PDF page chrome follows backdrop luminance

PDF 页码胶囊和滑块 MUST 按指示器所在位置已有背板的亮度选择亮色或暗色，切换用溶解，滑块与胶囊一起变。MUST NOT 为此新建采样层。深色页与浅色页都 MUST 按该亮度选择，不得写死只适配白页。

#### Scenario: Light page uses dark chrome

- **WHEN** 页码指示器底下的已有背板偏亮
- **THEN** 胶囊和滑块 MUST 使用暗色铬

#### Scenario: Dark page uses light chrome

- **WHEN** 页码指示器底下的已有背板偏暗
- **THEN** 胶囊和滑块 MUST 使用亮色铬

### Requirement: JavaScript shells and HTTP 5xx render the original page into the body

正文若只是「需要 JavaScript」一类空壳（含 noscript 中的这段），MUST NOT 当作就绪正文，MUST NOT 写入可复用成功缓存。已缓存的这类正文下次打开 MUST 重判，MUST NOT 直接当成功正文展示。空壳或 5xx 且没有可读 HTML（含 520）时，用户打开文章 MUST 直接在现有浏览器通道渲染原网页，并把渲染出的全文解析进正文，MUST NOT 先给恢复提示等用户点。渲染后仍取不到可读正文时，MUST 把原网页直接展示给用户，MUST NOT 只留标题和占位块。后台预取 MUST NOT 弹出原网页。人机验证 MUST 仍走现有窗口，MUST NOT 另开 API。

#### Scenario: JavaScript shell is not ready text

- **WHEN** 拉到的正文只是需要 JavaScript 的空壳
- **THEN** 系统 MUST NOT 把它记为可复用的成功正文
- **AND** MUST 走浏览器渲染原网页取全文

#### Scenario: HTTP 520 renders the original page

- **WHEN** 用户打开文章，拉正文得到 520 或其它 5xx 且没有可读 HTML
- **THEN** 系统 MUST 立刻在浏览器通道渲染原网页并解析全文进正文
- **AND** MUST NOT 先显示恢复提示

### Requirement: PDF translation keeps the original layout and maps back to source pages

PDF 翻译 MUST 生成独立译本文件，MUST NOT 改动原件。译文按原位置排版：连续段落合并翻译，译文从原段落位置换行，向下顺延图文；短补译接在原页下方，过长时另起续页，续页与补译 MUST 映射回原页，页码、拖动滑块和原译切换 MUST 按真实页高定位。没有识别出文字的页 MUST 原样保留并标注未译；部分识别时 MUST 注明范围。整份没有可识别文字时 MUST 提示「这份 PDF 没有可识别的文字，不支持翻译」，MUST NOT 生成空译本。原文与译文切换 MUST 使用与空页相同的交叉淡化节奏，旧版保留到新版就绪。翻译与收藏摘要 MUST 共用同一份逐页提取的 PDF 文本和 OCR 结果。

#### Scenario: Untranslatable PDF does not produce an edition

- **WHEN** 整份 PDF 没有可识别的文字
- **THEN** 系统 MUST 提示不支持翻译
- **AND** MUST NOT 切到空白译本

#### Scenario: Continuation pages map to the source page

- **WHEN** 某页译文过长生成续页
- **THEN** 页码胶囊 MUST 显示原页页码
- **AND** 切回原文 MUST 停在同一阅读线

### Requirement: PDF favorite summary floats under the top bar

已收藏且摘要读过 PDF 正文生成的 PDF 文章，MUST 在顶栏下显示悬浮收藏卡，MUST NOT 推动阅读面。收起态为星标、单行摘要或标签、展开箭头；上滑正文自动收起，点箭头手动开合。卡片 MUST 复用页面已有采样源和底栏液态玻璃参数，MUST NOT 新增采样层。星标与普通资讯共用主题主色；文字、标签和箭头与页码胶囊共用亮暗取色。是否显示与显示哪条摘要 MUST 由文章会话 ViewModel 决定（选中链接、收藏集合、`fromPdf` 摘要），页面 MUST NOT 自行判定。

#### Scenario: RSS-only summary does not show the PDF card

- **WHEN** 收藏摘要只读过 RSS 速览（`fromPdf` 为 false）
- **THEN** PDF 阅读面 MUST NOT 显示收藏浮卡

#### Scenario: Scrolling up collapses the card

- **WHEN** 浮卡展开时用户上滑正文
- **THEN** 浮卡 MUST 自动收起
- **AND** 阅读面位置 MUST NOT 被推动

### Requirement: Translated body falls back to readable blocks

展示译文时，系统 MUST 先用本次解析的译文块；它没有可读内容（只有标题、链接字段或空白）时 MUST 退回会话预载的译文块；两者都不可读时 MUST 按译文失败处理。MUST NOT 把不可读的译文当成就绪正文展示，MUST NOT 把原文冒充成译文。

#### Scenario: Unreadable translation falls back to the preloaded translation

- **WHEN** 本次解析的译文块只剩标题或链接字段，会话里有可读的预载译文
- **THEN** 正文 MUST 显示预载译文
