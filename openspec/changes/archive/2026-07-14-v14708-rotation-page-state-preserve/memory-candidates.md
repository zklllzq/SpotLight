# Memory Candidates — v14708-rotation-page-state-preserve

- [边界与禁区] 旋转禁止截图拉伸遮罩 | scene: rotation-freeze-no-stretch | source: Phase5 session | confidence: high
- [边界与禁区] 禁止延长 beginFreeze 顶闪 | scene: beginFreeze-no-extend | source: STOP_2 A2 | confidence: high
- [架构锚点] Preserver+Bootstrap 保留 remount 状态，禁合并横竖屏树 | scene: rotation-page-state-preserver | source: Phase3-5 | confidence: high
- [实现陷阱] 播客文章横竖屏须同一 LazyListState 实例 | scene: podcast-article-shared-lazyliststate | source: Phase5 | confidence: high
- [实现陷阱] ArticleBlockList remount 须主动 scrollToItem | scene: article-blocklist-remount-scroll | source: Phase5 | confidence: high
- [实现陷阱] dataSettled 须真实数据就绪 | scene: selection-settle-dataSettled | source: Phase5 | confidence: high
- [历史反复] 旋转顶栏闪禁 key(orientation) | scene: rotation-topbar-flash | source: Phase5 | confidence: high
