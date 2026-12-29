## Why

调试包上，资讯正文的小图、视频交接、YouTube 嵌入、重复标题、主题收回颜色、PDF 加载与页码对比、JavaScript 空壳和 5xx 失败提示、收藏摘要末尾字数，都出在共用链路上。需要一次收口，并升到 1.5.0.12。

## What Changes

- 正文图：展示尺寸以解码像素为准。标得很小但解码后是内容图的，铺栏宽且只缩小不放大；解码后仍是小图标的，按固有尺寸，不拉成整栏。SVG 禁止零尺寸解码。失败或超时结束转圈。srcset 只剩 SVG 时保留该候选。近白/透明正常插图不丢，只丢明确占位。
- 视频：进全屏前先暂停内嵌播放且不清 owner；回来不自动续播。外开改为现成统一圆钮，采封面，不新加玻璃层，不加 HDR 角标。
- YouTube：iframe 基址用文章来源。播放器报 100/101/150/152/153 时改为外部打开。不保证应用内能播。
- 标题：展示标题与开头相同的标题块只留页面大标题。
- 主题：文章盖住首页且正在用冻结画面时，主题变化只重录一帧，并只改这一条收回的填充色。不改落点，不用转屏前截图，不在其它收回上加「位置差不多就别动」。
- PDF：下载中和阅读器尚未画出时用统一空态，不画出文章标题，不用透明度藏阅读器。页码和滑块按所在位置已有背板亮度溶解切明暗。阅读线记忆不动。
- 正文失败：JavaScript 空壳不当正文、不当可复用成功缓存。空壳或 5xx（含 520）且没有可读正文时，用户打开直接渲染原网页并把全文解析进正文，不给恢复提示；仍取不到正文时直接展示原网页，不能只剩标题（用户实测后改需求）。人机验证仍走现有窗口。
- 收藏摘要：提示词禁止输出字数统计，不缩短送入正文。入库与展示的唯一出口去掉末尾字数标注。已经存好的摘要在读出展示或回写时同样去掉，不新增存储迁移。速览原文复用路径不被改写。
- 版本：`1.5.0.12` / `15012`。README 与 UPGRADE 写本版真正落地的行为。十一项必须同一版全部验收通过。
- 不改：封面视口预热、列表重组收缩、速览快照、着色器与 logo 缓存；冻结窗仍是灌一帧后只 blit；不新增 Backdrop 或 HDR 层；不按域名打补丁。

## Capabilities

### New Capabilities

无。全部扩展既有 capability（对照 `openspec/knowledge/capabilities/index.md`）。

### Modified Capabilities

- `article-content-rendering`：正文图尺寸与失败收口、重复标题、视频全屏交接与外开圆钮、YouTube 嵌入失败改外部打开、PDF 加载空态与滑块对比、JavaScript 空壳与 5xx 直接渲染原网页取全文。
- `favorite-summary-quality`：收藏一句话不得带字数尾巴；已存摘要在展示或回写时去掉；提示词禁止输出字数统计。
- `unified-list-scroll`：首页冻结画面在主题变化时只重录一帧。
- `rotated-return-to-entry`：这一条文章收回只改填充色，不改落点。

## Impact

- 正文：`ArticleImageBlockLayout`、`NativeArticleImageBlock`、`ArticleBodyImage`、`ArticleContentParserMediaUrl`、`NativeArticleRenderer`、`ClientRenderedShellPolicy`、文章全文失败收口。
- 视频：`ActiveVideoPlayerCoordinator`、`VideoBlockInlineDirectStream`、`VideoBlockView`、`VideoPlayerActivity`。外开命令编号不变。
- 首页收回：`HomeSnapshotDrawMode`、`HomeSnapshotReseedGate`、`FluxGrowOriginStore`、`FluxPaneMotion`。
- PDF：`ArticleScreenPlaceholders`、`ArticleScreenAnimatedBody`、`UnifiedScrollIndicator`、`FluxColumnLamp`。阅读线与关篇释放不动。
- 收藏：`FavoriteSummaryRunner`、收藏摘要解析出口。`PROMPT_VERSION` 按该文件约定递增，不算应用版本号。
- 版本与文档：`app/build.gradle.kts`、`README.md`、`UPGRADE.md`、`ToolchainPinGuardTest`。视觉项登记 `docs/architecture/design-change-ledger.md`。
- 不改存储格式，不新增迁移步骤。

## 项目记忆合规

- mem-031 / mem-002 / mem-005：正文图仍走 `ArticleImageBlockContent`；已缓存图直出、不做静态交叉淡入；失败收转圈不绕过图片缓存权威。
- mem-157：不改 Live/HDR 原始字节检测。
- mem-076 / mem-003：外开圆钮和 PDF 滑块只复用现成采样；不新加 Backdrop，不加回 Haze，按压期不降成 tint-only。
- mem-173 / mem-184：视频不加 HDR 角标。验收只按本 proposal 的十一项，不按「全站图片/视频封面 HDR」打回。
- mem-269 / mem-273：5xx 与浏览器失败用现有全文收口提示，不另开验证 API，不跟解锁倒计时绑死。
- mem-292 / mem-298：主题只改这一条收回的颜色；落点仍用当前画面入口；禁止用转屏前截图，禁止在所有收回上加「位置差不多就别动」。
- mem-324：PDF 不用透明度藏阅读器，不用拆树第 1 页盖掉阅读线。
- mem-010：禁止输出字数统计，不缩短收藏输入正文。
- mem-014：外开仍经 `VideoPlatformLauncher`，外跳返回再切全部来源的回归仍要能测。
- mem-045：不把全屏画廊卡死扩进本版，解码尺寸改动不改画廊结构。
- mem-131：不改收藏任务的按 link 租约，只处理文案尾巴。
- mem-288：版本从 15011 连续到 15012，不跳号。
- mem-042：禁止擅自回滚。
