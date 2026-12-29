# Proposal: v14803-unified-glass-sampling-rss-hdr

## Why

列表滑动仍伴随机掉帧：每 Tab 页 `TopBarFrostedBackdropHost` 维护双 `layerBackdrop` 与 MenuSample 专用链，与 Scaffold 全页源重复录制；播客/标签等嵌套 chrome 仍 live blur 采样加重负载。同时 RSS 正文图受 CDN 转码劣化，缺 HDR/实况预埋。要在 **1.4.8.03** 收敛 B/C 玻璃采样矩阵、减少局部不必要采样，并完成 RSS 媒体 P0–P3 全链路，**不**以 tint-only/关形变/去 Haze 顶性能。

## What Changes

- **统一全页采样源**：`AdaptiveScaffold` 扩展为唯一 Page `hazeSource`+`layerBackdrop`；顶栏经 `LayerBackdropFloatingChromePortal(KeyTopBar)` 与底栏/回顶/横屏 Rail 同源； deprecate 页内 `listBackdrop`/`menuSampleBackdrop` 双岛。
- **GlassSampleSession 生产化**：B/C 双路径均经 `GlassSampleBridge`/`GlassSampleRole`；删平行 `resolve*` 旁路（mem-099 must-fix）。
- **Menu 分流**：显式 `MenuSampleOrigin` API；`TopBar`/`TopBarFilter` 触发 → MenuSample 链；其它 → 全页源；二级菜单同规则；Tag 长按菜单按非顶栏全页源（STOP_2 d-6 must-fix）。
- **Dialog/Panel**：打开捕获仅 Page/Foreground 全页源；内层 glass-on-glass 允许 `LocalOverlayBackdrop`（STOP_1 locked）；**死拦截** top ≥ `measuredTopBarHeight`；横屏 x ≥ `splitPanePx`（布局非 blur 遮，mem-080）。
- **局部停采样**：播客卡片/全页播放区按钮、关注主题/标签面板 Large Tag → tint/scrim/token + 未选中底色加强；**禁**按压期 tint-only（mem-076）。
- **RSS P0–P3 全量**：`ArticleMediaUrlPolicy`；`ArticleMediaSidecarStore`（Sidecar）；解析补全；`LivePhotoPairedAssetResolver`；探测脚本（STOP_2 d-4 must-fix）。
- **版本**：1.4.8.03 / 14803；README + UPGRADE 新块。
- **明确不做**：改 chip 边距铁律；关 Haze 冒充 C；Dialog 回落 LocalOverlayBackdrop 自采（mem-095）；视频 HDR 角标。
- **BREAKING**：无对外 API；内部 CompositionLocal/Backdrop 解析行为变更。

## Capabilities

### New Capabilities

- `glass-sample-unified-page-source`：全页单源 + TopBar portal + Session 生产接入 + MenuSampleOrigin + dead intercept 契约。
- `chrome-tint-only-profiles`：播客/标签等嵌套 chrome 停 live blur、保留 B/C 质感（非按压 tint-only）。
- `article-media-url-policy`：CDN URL 洗净 + Sidecar + P1–P3 解析/抓取/探测。

### Modified Capabilities

- `liquid-glass-rendering`：B/C 均收敛 Session；Dialog/Panel 打开捕获规则；内 overlay glass-on-glass 边界。
- `unified-topbar-frosted-glass`：顶栏从页内 host 迁至 Scaffold 浮动 chrome；筛选行仍属 TopBar 子树。
- `unified-menu-metaball-transition`：MenuSampleOrigin 分流；横屏 split dead zone。
- `unified-dialog-scroll-fade`：低于顶栏布局拦截；横屏左栏右侧。
- `unified-panel-scroll-fade`：低于顶栏布局拦截；横屏左栏右侧。
- `article-content-rendering`：P0 URL policy 接入 parser/Coil。
- `live-photo-display`：P2 成对 MOV + ORIGINAL 解码路径。
- `ui-component-layering`：UnifiedButton/UnifiedTag profile 扩展。
- `android-build-toolchain`：版本钉点 1.4.8.03 / 14803。

## Impact

| 域 | 主文件 |
|----|--------|
| Scaffold/Shell | `AdaptiveScaffold.kt`、`AdaptiveShellChromeState.kt`、`LayerBackdropFloatingChrome.kt` |
| 顶栏/Backdrop | `TopBarFrostedBackdrop.kt`、`UnifiedTopBar.kt`、`LiquidGlassBackdrop.kt`、`GlassSampleSession.kt`、`GlassSampleBridge.kt` |
| Overlay | `UnifiedMenu.kt`、`UnifiedDialog.kt`、`UnifiedDialogOverlay.kt`、`UnifiedPanel.kt` |
| 局部 chrome | `UnifiedButton.kt`、`UnifiedTag.kt`、`UnifiedPodcastCard.kt`、`PodcastFullScreen.kt` |
| RSS 媒体 | 新 `ArticleMediaUrlPolicy.kt`、`ArticleMediaSidecarStore.kt`、`ArticleContentParser.kt`、`LivePhotoOriginalBytes.kt`、`LivePhotoPairedAssetResolver.kt` |
| 单测 | GlassSample/Menu split/Dialog dead-zone/RSS URL fixture/ANR 四件套 |
| 文档 | `README.md`、`UPGRADE.md` |

## 项目记忆合规

| 条目 | disposition | 遵守方式 |
|------|-------------|----------|
| mem-076 / mem-087 ANR 禁降视觉 | must-fix | 停采样=静态 scrim/token；按压仍 full blur+形变 |
| mem-118 glass-on-glass 矩阵 | must-fix | Session 角色表 + 单测锁 resolve |
| mem-099 Session 旁路 | must-fix | 生产 resolve 全迁 Bridge |
| mem-095 Dialog 自采 | must-fix | 打开捕获全页；内层仅 OverlayExport 角色 |
| mem-004 / mem-079 chip/Tag | must-fix | 禁改边距；Tag 内联 chrome 保留 |
| mem-080 跨 pane blur | must-fix | dead intercept 用布局 clamp |
| mem-049 Menu 全站管线 | must-fix | MenuSampleOrigin 唯一入口，禁 Screen 分叉 |
| mem-170 / mem-173 Live+HDR | must-fix | P2 不禁静默降级；视频无 HDR 角标 |
| mem-104 单测随 Session | must-fix | 扩展 GlassSample 回归套件 |
| perf 基线 | defer-to-prd | Phase 6 manual-qa 主观流畅度 |

surface：**android-native**（STOP_1 mobile-native 映射）。
