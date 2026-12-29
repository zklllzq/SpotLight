## Why

LightSpot 1.4.7.04 需一次性修复统一组件回归（菜单/面板/渐隐）、补齐图片缓存五能力（封面+正文+GIF 离线权威），并建立 Display Copy System（DCS）消除文章与 Feed 排版分裂。logcat 已证实 BUG#1 非 overlay 缺失而是标签长按未到达 `UnifiedMenu.publish`；图片缓存与 mem-005 仍有正文/GIF/prune 缺口；DCS 解决「LightSpot阅读」等 CJK/emoji 排版不一致。

## What Changes

### P0 — 统一组件 6 BUG（共享层单点 · FrostedChrome / UnifiedMenu / UnifiedPanel / UnifiedTag 手势）

- **BUG#1**：修正 `TopicTagChipWithMenuGrid` 标签长按 → `UnifiedMenu` 链路（常驻 menu + 手势/Pager/LazyColumn 兼容）；**非**重复挂 OverlayProvider（logcat 证伪）
- **BUG#2**：`resolveMenuChromeHazeSnapshot` 优先 `LocalPageContentHazeState`，保留回退链；四场景 Haze 验收矩阵（播客+、首页、设置分屏、文章浮层）
- **BUG#3**：一级菜单 dismiss 重置 `submenuExpanded` / `submenuSlot`
- **BUG#4**：overlay 内 `resolveVerticalScrollFadeHazeState` 同 VRI 回落 frosted/pageContent
- **BUG#5**：Panel 短内容紧贴高度 + `UnifiedPanelMinContentHeight` 200dp
- **BUG#6**：`UnifiedPanelSheetShape` 底角跟随系统圆角
- 6 个 Compose 单测；`UniMenuFix`/`UniPanelFix` 包 `BuildConfig.DEBUG`

### P1 — 统一图片缓存架构

- 新增 Resolver/Writer/Pruner/Coordinator；扩展 `ImageCacheRepository`（delete、binary stream）
- 封面+正文静态/GIF+全屏 Repository-first；原 bytes persist；7 天 prune 真删
- Referer 双键改单键 + 迁移说明；移除 JPEG85 二次压缩等旧路径

### P2 — Display Copy System (DCS)

- 新建 `DisplayCopyGateway` + `DisplayCopySpanCoalescer`（方案 A）；`Display*` 渲染族
- 文章 6 路径收敛；sidecar raw 指纹校验 + **首启重算策略**（must-fix-before-propose）
- 更新 `code-standards.mdc` / `unified-components.mdc` Display 铁律

### 版本与文档

- **versionName** `1.4.7.04` / **versionCode** `14704`（已授权）
- README + UPGRADE 刷新

## Capabilities

### New Capabilities

- `display-copy-system`: 唯一 Gateway 格式化 + Display* 渲染；CJK/emoji 同层；文章块 sidecar 指纹

### Modified Capabilities

- `liquid-glass-rendering`: 菜单 Haze 采样链 PageContent 优先；overlay 纵向渐隐 frosted 回落
- `unified-topbar-frosted-glass`: 与菜单 chrome Haze 回退链对齐
- `unified-panel-scroll-fade`: 短内容高度策略 + min 200dp；底角系统圆角
- `unified-dialog-scroll-fade`: overlay 纵向渐隐 frosted 回落（同 VRI）
- `image-cache-repository`: 正文/GIF/全屏五能力、prune、Referer 单键、原 bytes
- `article-content-rendering`: Repository-first 正文图 + Gateway 排版块
- `ui-component-layering`: Display* 分层与 Material3 Text 禁令
- `feed-cover-coordination`: 单键 Referer 重试与 Coordinator 对齐

## Impact

- **ui/unified**: `FrostedChrome.kt`, `UnifiedMenu.kt`, `UnifiedGlassSurface.kt`, `UnifiedTag.kt`, `TopicTagChipWithMenuGrid.kt`
- **ui/components**: `UnifiedPanel.kt`
- **ui/screens**: `TopicClassificationScreen.kt`, `NativeArticleRenderer.kt`, `ArticleScreen.kt`
- **data/source**: `ImageCacheRepository.kt` + 新 cache 层
- **util/display**: 新建 Gateway/Coalescer
- **rules**: `.cursor/rules/code-standards.mdc`, `unified-components.mdc`
- **tests**: 6 BUG 单测 + cache/DCS 单测；Phase 6 用户自行真机验证

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-004 | 6 BUG 不修 chip padding/margin |
| mem-049 | BUG#1 systemic menu；禁止 Screen 分叉 overlay |
| mem-051/001 | frosted 渐隐改 FrostedChrome 单点 |
| mem-055 | BUG#2 回退链 + 四场景 QA；BUG#4 禁止跨 VRI |
| mem-005/031 | 图片 cache Repository 权威；正文 `ArticleImageBlockContent` 单入口 |
| mem-056/057 | 同 task 同步单测；禁为绿测改已验收代码 |
| mem-047 | DCS 铁律写入 rules 文件 |

## NOT in scope

- 端侧 LLM / 预向量化 / AI 速览
- 全屏 hero 动画（mem-045/053 open defects）
- Chip  ghost flash（mem-050 open）
- 方案 C 真液态玻璃 Maven
