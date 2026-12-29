## Why

v1.4.6.20 用户四条需求：资讯卡片封面/元数据在多入口不一致、Dialog 长内容滚动无渐隐、图片升级闪变、TopBar 无毛玻璃材质。探索与 critic 确认 Repository 已单例但 **Coil 键分离、Coordinator 永久 failedUrls、Feed 封面未走 UnifiedImage** 导致「一处缓存、处处可用」未完全成立。

## What Changes

- **Feed 卡片全局协调**：`FeedCoverLoadCoordinator` 退避重试；连续失败永久 logo 直至手动 feed 刷新；logo 期间后台可重试；**DataStore 有图 = 已缓存**，清 Coil 后灌回、不重复联网
- **FeedItem 统一展示**：所有 `FeedCard` 入口同 `FeedItem` 字段；配置 import 后 invalidate Coordinator + 预热 Coil
- **UnifiedDialog 溢出渐隐**：长内容 scroll 区复用 `VerticalScrollWithFadeEdge`（仅 overflow 显示）
- **静态图 alpha 过渡**：`UnifiedImage` crossfade；Feed 封面网络→本地；文章 preview→HD；视频 poster；**排除 GIF/UnifiedAnimatedImage**
- **UnifiedTopBar 毛玻璃**：API 31+ 组件背景板 BlurEffect + 半透明；API<31 **维持当前纯色**（用户决策）
- **版本**：1.4.6.20 / versionCode 14620；README + UPGRADE 刷新

## NOT in scope

- Coil LRU 上限、JPEG 质量、ArticleContentAutoCache 扫描策略变更
- Chip 边距 / 顶栏 padding 冻结值调整
- androidTest / Espresso
- 将 GlobalPanel backdrop blur 改为 TopBar 方案

## Capabilities

### New Capabilities

- `feed-cover-coordination`: 跨 Screen 封面加载代际、退避重试、永久 logo、FeedItem 展示一致性
- `unified-dialog-scroll-fade`: UnifiedDialog 内容区 overflow-only 上下渐隐
- `unified-image-crossfade`: 静态远程图加载/升级 alpha 过渡（排除 GIF）
- `unified-topbar-frosted-glass`: API 31+ TopBar 毛玻璃材质板

### Modified Capabilities

- `image-cache-repository`: DataStore 权威「已缓存」；Coil miss 时从 Repository 灌回；Feed 封面与 Repository 对齐
- `config-import-export`: import 完成后触发封面 Coordinator/Coil 刷新

## Impact

- `util/FeedCoverLoadCoordinator.kt`, `ui/screens/HomeScreenComponents.kt`
- `data/prefs/ConfigExportImport.kt`, `data/prefs/ImageCacheDataStore.kt`
- `ui/unified/UnifiedDialog.kt`, `ui/unified/HorizontalScrollFade.kt`
- `ui/business/UnifiedImage.kt`, `ui/article/NativeArticleRenderer.kt`
- `ui/business/VideoPlayerView.kt`, `ui/article/video/VideoBlockView.kt`
- `ui/unified/UnifiedTopBar.kt`, `ui/screens/ArticleChrome.kt`
- 单元测试：Coordinator 退避、DataStore→Coil 灌回、Dialog fade overflow、crossfade smoke

## 项目记忆合规

- `openspec/project-memory.md` **不存在** — 遵守 Cursor `code-standards.mdc` / `unified-components.mdc`：Unified 必用、Dialog fade 用 overlay、chip 边距铁律不动
- memory-candidates 已记录 TopBar API 分叉与 GIF 排除

## 版本变更

| 字段 | 当前 | 目标 |
|------|------|------|
| versionName | 1.4.6.19 | **1.4.6.20** |
| versionCode | 14619 | **14620** |

用户调用消息明示 → `version_bump.authorized = true`

## 文档刷新

- UPGRADE：新 **1.4.6.20** 块（四条需求摘要）
- README：资讯缓存一致性、TopBar 毛玻璃（API 31+）一句
