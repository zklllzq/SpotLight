# Memory Candidates — v14702-unified-glass-feed-notifications

> Phase 7 增量合并候选。单行格式见 `reference/project-memory.md`。

- [边界与禁区] 1.4.7.02 移除 L 形 chrome，顶栏与 NavigationRail 独立显隐；haze 采样链不变 | source: STOP_2 user | confidence: high | scene: lshape-removal-independent-chrome
- [边界与禁区] LocalLiquidGlassEnabled：1.4.7.02 开/关均方案 B 视觉；未来开=C 关=B；禁止关=无 glass | source: STOP_1 user correction | confidence: high | scene: liquid-glass-switch-dispatch
- [架构锚点] AI 云端档位统一 follow AI 能力管理设置；移除 trigger 默认分派 | source: STOP_2 user | confidence: high | scene: cloud-model-per-capability

## Phase 5 后会话（post-phase5-incidents.md 摘要）

- [边界与禁区] 禁止 git restore/checkout 整文件；用户说回退一笔只动一笔；禁止私自对照 HEAD 还原 | source: Phase5-post session | confidence: high | scene: no-rollback-without-head
- [边界与禁区] debug 验证须用 com.xmankevin.lightspot.debug；禁止用 release 包名验 debug 安装 | source: Phase5-post session | confidence: high | scene: adb-debug-package-id
- [历史反复] UnifiedCircleButton 八边形：禁止再换 shadow 方案未经用户授权；CircleShape shadow 会多边形化 | source: Phase5-post session | confidence: high | scene: unified-circle-shadow-octagon
- [历史反复] FullscreenImageDialog 卡死：sourceBlocks LaunchedEffect key 改动用户称无效已回退；问题仍 open | source: Phase5-post session | confidence: high | scene: article-fullscreen-image-freeze
- [历史反复] Article 回顶：overlay vs 正文层 BackToTop 与 postScrollMotionSuppressMs 反复改错；禁止对齐 HEAD 修 | source: Phase5-post session | confidence: high | scene: article-back-to-top-motion
- [用户强调] 口头「记下了」无效；铁律须写入 .cursor/rules/ | source: Phase5-post session | confidence: high | scene: rules-not-verbal-promise
- [流程偏好] 安装/验证报告须 adb install 输出 + 正确包名 lastUpdateTime/versionName 同时给出 | source: Phase5-post session | confidence: high | scene: install-verify-evidence
- [历史反复] UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站须同一 UnifiedMenu 管线 | source: Phase5-post session | confidence: high | scene: unified-menu-systemic-only
- [历史反复] UnifiedTag 左上角闪影 open；修时禁止改 chip 边距（mem-004） | source: Phase5-post session | confidence: high | scene: unified-tag-ghost-flash
- [实现陷阱] Dialog/Panel blur 对齐须改 UnifiedGlassSurface 单点，禁止 Screen 局部 patch | source: Phase5-post session | confidence: high | scene: unified-overlay-glass-single-pipeline
- [流程偏好] 宣称 fix 须附 debug 包名 + 用户复现步骤结果，禁止空口「已修好」 | source: Phase5-post session | confidence: high | scene: fix-claim-requires-evidence
