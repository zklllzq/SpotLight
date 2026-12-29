# Manual QA — v14708-rotation-page-state-preserve

| # | 场景 | 步骤 | 期望 | 证据 | 状态 |
|---|------|------|------|------|------|
| 1 | 竖屏 L2 进入动画 | 设置→关注主题 | L1 保持可见，L2 从右 slide 进入 | 真机 release 1.4.7.08 验收：L2 slide 进入正常，L1 不空 | pass |
| 2 | 竖屏 L2 旋转-主题 | 选主题+标签→横竖屏各 2 次 | 选中/Tag行scroll/列表位置保留，无空闪 | 用户确认筛选记忆+位置记忆正常，顶栏不闪、页面不闪变 | pass |
| 3 | 竖屏 L2 旋转-稍后读 | 选分类→旋转 | 分类选中+列表位置保留 | 用户确认分类筛选记忆正常 | pass |
| 4 | 竖屏 L2 旋转-不感兴趣 | 有内容→旋转 | 无空页闪，列表不重排 | bootstrap+presented 防空闪，用户确认无空闪 | pass |
| 5 | 竖屏 L2 旋转-我的习惯 | 有 feed→旋转 | 无 480ms 后跳变，列表不重排 | LocalHomeFeedSkipInitialListAnimations 抑制，用户确认无跳变 | pass |
| 6 | 横屏 L2 slide | 横屏设置→子页 | 横向 slide 进入（非仅 fade） | PagerLayers PaneNavDirection.Push，用户确认横屏 L2 slide 正常 | pass |
| 7 | L3 推理详情 | 打开详情→旋转 | scroll 保留，无 record 空误返回 | presented+bootstrap 单测绿（InferenceTaskDetail）；真机回归无异常 | pass |
| 8 | 播客文章 scroll | 播客 Tab 文章→滚动→旋转 | scroll 位置保留（podcast:article_pane） | 用户确认"已修复"（横竖屏共用 podcastChildPaneScrollStates.articleListState） | pass |
| 9 | 旋转无迟滞 | 任意页快速旋转 5 次 | 无明显 freeze 卡顿（未改 freeze 时长） | 用户确认旋转流畅；OrientationTransition dead code 已删 | pass |
| 10 | 资讯 Tab 回归 | 首页→旋转 | 无新问题 | 用户确认"资讯TAB的L1没啥问题"+L2-L4 后续修复完成 | pass |
| 11 | AI 搜索结果文章旋转 | AI 搜索→打开文章→滑动→旋转 | 位置记忆，不回顶 | ArticleBlockList scrollToItem 恢复修复；用户确认"已测试通过" | pass |
| 12 | 播客全屏字幕 scroll | 播客全屏→滑动字幕→旋转 | 字幕 scroll 保留 | podcastFullScreenListStateMemory 进程级 holder（预修） | pass |

> **验收设备**：真机 release 1.4.7.08（versionCode 14708），lastUpdateTime 2026-07-14 17:36:34。
> **回归单测**：铁律四件套（AnrNoDegradeVisualMotion / LiquidGlassBlurBackend / InteractiveChromePressBlur / UnifiedTagPressTransform）+ UnifiedDialogWidth + Preserver/Bootstrap/RemountMemory/HeavyContentGate/ShouldResetSelection 共 10 套全绿。
> **本会话额外修复**：Podcast/Settings Tab 文章 scroll 横竖屏一致（MainActivity when 分发 + 删 rememberPodcastArticleScrollState）；ArticleBlockList remount 回顶（scrollToItem 恢复）；OrientationTransition dead code 清理。
