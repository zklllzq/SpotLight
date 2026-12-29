---
updated_at: 2026-12-27
last_change: memory-cleanup-2026-12-27
entries_count: 295
---

# Project Memory

> 项目级交付教训。/req-to-deliver Phase 7 增量维护；Phase 1–6 按 §按 Phase 遵循索引 读取。

## 按 Phase 遵循索引

| Phase | 必读 § |
|-------|--------|
| 1 | 边界与禁区、架构锚点、流程偏好 |
| 2 | 用户强调、历史反复、边界与禁区 |
| 3 | 边界与禁区、用户强调、流程偏好 |
| 4 | 边界与禁区、架构锚点、历史反复 |
| 5 | 边界与禁区、实现陷阱、测试与验证、用户强调 |
| 6 | 测试与验证、用户强调 |

G-MEM 另须：`project-memory-index.json` 的 `domain_packs` 强制命中 + `okf-rag.sh query --gmem`（见 skill `reference/project-memory.md`）。

## 边界与禁区

- **mem-303** · scene: landscape-parent-top-plate-hollow · since 2026-11-24 · high — 横屏父栏顶板必须铺到屏幕左缘，只在竖岛和迷你播放器形状上硬镂空。这是贴边模糊不得越过侧栏的一处例外，仍不得越过父子级分割线。（sources: v15007-landscape-left-island）
- **mem-287** · scene: four-pillar-version-gate-removed · since 2026-11-17 · high — 「岛、高动态、实况、封面表四项不齐就不能升版本号」已从活记忆删除。它只约束过 1.4.7.20。禁止写回。（sources: v15001-design-refresh）

- **mem-001** · scene: unified-dialog-fade · since 2026-06-27 · high — UnifiedDialog 长内容渐隐须用 `VerticalScrollWithFadeEdge` 上层遮罩，禁止 DstIn 裁切内容层。（sources: info-card-cache-ui-glass-14620）
- **mem-002** · scene: unified-image-crossfade · since 2026-06-27 · high — GIF/`UnifiedAnimatedImage` 排除 static crossfade；正文 Cached 图走 `ArticleBodyImage` 直出无 crossfade；首次无 HTML 可信尺寸时静态图 280ms alpha。（sources: info-card-cache-ui-glass-14620; article-content-video-fix）
- **mem-003** · scene: liquid-glass-c-backdrop-pipeline · since 2026-08-29 · high — 全局仅方案 C（Kyant Backdrop）；方案 B/Haze 与液态玻璃总开关已移除。禁止加回 Haze 冒充 C，禁止恢复 `LocalLiquidGlassEnabled` / `LiquidGlassSettingsDataStore` 及设置页 C/B 开关。（sources: v14803-unified-glass-sampling-rss-hdr; supersedes:mem-039）
- **mem-004** · scene: chip-layout-margins · since 2026-06-27 · high — 修复 chip 按压缩放裁切时禁止改 padding/margin/contentPadding/行高；见 unified-components 边距铁律。（sources: info-card-cache-ui-glass-14620; session-adhoc; v14706-backdrop-liquid-glass-c）
- **mem-068** · scene: destructive-action-color · since 2026-07-09 · high — icon+文案删除按钮与 `UnifiedDeleteConfirmDialog` 确认钮须 `unifiedDestructiveActionColor()`；仅 icon 删除（问题箱等）不在本 change 范围除非用户明示。（sources: v14705-unified-bottom-toolbar-destructive-chrome）
- **mem-042** · scene: no-rollback-without-head · since 2026-07-04 · high · phases:1-6 — 用户说回退一笔只动一笔；禁止 git restore 整文件、禁止私自对照 HEAD/`git show HEAD` 当正确版还原。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents）
- **mem-066** · scene: overlay-backdrop-no-window-blur · since 2026-07-08 · high — Panel/Dialog 背后模糊禁止 `FLAG_BLUR_BEHIND`；页内 RenderEffect（dim 方案）+ window dimAmount 暗色遮罩为唯一组合。（sources: v14706-overlay-backdrop-follow-hand）
- **mem-071** · scene: interactive-chrome-press-clip · since 2026-07-09 · high — morph 滑入态（搜索/摘要添加）须 morph 阶段 `clipToBounds()`；`layoutProgress >= 0.999f` 时 `graphicsLayer { clip = false }` 防按压形变裁切；禁止改 chip 边距铁律值（mem-004）。（sources: unified-interactive-chrome-physics）
- **mem-020** · scene: ai-insight-batch-merge · since 2026-06-30 · high — AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不得被 skip 过滤。preserve 禁止 skip/processed 幽灵；queueEmpty 禁止 retain；dismiss 仅当 newPending 为空。（sources: ai-insight-batch-handoff-scheduler; memory-okf-dedup; supersedes:mem-024）
- **mem-021** · scene: ai-insight-worker-claim · since 2026-06-30 · high — worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值导致 merge 清空 pending。（sources: ai-insight-batch-handoff-scheduler）
- **mem-033** · scene: lazycolumn-key-dedup · since 2026-07-01 · high — taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegroundStructure` 去重双层防御；单层无法覆盖历史预览与运行态竞态。（sources: inference-queue-bug-b-crash-prevec-npu-refactor）
- **mem-076** · scene: anr-no-degrade-visual · since 2026-08-29 · high — 禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除，禁止加回。此类降视觉反复被否，须架构修 + 回归单测。OpenCL 不常驻是产品决策，收窄驻留也不得借此降视觉。（sources: v14706-backdrop-liquid-glass-c; v14710-foreground-power-thermal; v14717-cpu-residency-npu-dead-cleanup; memory-okf-dedup; supersedes:mem-087; supersedes:mem-141）
- **mem-077** · scene: unified-dialog-width-no-fullbleed · since 2026-07-11 · high — UnifiedDialog 禁止默认拉满全宽；禁止为躲裁切改弹窗宽高/内容区尺寸。宽度拉满、内容滑出框、按压被裁、背板采样错误曾同会话多轮回归。（sources: v14706-backdrop-liquid-glass-c; supersedes:mem-085）
- **mem-078** · scene: unified-dialog-scroll-press-decouple · since 2026-07-11 · high — 弹窗/面板滚动硬裁与按压溢出须解耦；FormField/Tag 按压可溢出内容区框但滚动内容不得突破框。（sources: v14706-backdrop-liquid-glass-c）
- **mem-079** · scene: unified-tag-chrome-no-popup · since 2026-07-11 · high — 可交互 UnifiedTag 必须接 UnifiedInteractiveChrome；禁止 Popup 双图层或旁路 pressOverflow。按压裁切、无回弹、横滑被改坏、另起 Popup 曾上百轮回归，须统一 chrome + 断言。（sources: v14706-backdrop-liquid-glass-c; supersedes:mem-050; supersedes:mem-086）
- **mem-080** · scene: blur-no-cross-pane-boundary · since 2026-07-11 · high — 禁止用顶栏/玻璃层画过父子级分割线或侧栏边界来「修」贴边 blur。顶栏状态栏上缘 blur 丢失、贴侧栏渐隐，同样不得越界偷修。（sources: v14706-backdrop-liquid-glass-c; supersedes:mem-088）
- **mem-081** · scene: panel-drag-keep-liquid-glass · since 2026-07-11 · high — 面板伸缩/拖把手全程不得降级液态玻璃（禁拖拽期关 lens）。（sources: v14706-backdrop-liquid-glass-c）
- **mem-105** · scene: rotation-freeze-no-stretch · since 2026-07-14 · high — 旋转过渡禁止用旋转前截图/FillBounds 拉伸作遮罩，禁止延长 `OrientationTransition.beginFreeze` 盖闪；须 Preserver/Bootstrap/holder 架构正修。（sources: v14708-rotation-page-state-preserve; memory-okf-dedup; supersedes:mem-106）
- **mem-122** · scene: shape-aa-no-arc · since 2026-08-14 · high — 圆边 AA 须背板与光晕同一条 SDF 覆盖率；Kyant clip 用 AABB Outline，真圆弧留给 lens。禁止 arcW/额外弧线/keepout/每帧 SDR RuntimeShader DstIn/16px 宽带覆盖率。（sources: v14713-liquid-fusion-edge-light）
- **mem-125** · scene: glass-fg-contrast-no-scrim · since 2026-08-17 · high — 玻璃背板对比只改前景 token/icon，禁止调 Menu/BottomBar scrim/blur 或拆 Backdrop。（sources: v14715-batch1-unified-ai-feed; memory-okf-dedup）
- **mem-134** · scene: glow-no-sdr-hold-warmup · since 2026-08-18 · high — 禁止首次手势走 SDR、禁止按满光晕等 HDR、禁止竖屏空闲预热满屏 glow GL。（sources: v14716-npu-mainlite-cleanup-glow-feed-cache）
- **mem-173** · scene: video-never-hdr-badge · since 2026-08-26 · high — 视频块与封面永不打 HDR 角标。（sources: v14720-island-livephoto-article-media）
- **mem-170** · scene: live-hdr-coexist-no-degrade · since 2026-08-26 · high — Live+HDR 须同时可开；禁为性能/冲突静默关 Live 或关 HDR；总开关关仅 HDR 回落 SDR，Live 仍播。（sources: v14720-island-livephoto-article-media）
- **mem-200** · scene: frosted-chrome-fill-no-rollback · since 2026-08-29 · high — 禁止借采样重构回滚 `frostedChromeBarColor` / `GradientCardFrostedMaterialFillAlpha`（主题色/微白与 HDR 槽正交）。（sources: v14803-unified-glass-sampling-rss-hdr）
- **mem-211** · scene: dcs-upgrade-full-rewrite · since 2026-08-31 · high — `FORMATTER_VERSION` 升级须覆盖安装窗内写完文章+Feed 展示副本再进首页；新安装不扫空库、不弹升级窗。（sources: v14805-dcs-latin-word-digit-spacing）
- **mem-212** · scene: dcs-sidecar-lifetime · since 2026-08-31 · high — 列表移除/7 天 prune/清资讯缓存须连坐删文章+Feed 展示副本；单篇重载只删文章副本，禁止把 Feed 副本无条件塞进 `deleteArticleBlockCaches`。（sources: v14805-dcs-latin-word-digit-spacing）
- **mem-276** · scene: list-mode-switch-no-heap-reorder · since 2026-10-05 · high — 资讯页在 AI 分流和普通列表之间切换不得重排主题组；已关注组不得因此被抬到时间带前面。（sources: v14907-detail-optimizations）

## 用户强调

- **mem-331** · scene: perf-plan-worst-case-articles · since 2026-12-15 · high — 性能方案禁止乐观估算开销。必须按极端资讯推算并实测：几百张图、几十张 HDR 与实况大图、上千个文字块；按单层或单项实测开销乘到最坏数量，超出一帧预算就不交付、换方案。（sources: v15101-article-body-perf）
- **mem-320** · scene: volc-credential-bundle-history · since 2026-11-29 · high — 火山私人字段历史按一整套增减，禁止按单字段各记一条。（sources: v15010-rss-open-source）
- **mem-321** · scene: open-source-cloud-credentials · since 2026-11-29 · high — 开源保留固定资源号与固定 App-Key；私人字段不得写死，未配置不得回退内置值。（sources: v15010-rss-open-source）
- **mem-318** · scene: residency-must-not-block-refresh · since 2026-11-26 · high — 端侧模型驻留不得挡住离开超过 30 分钟后的资讯自动刷新。禁止为此关掉驻留或拆玻璃按压。搜索模式仍不能下拉。（sources: v15009-detail-optimizations）
- **mem-140** · scene: model-residency-cpu-only · since 2026-08-22 · high — 驻留开关仅 CPU 后端预载/跳过空闲卸载；OpenCL 不得靠此开关常驻；默认关，升级 true→false。（sources: v14717-cpu-residency-npu-dead-cleanup）
- **mem-005** · scene: image-cache-authoritative · since 2026-06-27 · high — 「已缓存」以 ImageCacheRepository/DataStore 为准，Coil miss 须从 Repository 灌回，非仅 Coil 命中。（sources: info-card-cache-ui-glass-14620）
- **mem-010** · scene: llm-prompt-quality · since 2026-06-28 · high — 禁止通过缩短收藏/标签 LLM 输入正文换端侧性能；须从 OP_ENCODER 缓存隔离、调度让步、JSON 修复、会话 reset 等路径优化。（sources: stabilize-ai-task-routing-and-inference）
- **mem-015** · scene: unified-panel-gesture · since 2026-06-28 · high — 统一面板正文滚动不得驱动 sheet 收起；把手部分下拉后上滑松手须回弹展开；遮罩/模糊须跟手渐变（blur 与 dim 同源 scrim，draw 阶段更新 GraphicsLayer）。（sources: unified-panel-gesture-ai-insight-batch-closeout; v14706-overlay-backdrop-follow-hand）
- **mem-022** · scene: ai-insight-debug-discipline · since 2026-06-30 · high — 修 AI 速览须先拉 logcat 再改；禁止 pending/phase 补丁式双入口（kick+resume）。（sources: ai-insight-batch-handoff-scheduler; session）
- **mem-029** · scene: capability-userstop-separation · since 2026-06-30 · high — 用户列表取消设 `userStopRequested`；能力 disable 不设，以便 re-enable 自动 schedule。（sources: foreground-capability-lifecycle）
- **mem-047** · scene: rules-not-verbal-promise · since 2026-07-04 · high — 铁律/禁令须写入 `.cursor/rules/`；禁止仅会话口头「记下了」。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents）
- **mem-082** · scene: opacity-weaken-means-more-opaque · since 2026-07-11 · high — 「透明度减弱」= 更不透（提高 scrim），不是更透。（sources: v14706-backdrop-liquid-glass-c）
- **mem-083** · scene: upgrade-full-session-summary · since 2026-07-11 · high — UPGRADE/README 版本条目须覆盖本会话全部大主题（含液态玻璃正式引入），禁止薄摘要敷衍。（sources: v14706-backdrop-liquid-glass-c）
- **mem-084** · scene: press-z-order-follow-rules · since 2026-07-11 · high — 按压态层级须高于当前显示区内相邻组件；须遵循 chip-press / interactive-chrome 规则，禁止口头答应不落地。（sources: v14706-backdrop-liquid-glass-c）
- **mem-116** · scene: no-unauthorized-colormode-flash · since 2026-07-18 · high — 禁止擅自为 `window.colorMode` 切换加黑遮罩淡出等未授权视觉手段；仅用户本轮书面要求才可加。（sources: v14709-local-hdr-display-arch）
- **mem-118** · scene: glass-on-glass-sample-freeze · since 2026-07-26 · high — 组件上组件（glass-on-glass）毛玻璃/液态玻璃采样角色矩阵（`GlassSampleSession`/`GlassSampleRole`）不得为降耗改错；DirtyGate 仅壳层（顶栏条/底栏/Rail/页级边渐隐主体），其上按钮/标签/chip/菜单算嵌套不挂 Gate。（sources: v14710-foreground-power-thermal）
- **mem-119** · scene: fusion-visual-veto-full-strip · since 2026-08-14 · high — 邻域融球/邻居内缘光真机否决后须整段拆除源码与单测，禁止留开关或半残交互场。（sources: v14713-liquid-fusion-edge-light）
- **mem-120** · scene: menu-not-from-press-deform · since 2026-08-14 · high — UnifiedMenu 四象限落点不是从按压形变弹出；不得把象限 QA 当「从形变长出」验收。（sources: v14713-liquid-fusion-edge-light）
- **mem-121** · scene: glow-softness-narrow-core · since 2026-08-14 · high — 光晕柔化须窄核基线 + 叠加项；禁止把 HDR/SDR 统一到宽核；柔球须有符号距离 `dist−ρ`，禁止 `dist/ρ` 碎成孤立亮点。核边靠次级 halo 盖对比，禁止摊 sigma 或加大 SmoothUnionK。（sources: v14713-liquid-fusion-edge-light）
- **mem-123** · scene: glow-breath-hold · since 2026-08-14 · high — 按住无论是否移动都要呼吸（瓣心距脉冲 + 柔球慢旋）；禁止抬峰值、铺满组件、退回宽核。（sources: v14713-liquid-fusion-edge-light）
- **mem-126** · scene: cleanup-copy-short-irreversible · since 2026-08-17 · high — 清资讯缓存确认文案必须短且写明不可恢复；清理后倒计时用 UnifiedDialog 不可关，不用 toast。扩删展示副本时确认文案与倒计时不得改写。（sources: v14715-batch1-unified-ai-feed; v14805-dcs-latin-word-digit-spacing; memory-okf-dedup; supersedes:mem-127）
- **mem-128** · scene: home-status-menu-no-leading-icon · since 2026-08-17 · high — 「全部状态」菜单四项不要 leading icon；禁止擅自换成与未读/已读无关的图标。（sources: v14715-batch1-unified-ai-feed）
- **mem-129** · scene: on-device-decode-stable · since 2026-08-17 · high — 连续任意次端侧任务（含 JSON 重试）decode 除热控外不得掉档，须正常速度与质量。（sources: v14715-batch1-unified-ai-feed）
- **mem-135** · scene: npu-removal-orthogonal · since 2026-08-18 · high — 拆除旧 QNN/NeuroPilot NPU 路径不得影响 CPU/OpenCL/Main/Hexagon 任何逻辑。（sources: v14716-npu-mainlite-cleanup-glow-feed-cache; v14804-debug-disk-log-npu-dead-cleanup）
- **mem-136** · scene: glow-release-keep-feel · since 2026-08-18 · high — 普通点击光晕消散须保持改前 640ms + 2.2 淡入；禁止为修切 TAB 全局改短/改硬。首次切 TAB 快散是横竖屏/父子级同一问题，禁止当成仅竖屏。（sources: v14716-npu-mainlite-cleanup-glow-feed-cache; memory-okf-dedup; supersedes:mem-137）
- **mem-180** · scene: req-deliver-phase7-full-session-memory · since 2026-08-29 · high · phases:1-6 — Phase 7 必须先把本 change **整段会话**（Explore→QA 全部操作、踩坑、回退、真机、单测债务、用户纠正）写成 `session-memory-digest.md`，再入库 memory+OKF；禁止只搬运 `memory-candidates.md`。（sources: v14720-island-livephoto-article-media; v14803-unified-glass-sampling-rss-hdr; memory-okf-dedup; session）
- **mem-196** · scene: media-badge-no-page-portal · since 2026-08-29 · high — HDR/LIVE 角标必须就地画在媒体表面；禁止页源外 portal/Host。用户已两笔回退。（sources: v14803-unified-glass-sampling-rss-hdr）
- **mem-181** · scene: memory-conflict-ask-user · since 2026-08-26 · high · phases:1-6 — 新 memory 与既有 `mem-*` **同 scene 矛盾**时须 **AskQuestion 交用户决策**；禁止静默覆盖或只写候选不晋升。（sources: v14720-island-livephoto-article-media; session）
- **mem-188** · scene: req-deliver-gmem-every-instruction · since 2026-08-29 · high · phases:1-6 — Phase 1–6 每条用户指令处理前必须 G-MEM：index 按 phase + **域包强制命中** + `okf-rag.sh query --gmem`；禁止跳过、禁止凭聊天印象乱改。（sources: session; req-to-deliver G-MEM; memory-okf-dedup）
- **mem-184** · scene: scope-qa-contract-stop1 · since 2026-08-26 · high — QA 验收合同以 STOP_1/proposal 收窄范围为准；禁按 INIT 原文「全站图片/视频封面 HDR」打回。（sources: v14720-island-livephoto-article-media）
- **mem-202** · scene: debug-session-sha-clear · since 2026-08-30 · high — Debug 会话 zip 须写完并 SHA 对读一致才清空；失败/成功都用短 toast，卡内不写结果句。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-203** · scene: debug-logcat-pump-required · since 2026-08-30 · high — 本进程 logcat 泵读不到则不得发版；禁止只靠推理 mirror 顶替。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-209** · scene: npu-settings-vocab-keep · since 2026-11-05 · high — 旧 NPU 文案可留在历史展示；存储档 `npu` 归一为 CPU，不得再当可选加载档。Hexagon 是另一档，机型支持时可另选。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-242** · scene: capability-disabled-honest-state · since 2026-09-06 · medium — 能力被用户关闭导致后台任务无法运行时，UI 状态须诚实显示「不可用 + 原因」，不得显示误导性「已暂停」；pending 标记保留，开启能力后自动续跑。（sources: v14810-system-fixes）
- **mem-253** · scene: home-ai-ordinary-cards · since 2026-09-15 · high — 首页 AI 分流必须是普通资讯卡 + 同一套 DCS；禁止另做堆卡大图加瘦行。（sources: v14902-ai-feed-topic-clusters）
- **mem-272** · scene: cold-start-date-filter-clears · since 2026-09-20 · high — 冷启动首页日期筛选与已读未读一样回到全部；磁盘可留日期键，首屏必须清日期。（sources: v14904-feed-card-soft-motion）
- **mem-301** · scene: miniplayer-ring-scrub · since 2026-11-22 · high — 迷你播放器进度环在手指还按着卡片进度条时跟着转，真机否决。只回退这一笔；松手、快进、快退后的缓动保留。（sources: v15006-miniplayer-dark-page-motion）
- **mem-340** · scene: study-habit-kicker · since 2026-12-27 · high — 书房摘要卡顶部小字必须写「本周我的习惯」，不得再写 AI 画像或阅读洞察。（sources: v15105-habit-insight-prevec）
- **mem-334** · scene: habit-card-aurora-no-radius · since 2026-12-24 · high — 习惯页和书房摘要卡进出过渡底色保持极光，不得中途铺纯色或发黑。用户没要求时不得改统一卡片圆角。（sources: v15104-study-habit-usage）

## 历史反复

- **mem-044** · scene: unified-circle-shadow-octagon · since 2026-08-31 · high — 顶栏/卡内圆钮玻璃、描边、阴影须与胶囊同源（BackgroundLayer+Foreground；顶栏 floating / 卡内 0.5dp）；圆钮平台阴影 `clip=true` 防八边形。禁止径向软阴影另起一套，禁止为对齐关 blur/关形变。（sources: v14702-unified-glass-feed-notifications; v14805-dcs-latin-word-digit-spacing; post-phase5-incidents）
- **mem-213** · scene: dcs-feed-no-raw-fallback · since 2026-09-20 · high — Feed 卡禁止未格式化原文顶上；刚刷到须在写入管线算一次落盘一次后再进可见列表；禁止视口预热与滑动先原文。组成员/异常证据标题只认快照 DCS（与 RSS 原文不同才拷）；Factory/peek 禁止 `fillFromDisk`；禁止把 `item.title` 塞进 `formattedTitles`。（sources: v14805-dcs-latin-word-digit-spacing; v14904-feed-card-soft-motion）
- **mem-045** · scene: article-fullscreen-image-freeze · since 2026-07-04 · high — 全屏看图走 `ArticleFullscreenGallery*` + 锚点注册表 + Coordinator；禁止退回会卡死的旧路径。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents; phase7-supplement）
- **mem-046** · scene: article-back-to-top-motion · since 2026-07-04 · high — 文章回顶 overlay/正文层与 postScrollMotionSuppressMs 反复改错；禁止对齐 HEAD 修回顶动效。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents）
- **mem-049** · scene: unified-menu-systemic-only · since 2026-07-04 · high — UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站同一管线，文章页特判仅作对照不得复制分支。对齐须唯一函数 `resolveMenuCornerAlignment`，call site 不得传 `popupAlignment`。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents; v14713-liquid-fusion-edge-light）
- **mem-089** · scene: scheme-c-hairline-no-kill-lens · since 2026-07-11 · high — 方案 C 中心细线禁止用关 lens「修」掉折射色散；须保留玻璃质感换修法。（sources: v14706-backdrop-liquid-glass-c）
- **mem-090** · scene: feed-refresh-second-cold-start · since 2026-07-11 · high — 已拉取新资讯本轮列表不更新须第二次冷启动 — bootstrap 优先旧快照 + defer 早标 lastLoaded。（sources: v14706-backdrop-liquid-glass-c）
- **mem-091** · scene: triage-card-half-height-jump · since 2026-07-11 · high — 修 Feed 后冷启动分流卡半张矮高再跳高 — restore 前须有数据收起高占位。（sources: v14706-backdrop-liquid-glass-c）
- **mem-112** · scene: rotation-topbar-flash · since 2026-07-14 · high — 旋转顶栏底板闪/内容上跳：禁 `key(orientation)` 重建 Backdrop；顶栏高度须进程级 holder；勿靠延长 freeze。（sources: v14708-rotation-page-state-preserve; memory-okf-dedup）
- **mem-199** · scene: foreground-host-source-always-warm · since 2026-08-29 · high — 禁止「只给可见前台建源」（进出场两层都要录）。常驻预热因功耗回退，勿再当默认；`active` 挡空 overlay 报名，当前仍按 active 建源。（sources: v14803-unified-glass-sampling-rss-hdr）
- **mem-206** · scene: page-body-capsule-skipnested · since 2026-08-30 · high — 用户说「样式/颜色」时禁止改调用组件；页内无显式底色的 `UnifiedCapsuleButton` 用 SkipNested 对齐卡内，禁止换成 `UnifiedOptionValue`。（sources: v14804-debug-disk-log-npu-dead-cleanup）

## 架构锚点

- **mem-330** · scene: article-body-text-layer-groups · since 2026-12-15 · high — 正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组各占一层；图片、HDR、实况、视频、嵌入、公式、SVG、折叠块与含行内图的块不入组不套层；分组前缀稳定，补块不换组。实测主线程画文字采样 242→15，渲染线程每帧基本不变。（sources: v15101-article-body-perf）
- **mem-332** · scene: usage-duration-count-states · since 2026-12-24 · high — 使用时长只在前台、后台出声播客、推理正在跑、预向量化正在跑时累计；排队、暂停、播完不算。前后台同时满足只加一份。离开立刻存，计时期间每分钟再存。杀进程只用上次已存时长。（sources: v15104-study-habit-usage）
- **mem-313** · scene: anomaly-evidence-cached-link · since 2026-11-25 · high — 异常组时间轴对本地资讯的身份在证据链写入分组时记下；组装分组只补空白，不覆盖已有链接；首页打开不再整表重扫。（sources: v15008-detail-optimizations）
- **mem-142** · scene: npu-dead-cleanup · since 2026-08-22 · high — 旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMake 不得随包拷 QNN/NeuroPilot；安静窗保留通用 20s/45s（勿以 NPU 命名）。Hexagon 是现行 DSP 档，不在这条拆除范围。（sources: v14717-cpu-residency-npu-dead-cleanup; v14804-debug-disk-log-npu-dead-cleanup）
- **mem-210** · scene: inference-cpu-backend-icon · since 2026-08-30 · high — 推理任务 CPU/`mnn_cpu` 标签须 `DeveloperBoard`；禁止与「端侧」Memory 共用 icon。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-006** · scene: feed-cover-coordinator · since 2026-06-27 · high — Feed 封面须单例 Coordinator + 优先 DataStore 灌 Coil；多 Screen 同 URL 共享代际/退避/永久 logo 状态。（sources: info-card-cache-ui-glass-14620）
- **mem-007** · scene: cold-start-feed-stable · since 2026-06-27 · medium — 冷启动稳定窗（~8s）只 defer 列表全量替换，不 defer 后台 `refreshFeeds` 网络 fetch。（sources: info-card-cache-ui-glass-14620; session-adhoc）
- **mem-013** · scene: feed-pending-flush · since 2026-06-28 · high — Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`schedulePendingFeedRefreshFlush`），不可仅依赖后续 flow 发射；**flush 写入 UI 后**须补 post-refresh heavy IO（含预向量化）与 inbox triage bump（`applyDeferredFeedRefreshToUi`）。（sources: stabilize-ai-task-routing-and-inference; v14705-postrelease-session-fixes）
- **mem-017** · scene: foreground-task-lease · since 2026-06-28 · high — 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted`、`reportToInferenceTaskList=false` 裸云端请求，禁止单场景补丁或按 taskType 特判。并行复现须查 `lease_granted`/`lease_released` 时序，不能只看 UI phase。（sources: foreground-task-executor-lease; session; memory-okf-dedup; supersedes:mem-018; supersedes:mem-019）
- **mem-023** · scene: ai-insight-batch-scheduler · since 2026-06-30 · high — AI 速览 pending/worker/handoff 唯一权威：`AiInsightBatchScheduler` + `scheduleExecutionMutex`；VM 禁止裸 merge/clear pending。（sources: ai-insight-batch-handoff-scheduler）
- **mem-026** · scene: capability-lifecycle-batch-stop · since 2026-06-30 · high — 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `evictTasksForDisabledCapability` 裸 `taskCancelled` 清 snapshot。（sources: foreground-capability-lifecycle）
- **mem-034** · scene: prevec-npu-contention-source · since 2026-08-22 · high — 争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWorkBlockers`。档位 CPU/GPU/Hexagon/NONE。同档且主模型已加载才等生成空闲。两边都是 Hexagon 时，让路放开后先卸闲置主模型，向量化再上 DSP。`embeddingTouchesNpu` 不得作让路条件。（sources: inference-queue-bug-b-crash-prevec-npu-refactor; v14717-cpu-residency-npu-dead-cleanup）
- **mem-035** · scene: per-task-state-flow · since 2026-07-01 · high — N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow（coordinator 维护 `ConcurrentHashMap<String, MutableStateFlow<InferenceTaskState?>>`，`updateQueueState` 后 diff 旧新只更新变化的 task flow，未变化的 task flow 不发射）。（sources: ai-insight-batch-filter-fix）
- **mem-058** · scene: display-copy-gateway · since 2026-07-06 · high — 用户可见文案格式化唯一入口 `DisplayCopyGateway`；Screen/business/unified 禁止直调 `DisplayCopyFormatter` 或 display 包装外裸 Material3 `Text`。（sources: v14704-unified-bugfix-image-cache-dcs）
- **mem-069** · scene: bottom-toolbar-unified-capsule · since 2026-07-09 · high — 竖屏 TAB 底栏与编辑模式操作栏须共用 `UnifiedBottomCapsuleBar` + `ui/business/` 业务项；禁止 Screen 自建 LazyRow/SpaceBetween 底栏或 duplicate frosted 壳。（sources: v14705-unified-bottom-toolbar-destructive-chrome）
- **mem-070** · scene: unified-interactive-chrome-physics · since 2026-07-09 · high — 按压形变/缩放/光晕物理须 `UnifiedInteractiveChromePhysics` + `UnifiedInteractiveChromeState`；`UnifiedButtonPressEffect.kt` 已删，禁止复活或旁路 duplicate 内核。（sources: unified-interactive-chrome-physics; v14706-backdrop-liquid-glass-c）
- **mem-073** · scene: interactive-chrome-preview · since 2026-07-09 · high — 底栏 TAB/Rail/菜单滑动预选中须 `isPreviewed` + `performUnifiedInteractiveChromePreviewHaptic()`；禁止各组件自建振动分支。（sources: unified-interactive-chrome-physics）
- **mem-092** · scene: liquid-glass-blur-backend-policy · since 2026-08-29 · high — 独立 VRI 背板唯一策略 `LiquidGlassBlurBackendPolicy`：有 Backdrop→C，无源→TintOnly；禁止 Haze。（sources: v14803-unified-glass-sampling-rss-hdr; supersedes:mem-092）
- **mem-093** · scene: liquid-glass-backdrop-locals · since 2026-07-11 · high — Page/TopBar/MenuSample/Overlay/Card Backdrop CompositionLocal 分离，禁止自采样环。（sources: v14706-backdrop-liquid-glass-c）
- **mem-094** · scene: feed-warmup-prefer-warmed · since 2026-07-11 · high — `ensureFeedCacheWarmedForUi` 优先 `warmedSnapshot`；defer 禁止提前 lastLoaded；`scheduleFeedUiDiskReconcile`。（sources: v14706-backdrop-liquid-glass-c）
- **mem-099** · scene: glass-sample-session · since 2026-07-12 · high — L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBarList/MenuSample/Card/OverlayExport/Gallery）；薄委托现有 CompositionLocal，禁旁路 `LiquidGlassBlurBackendPolicy` 或合并 Page/Overlay 源；单测须锁 resolve 与 legacy 等价。（sources: v14707-glass-pipeline-arch）
- **mem-100** · scene: overlay-capture-stack · since 2026-07-12 · high — 嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdrop 注入内层 `LocalPageContentBackdrop`；深度>2 降级 TintOnly；禁 fallback 链到 page 背后 backdrop。（sources: v14707-glass-pipeline-arch）
- **mem-101** · scene: ui-performance-protect-window · since 2026-07-12 · high — `UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 错峰；保护窗 bounded（overlay 可见 + fling + 280ms tail）；玻璃 blur/lens/deform 参数不变；chrome 禁订阅端侧推理状态。（sources: v14707-glass-pipeline-arch）
- **mem-109** · scene: rotation-page-state-preserver · since 2026-07-14 · high — 横竖屏 remount 状态经 `RotationPageStatePreserver`+`RotationDataBootstrap`；禁止合并竖屏 overlay 与横屏 Compose 树，禁止改 BackHandler/子栈路由。（sources: v14708-rotation-page-state-preserve）
- **mem-117** · scene: local-hdr-main-window-sdr · since 2026-07-18 · high — 主窗口保持 SDR；HDR 仅局部（全屏 Activity/窗口 colorMode、内联 SurfaceView per-layer、光晕 overlay）；整窗 `colorMode=hdr` 禁用于 MainActivity。（sources: v14709-local-hdr-display-arch）
- **mem-130** · scene: unified-menu-anchor-trigger · since 2026-08-17 · high — UnifiedMenu 锚点取父 Box 而非触发控件；SettingRow 须把 Menu 挂右侧值区。（sources: v14715-batch1-unified-ai-feed）
- **mem-138** · scene: on-device-single-running · since 2026-09-01 · high — 端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向量、或预计算成为第三件。排队/暂停可并存。（sources: v14806-ai-search-semantic-priority; v14716-npu-mainlite-cleanup-glow-feed-cache）
- **mem-183** · scene: kyant-backdrop-not-island-widget · since 2026-08-26 · high — Maven `backdrop` **不含**导航岛；catalog `LiquidBottomTabs` 仅为参考，岛运动学/命中须自实现。（sources: v14720-island-livephoto-article-media）
- **mem-186** · scene: bottom-capsule-island-stack · since 2026-08-29 · high — 底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染色层须兄弟叠放（岛禁止做 layerBackdrop 子节点，否则 SIGSEGV）。竖屏底栏不得被页级采样源整树包裹，AdaptiveScaffold 仅内容区挂源。外条禁止整板 PanelHost/OuterTransform；禁止 Haze 冒充 C。速度形变在岛 layerBlock，禁混进手指 reach。（sources: v14720-island-livephoto-article-media; memory-okf-dedup; supersedes:mem-161; supersedes:mem-162; supersedes:mem-163; supersedes:mem-067）
- **mem-193** · scene: skipnested-merges-hdr-slots · since 2026-08-29 · high — `SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdrops`；HDR 角标须在 `MediaCapabilityBadgeRow` 内清 SkipNested（禁止 portal）。曾掐静图槽致角标采空、实况因宿主另清仍正常——禁只改验证页或抄实况外包。（sources: v14803-unified-glass-sampling-rss-hdr; memory-okf-dedup; supersedes:mem-197）
- **mem-194** · scene: nested-layerbackdrop-forbidden · since 2026-08-29 · high — 弹窗/面板/普通卡/渐变卡/实况封面禁止 `rememberLayerBackdrop`；全屏画廊仅 overlay 本次调用建源。实况封面 HDR Surface 与页源分离，挖洞走 `ReportHdrGlassSampleSlot`。（sources: v14803-unified-glass-sampling-rss-hdr; memory-okf-dedup; supersedes:mem-171）
- **mem-195** · scene: menu-current-full-page-source · since 2026-08-29 · high — UnifiedMenu 禁止 `MenuSampleOrigin`；顶栏与页内一律当前全页源。顶栏禁止 KeyTopBar portal。（sources: v14803-unified-glass-sampling-rss-hdr）
- **mem-198** · scene: layerbackdrop-sites-not-mergeable · since 2026-09-01 · high — Page / 前台 Host / TopBar list / 画廊 / Island tabs / Switch·Slider 轨的 `rememberLayerBackdrop` 不可合并；禁把 list 并进 Page。MenuSample/OverlayExport 是采全页的角色名，不是再录一份全页。（sources: v14806-ai-search-semantic-priority; v14803-unified-glass-sampling-rss-hdr）
- **mem-189** · scene: provide-unified-list-scroll · since 2026-08-26 · high — 资讯/播客/设置主列表/设置 Lazy 子页滚动会话唯一入口 `ProvideUnifiedListScroll`；薄封装可保留，禁 Screen 层永久分叉 FastScrolling。（sources: v14802-unified-list-scroll-arch）
- **mem-216** · scene: ai-search-embed-load-exempt · since 2026-09-01 · high — 用户主动 AI 搜索的向量加载不得套安静窗/界面保护窗/自身队列忙；保护窗只让预计算错峰。（sources: v14806-ai-search-semantic-priority）
- **mem-217** · scene: ai-search-no-wait-generation-idle · since 2026-09-01 · high — 交互 AI 搜索并行路径禁止等到整段生成结束；档位仍只问 `NativeInferenceContentionPolicy`，预计算路径不另写判断。（sources: v14806-ai-search-semantic-priority）
- **mem-234** · scene: topic-tag-selection-repo · since 2026-09-05 · high — 主题标签选择缓存走 `TopicTagSelectionRepository`（主题页与面板共用）；Screen/冷启动禁止直读 DataStore 预热该缓存。（sources: v14809-home-subscription-settings-vm）
- **mem-246** · scene: cli-pane-leftover · since 2026-09-10 · high — 大屏观察分左栏/右栏/leftover；首页 TAB 时右栏可仍是设置子页。首页相关判断以左栏为准，禁止把整窗写成已回首页。（sources: v14901-app-cli）
- **mem-248** · scene: cli-serial-run-no-journey · since 2026-09-10 · high — 连发由宿主机 `lsctl serial --id <场景> --run` 逐步跑已有命令；`--run` 不进套接字。目录不加 `journey.*`。套餐链接用 `$HIT_ARTICLE` / `$HIT_GALLERY` 从命中填，禁止写成占位网址。（sources: v14901-app-cli）

## 流程偏好

- **mem-323** · scene: github-push-after-phase7-main · since 2026-11-29 · high — 开源仓可先建空仓；合入与推送延后到收尾后经 main。推公开仓须干净树/公开导出：不得带 Spec、OKF、RAG；graphify-out、traces、密钥等私货同样不得上。本地仓库仍可提交 Spec/OKF（RAG 忽略）。（sources: v15010-rss-open-source）
- **mem-151** · scene: no-parallel-kotlin-compile · since 2026-08-22 · high — 本仓不要并行两个 Kotlin compile（debug+release），Kotlin daemon 会 OOM。（sources: v14719-unplanned-dep-bumps）
- **mem-145** · scene: toolchain-split-batch · since 2026-08-22 · high — 工具链大版本升须拆批：先 AGP+Gradle 门禁绿，再 BOM+Coil+版本；同分支顺序门禁，勿一次整包难归因。（sources: v14718-agp-compose-coil-bump）
- **mem-147** · scene: gradle-toolchain · since 2026-12-27 · medium — Gradle Daemon 已钉 toolchain 21，编译已钉 toolchain 25；工具链 change 的 UPGRADE/tasks 须写明这两个 JDK，避免贡献者只装其中一个。（sources: v14718-agp-compose-coil-bump; memory-cleanup-2026-12-27）
- **mem-182** · scene: regression-guard-needs-memory · since 2026-08-26 · high — 本 change 新增 `*RegressionTest`/源码锁须对应 memory 或 spec-drift；禁只剩单测无项目记忆。（sources: v14720-island-livephoto-article-media）
- **mem-190** · scene: list-scroll-wip-whitelist · since 2026-08-26 · high — 列表滚动 change 收编 WIP 须白名单；菜单/Dialog 等越界脏文件禁打进同 PR；密度等原排除项须 STOP 显式修订才可纳入。（sources: v14802-unified-list-scroll-arch）
- **mem-215** · scene: dcs-identity-skip-sidecar-deferred · since 2026-08-31 · high — 规范串与原文相同就跳过读副本：先不改；收益不明显且 miss 易空标题。（sources: v14805-dcs-latin-word-digit-spacing）

- **mem-231** · scene: screen-no-appcontainer-direct · since 2026-09-05 · high — 「Screen 禁直读 AppContainer」覆盖设置子页 + 首页 + 列表页（稍后读/主题/推理/不感兴趣/关注/问题盒/简报/洞察/播客切片）；铁律 `screen-no-appcontainer.mdc`；守卫 `HomeScreenSubscriptionGuardTest` / `SettingsScreenNoAppContainerGuardTest`；豁免仅三条进程门控。（sources: v14809-home-subscription-settings-vm）
- **mem-249** · scene: cli-html-plain-in-skill · since 2026-09-10 · high — 命令会话总结 HTML 每次都写；分段与表头用大白话（停在哪一页、左栏、右栏、还留着旧页）；跟 skill / `lsctl help|collect` 同一套说法，禁止另开 `.cursor/rules` 只放总结文案。（sources: v14901-app-cli）
- **mem-257** · scene: plan-canvas-already-locked · since 2026-09-17 · high — 用户已书面指定「按已有 plan/canvas 落地、不要再问范围」时，explore 记为先看现有方案；禁止把同一句话当未选题反复问。（sources: v14903-architecture-overhaul）
- **mem-258** · scene: explicit-version-after-stages · since 2026-09-17 · high — 用户明示目标版本时，「旧 plan 不 bump」让位于「七阶段完成后再写版本字段」；禁止把过期 plan 句当成禁 bump。（sources: v14903-architecture-overhaul）
- **mem-259** · scene: baselines-recipes-only · since 2026-09-17 · high — change 真机基线只留 `recipe.json` / `record.py`；会话、截图、完整 log、对照快照不入库、可删。（sources: v14903-architecture-overhaul）
- **mem-266** · scene: explore-not-stale-git-status · since 2026-09-20 · high — 探索不得把会话开始时的 `git status` 快照当成「现在还没提交」；已在仓库历史里的改动不是本 change 包袱。（sources: v14904-feed-card-soft-motion）
- **mem-293** · scene: cloud-call-timeout-60s · since 2026-11-21 · high — 所有 DeepSeek 云端请求整次等待统一 60 秒，不按能力再分档。长口播稿仍可能超时，不得借此改玻璃或形变。（sources: v15005-pane-motion-miniplayer-podcast）

## 实现陷阱

- **mem-339** · scene: insight-disclosure-graph · since 2026-12-27 · high — 关注和排斥倾向的披露必须是关系图：主题当枢纽，标签挂在所属主题下。真机否定星图或星云后整套撤掉，禁止再画三维星图。（sources: v15105-habit-insight-prevec）
- **mem-341** · scene: reading-facts-one-year · since 2026-12-27 · high — 未收藏阅读事实保留 1 年，只给读过、深度、主题占比、漂移、盲点计算。总结和分流提示词仍只看近 7 天。（sources: v15105-habit-insight-prevec）
- **mem-342** · scene: insight-merged-into-profile · since 2026-12-27 · high — 阅读洞察周期快照并进画像同一份存储。不感兴趣向量库仍独立，习惯页统计、导出和配置导入导出仍须带上，不能只看主向量库。（sources: v15105-habit-insight-prevec; v15104-study-habit-usage; supersedes:mem-337）
- **mem-344** · scene: insight-period-list-motion · since 2026-12-27 · high — 换周期时洞察卡高度跟着内容变，列表走统一位移。洞察卡和漂移卡不再套高度形变。（sources: v15105-habit-insight-prevec）
- **mem-338** · scene: anomaly-evidence-title-byline · since 2026-12-24 · high — 异常组外部证据卡标题只留报纸或网页标题，不得把记者署名和正文粘进去。（sources: v15104-study-habit-usage）
- **mem-336** · scene: embedding-validate-no-yield · since 2026-12-24 · high — 设置页 Embedding / Main 校验是用户主动操作，不得走后台让路门控。内存不够走 CPU 时，仍能推理的模型不得报失败。动态形状未完成时成功提示不加那一句。（sources: v15104-study-habit-usage）
- **mem-335** · scene: habit-summary-week-metrics · since 2026-12-24 · high — 书房摘要卡上的本周读过、平均深度、盲点和主题占比必须与习惯页选「本周」同一套计算。（sources: v15104-study-habit-usage）
- **mem-333** · scene: reading-insight-complete-phrase · since 2026-12-24 · high — 阅读洞察分类、漂移、盲点的点名必须是完整短语，最多 16 字，写不下就不用，禁止截半截。（sources: v15104-study-habit-usage）
- **mem-329** · scene: modifier-lambda-never-skips · since 2026-12-15 · high — 每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值相等的 `ModifierNodeElement` 数据类。逐字拼接字符串是平方级，长段落须只记起止、每段截一次。（sources: v15101-article-body-perf）
- **mem-328** · scene: compose-content-equal-list-swap · since 2026-12-15 · high — 内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深比。会话正文与页面已读出的正文内容相同时必须沿用同一个对象，看图与译文对齐也取这一份。（sources: v15101-article-body-perf）
- **mem-324** · scene: pdf-session-anchor-reading-line · since 2026-12-01 · high — 应用内 PDF 横竖屏须用阅读线页内比例做会话记忆；拆树瞬间第 1 页采样不得覆盖旧锚点；关篇等宿主 detach 再关文档；禁止用透明度藏阅读器等恢复。（sources: v15011-bugfix-batch）
- **mem-316** · scene: cli-hit-visible-leftover · since 2026-12-03 · high — 横屏右栏残留的设置子页即使当前栏目未选中，只要还在窗口里，调试包命中和读屏就必须保留。禁止只因未选中删掉返回钮。左栏可以不登记。（sources: v15009-detail-optimizations; v15012-article-body-fixes）
- **mem-317** · scene: pull-refresh-close-holding · since 2026-11-26 · high — 下拉刷新收起被打断时，回弹没走完不得先清「正在按住」而留下位移，否则胶囊停在「下拉刷新」。（sources: v15009-detail-optimizations）
- **mem-319** · scene: floating-portal-read-state · since 2026-11-29 · high — 交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .value；只靠闭包带过去的值宿主不会跟着变，冷启动回到顶部按钮就出不来。（sources: v15010-rss-open-source）
- **mem-304** · scene: cli-tap-visible-slice · since 2026-11-24 · high — 命令行要点某一行时，必须点它露出来、且没被顶栏、侧栏或系统手势带挡住的那一块。行不在树上就按既定方向甩，滑不动才换方向。禁止再写不看命中框的固定位置。（sources: v15007-landscape-left-island）
- **mem-306** · scene: landscape-island-is-portrait-island · since 2026-11-24 · high — 横屏左栏必须是竖屏底岛转成竖向。禁止另画一列 TAB。样式、间距、按压和光晕都跟竖屏岛，做出来不像就重做。（sources: v15007-landscape-left-island）
- **mem-307** · scene: island-slot-one-label · since 2026-11-24 · high — 岛上选中和未选中只能有一份字，避让只挪格内那一份。横屏太矮不做摄像头避让。一格最矮不低于迷你播放器，高屏可以更高。（sources: v15007-landscape-left-island）
- **mem-308** · scene: landscape-island-bottom-32 · since 2026-11-24 · high — 横屏岛和播放器整组贴屏幕底，离底 32dp，播放器在上，岛不让位。不是垂直居中。按压放大可以越过这 32dp，不得裁切。（sources: v15007-landscape-left-island）
- **mem-309** · scene: top-plate-no-fade-band · since 2026-11-24 · high — 父栏顶板不要 8dp 或更宽的渐隐。镂空跟着岛和播放器的形变。禁止为去掉浅色块把筛选行撤出左栏，也禁止私自把 8dp 改成 20dp。（sources: v15007-landscape-left-island）
- **mem-310** · scene: tab-switch-alpha-layer-extent · since 2026-11-24 · high — 换栏时伸进左栏的内容被裁，只关裁切不够。承载透明度的那一层要向左伸出左栏宽，缩放留在内层。（sources: v15007-landscape-left-island）
- **mem-288** · scene: migration-version-continuity · since 2026-11-17 · high — 版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记。（sources: v15001-design-refresh）
- **mem-289** · scene: home-search-exit-motion · since 2026-11-17 · high — 资讯页退出搜索时，列表顶距只用顶栏实测高度。禁止用筛选行完全展开后的估算高度抢先把摘要卡和列表顶到位。（sources: v15001-design-refresh）
- **mem-290** · scene: panel-trigger-scale-rejected · since 2026-11-17 · high — 面板不要缩放玻璃来假装从触发点长开。真机否定后保持底部升起。禁止改玻璃采样或拖拽期关玻璃来配合这种动画。（sources: v15001-design-refresh）

- **mem-286** · scene: unified-panel-open-content-size · since 2026-10-15 · high — 统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面板里的高度过渡直接到最终值；禁止改玻璃、把手或边距来躲。被日志否定的猜测不要留在代码里。（sources: existing-feature-optimizations）

- **mem-243** · scene: cli-finger-tap · since 2026-09-10 · high — CLI 多步必须打到真实命中点（DOWN 按住再 UP），禁止只写路由/开关终态；按住等待不得堵主线程。（sources: v14901-app-cli）
- **mem-244** · scene: cli-visible-gesture · since 2026-09-10 · high — 已在目标页/目标开关态也必须重放按压；已在前台禁止再起 CliWarmActivity，否则动画在暂停窗口播完用户只看到终态。（sources: v14901-app-cli）
- **mem-245** · scene: cli-switch-once · since 2026-09-10 · high — 开关命令只朝 `--enabled` 拨一次；已在目标态不得先拨反再拨回。（sources: v14901-app-cli）
- **mem-247** · scene: cli-dialog-blocks-open · since 2026-09-10 · high — 有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog.confirm`。禁止用清理数据的确认删除当通用弹窗夹具。（sources: v14901-app-cli）
- **mem-218** · scene: prevec-screenoff-exported-broadcast · since 2026-09-01 · high — 息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 ColorOS 上丢事件。（sources: v14806-ai-search-semantic-priority）
- **mem-219** · scene: prevec-keepalive-overlay-lifecycle · since 2026-09-01 · high — 1px 保活浮层必须保留。浮层在且 Activity 未 Resume 须判非交互；禁止拆浮层换续跑。NotStarted 不得计入 FGS 保活。（sources: v14806-ai-search-semantic-priority）
- **mem-220** · scene: prevec-full-profile-follows-mode · since 2026-09-01 · high — `RUNNING_FULL` 必须用 FULL 档；禁止因屏幕仍亮降成 CONCESSION。已是 FULL 时 ON_STOP 也必须再武装。（sources: v14806-ai-search-semantic-priority）
- **mem-221** · scene: prevec-keepalive-activity-onstop · since 2026-09-01 · high — ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onStop` 立刻武装保活，浮层在则 ON_START 不当作用户回应用。（sources: v14806-ai-search-semantic-priority）
- **mem-222** · scene: prevec-screenoff-oplus-force-release-wakelock · since 2026-09-01 · high — ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁止先 release 留空窗。（sources: v14806-ai-search-semantic-priority）
- **mem-223** · scene: prevec-screenoff-hans-lcdoff-freeze · since 2026-09-01 · high — ColorOS Hans LcdOff 可冻整个 UID。自启动/关联启动深链失败禁止回落应用详情冒充；只能打开设置搜索。禁止静音媒体假播放豁免。（sources: v14806-ai-search-semantic-priority）
- **mem-224** · scene: landscape-swipe-under-rail-same-card · since 2026-09-01 · high — 横屏左滑卡须仍在列表里跟手伸进已有全页源的 Rail 带。禁止藏树内卡再画进源、左栏叠第二张、只垫窗外采样。（sources: v14806-ai-search-semantic-priority）
- **mem-225** · scene: opencl-warmup-must-not-write-inference-history · since 2026-09-02 · high — OpenCL/warmup 完成禁止把 JNI 残留 MNN 指标写入推理历史；解析失败禁止空表覆盖。与 mem-207 相邻，不是同一 scene。（sources: v14807-data-upgrade-podcast-experience）
- **mem-226** · scene: home-tab-offscreen-skip-draw-keep-alive · since 2026-09-02 · high — 资讯 TAB 访问后须 keepAlive；完全离屏 skip-draw。禁止为少采玻璃卸树或关 Backdrop/形变。（sources: v14807-data-upgrade-podcast-experience）
- **mem-227** · scene: feed-ui-ahead-of-stale-snapshot · since 2026-09-02 · high — 首页内存列表已有、warmup/磁盘快照没有的 link 时禁止整表替换；启动自动刷新与手动刷新须共用 Job。与 mem-090 相关，不是同一 scene。（sources: v14807-data-upgrade-podcast-experience）
- **mem-228** · scene: podcast-bgm-full-remainder-loop-xfade · since 2026-09-02 · high — 分类 BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒；接点约 0.35 秒等功率交叉。禁止短裁 groove、禁止开头和自己交叉。（sources: v14807-data-upgrade-podcast-experience）
- **mem-229** · scene: podcast-auto-continue-pause-at-end · since 2026-09-02 · high — `pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得要求 transport 仍在播。禁止关曲尾暂停来连播。（sources: v14807-data-upgrade-podcast-experience）
- **mem-230** · scene: rss-conditional-get-skip-unchanged · since 2026-09-02 · high — RSS 未变须条件 GET（ETag/Last-Modified）跳过正文与源级 DCS；禁止未变源当全量刷新。（sources: v14807-data-upgrade-podcast-experience）
- **mem-235** · scene: feed-pubdate-retention · since 2026-09-05 · high — RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateFormat`/`DateTimeFormatter` 半截回退；同 link 刷新仅内容变才跟 RSS 时间（`FeedPubDateRetentionPolicy`）；禁止单源硬编码修时。（sources: v14809-home-subscription-settings-vm）
- **mem-236** · scene: topic-tag-chip-measure · since 2026-09-05 · medium — 主题标签网格分页测宽用 `TextPaint` 估算，禁止在滚动/进视野路径用 Compose `TextMeasurer`。（sources: v14809-home-subscription-settings-vm）
- **mem-214** · scene: dcs-feed-title-table-no-replace · since 2026-08-31 · high — Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list_titles.json` 灌表，单条 sidecar 仍是准绳，业务禁止 `getAll`。（sources: v14805-dcs-latin-word-digit-spacing）
- **mem-204** · scene: npu-pack-switch-is-dead-path · since 2026-08-30 · high — 旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `setup-mnn-llm.sh` 的 `MNN_QNN`。Hexagon HTP 随包是现行路径，不按本条拆除。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-205** · scene: autotest-three-tiers · since 2026-09-10 · high — 调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射同一后端。旧 autotest 剧本已拆除，不得加回。（sources: v14804-debug-disk-log-npu-dead-cleanup; v14901-app-cli）
- **mem-207** · scene: llm-warmup-wipe-counters · since 2026-08-30 · high — warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_us`/`sample_us`；收藏空壳最多同会话再生成 1 次、不 unload、阶段为「生成中（重新生成）」。（sources: v14804-debug-disk-log-npu-dead-cleanup）
- **mem-155** · scene: pane-divider-glow-confine · since 2026-08-22 · high — 分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCenterOverflow`。高亮走现有唯一 HDR 窗口光晕，由 shader `shapeMask` 裁进把手；禁止 `confineGlowToHostShape=true`，禁止另加采样层或第二条 HDR 渲染。（sources: v14719-unplanned-dep-bumps）
- **mem-156** · scene: article-table-gallery-walk · since 2026-08-26 · high — `orderedMediaGalleryItems` 须 walk `TableBlock`/`InlineImageSpan`；否则表内图不进全屏画廊与 hero 锚点。（sources: v14720-island-livephoto-article-media）
- **mem-157** · scene: article-media-original-bytes · since 2026-08-26 · high — 文章 Live/HDR 检测须保留原始文件字节；Coil 解码位图丢 XMP/尾部视频。（sources: v14720-island-livephoto-article-media）
- **mem-159** · scene: catalog-slider-no-self-backdrop · since 2026-08-26 · high — Catalog 滑条轨道 `drawBackdrop` 自采样会 HWUI 无限递归闪退；仅 thumb 白面 + gutter。（sources: v14720-island-livephoto-article-media）
- **mem-160** · scene: hdr-badge-decode-split · since 2026-08-26 · high — HDR 角标 `decodedHasGainmap` 在 `ArticleImageBlockContent`；HEIC 解码在 `LivePhotoStillHost`，单测须分文件锁。（sources: v14720-island-livephoto-article-media）
- **mem-164** · scene: bottom-island-catalog-drag · since 2026-08-26 · high — 岛拖动须 `DampedDragAnimation`+窗口坐标 `bottomCapsuleIslandFollowFinger`；松手 `CatalogBottomIslandSettleSpring`；禁立刻整数 snap `dragIndex`。（sources: v14720-island-livephoto-article-media）
- **mem-165** · scene: catalog-no-interactive-highlight · since 2026-08-26 · high — `UnifiedCapsuleButton`/`UnifiedCircleButton` 只借 Catalog **玻璃**；按压禁 `InteractiveHighlight`，须统一 chrome。（sources: v14720-island-livephoto-article-media）
- **mem-166** · scene: catalog-theme-primary-not-ios · since 2026-08-26 · high — Catalog 开关/滑条着色走主题 `primary`；禁抄 iOS 绿 `#34C759` / 滑条蓝 `#0088FF`。（sources: v14720-island-livephoto-article-media）
- **mem-167** · scene: hdr-glass-no-freeze-slots · since 2026-08-26 · high — `HdrGlassSampleBridge` 禁 `remember(slots)` 冻槽位/停 publish；滚动期 `onGloballyPositioned` 仍 publish layout+bitmap。（sources: v14720-island-livephoto-article-media）
- **mem-168** · scene: hdr-surface-host-scroll-not-global · since 2026-08-26 · high — `HdrGlSurfaceSafety` 仅认本栏 `hostListScrollInProgress`；禁全局 `ListScrollSession` 推迟邻栏 `setFixedSize`。（sources: v14720-island-livephoto-article-media）
- **mem-169** · scene: list-scroll-refcount · since 2026-08-26 · high — `ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgress` 互相覆盖。（sources: v14720-island-livephoto-article-media）
- **mem-191** · scene: ui-width-density-large-sw · since 2026-08-26 · high — sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数（本版 A/B 中点≈0.938）。（sources: v14802-unified-list-scroll-arch）
- **mem-172** · scene: article-tap-gallery-long-press-live · since 2026-08-26 · high — 正文图：**单击**进全屏 gallery、**长按**播 Live；须在 Coordinator 写死优先级。（sources: v14720-island-livephoto-article-media）
- **mem-174** · scene: media-badge-8dp-clip-in-image · since 2026-08-26 · high — HDR/Live 角标并排 8.dp；画不下 **裁在图内**；禁 `InteractiveChipPressPopup`。（sources: v14720-island-livephoto-article-media）
- **mem-177** · scene: article-preview-always-url · since 2026-08-26 · high — 文章预览 `shouldResolveRepositoryForArticlePreviewDisplay` 恒 false；预览走 URL，勿假设 dataModel 缓存路径。（sources: v14720-island-livephoto-article-media）
- **mem-178** · scene: show-press-finger-down-only · since 2026-08-26 · high — 光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgress=0` + `deferClockUntilFirstGlow`。禁止 `-1` 维持按压扩张，禁 `awaitingFirstGlowPresentation` 重开按压分支。（sources: v14720-island-livephoto-article-media; memory-okf-dedup; supersedes:mem-158）
- **mem-179** · scene: island-glow-no-shrink-for-neighbors · since 2026-08-26 · high — 岛光晕用岛自身 `shapeMask` 尺寸；禁砍半径/亮度「露邻项」（见 mem-076）。（sources: v14720-island-livephoto-article-media）
- **mem-185** · scene: live-crossfade-mem002 · since 2026-08-26 · high — Live 封面↔播放↔末帧切换须遵守 mem-002 静图/GIF crossfade 分叉，禁闪烁。（sources: v14720-island-livephoto-article-media）
- **mem-154** · scene: coil-prune-align-feed · since 2026-08-22 · high — 覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePolicy` 分叉，勿先改 OkHttp/Coil 网络栈。（sources: v14719-unplanned-dep-bumps）
- **mem-150** · scene: agp9-test-task-matching · since 2026-08-22 · high — AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.matching`.configureEach。（sources: v14719-unplanned-dep-bumps）
- **mem-149** · scene: okhttp-android-classpath-pin · since 2026-08-22 · high — OkHttp 5 在 Android classpath 上是 `okhttp-android`；钉点守卫须扫解析后的 `com.squareup.okhttp3:*`。（sources: v14719-unplanned-dep-bumps）
- **mem-146** · scene: kgp-agp-out-of-matrix · since 2026-08-22 · high — KGP 与 AGP 超出完整支持表时，须在 UPGRADE 写明当时版本，并区分 compile-red / runtime-red 停机，禁止视觉降级换绿。（sources: v14718-agp-compose-coil-bump）
- **mem-148** · scene: dialog-overlay-modulate-alpha · since 2026-08-29 · high — UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `CompositingStrategy.ModulateAlpha`；默认 Offscreen 会首开底板采空。Haze 已移除，禁止借此加回 Haze。（sources: v14718-agp-compose-coil-bump; memory-okf-dedup）
- **mem-143** · scene: capability-switch-hydration · since 2026-08-22 · high — AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先不画开关」；须预读或整页就绪后再首帧渲染。（sources: v14717-cpu-residency-npu-dead-cleanup）
- **mem-011** · scene: home-feed-sections-cache · since 2026-06-28 · high — 首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `computeSections`。文章页视频外跳返回后，切回「全部来源」仍须恢复全量，不得复用污染缓存。（sources: stabilize-ai-task-routing-and-inference; supersedes:mem-012）
- **mem-027** · scene: capability-insight-stub · since 2026-06-30 · high — `STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-enable 须 purge + `markRescheduleBatchPending`。（sources: foreground-capability-lifecycle）
- **mem-031** · scene: article-body-image-pipeline · since 2026-06-30 · high — 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用 `ArticleImageLoadPhase`，`ImageBlockView` 禁止分叉实现。（sources: article-content-video-fix）
- **mem-032** · scene: batch-empty-abort-reschedule · since 2026-07-01 · high — worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`；禁止依赖外部触发（如 `main-llm-load-end`）恢复，否则出现数十秒空窗。（sources: inference-queue-bug-b-crash-prevec-npu-refactor）
- **mem-036** · scene: suspend-fun-io-dispatch · since 2026-07-01 · high — `suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems` 在主线程跑 207 条正文过滤致 Davey 1220ms / Skipped 72 frames，须在 suspend 入口 `withContext(Dispatchers.IO)` 把重过滤与 I/O 移出主线程。（sources: ai-insight-batch-filter-fix）
- **mem-051** · scene: unified-overlay-glass-single-pipeline · since 2026-07-04 · high — Dialog/Panel blur/透明度对齐须改 UnifiedGlassSurface 等单点，禁止 Screen 局部 patch 导致弹窗/面板/顶栏分叉。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents）
- **mem-053** · scene: article-fullscreen-gallery-hero · since 2026-07-04 · high — 全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；**禁止**用全屏层 `graphicsLayer` scale/pivot 替代容器动画。（sources: v14702-unified-glass-feed-notifications; phase7-supplement）
- **mem-059** · scene: gradient-card-chrome-scope · since 2026-08-29 · high — 渐变摘要/分流卡内按钮/可选中标签 frosted 须 `GradientCardChromeScope` 内源；禁止用页 Feed 源或 `secondaryContainer` 实色冒充。Haze 已移除，禁止加回。（sources: v14704-unified-bugfix-image-cache-dcs; memory-okf-dedup）
- **mem-060** · scene: image-cache-keep-set · since 2026-07-06 · high — Coil keep set 禁止 per-px 全宽采样键爆炸；正文 HTTP URL 保留键须 bounded；冷启动 `collectImageCacheKeepSets` 须防 OOM。（sources: v14704-unified-bugfix-image-cache-dcs）
- **mem-062** · scene: prevec-watchdog-encode-lock · since 2026-07-07 · high — 预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标志并 `ensureRunning` 恢复主循环；禁止仅 cancel 协程 Job 留 encodeActive 僵尸锁。（sources: v14705-postrelease-session-fixes）
- **mem-064** · scene: overlay-backdrop-blur-draw-phase · since 2026-07-08 · high — 页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.renderEffect`（如 homeSnapshotLayer）；composition 传 Float + 外层 graphicsLayer 与离屏 snapshot 会导致不跟手。（sources: v14706-overlay-backdrop-follow-hand）
- **mem-074** · scene: interactive-chrome-deform-reach · since 2026-07-09 · high — 液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导致跟手割裂。（sources: unified-interactive-chrome-physics）
- **mem-095** · scene: dialog-backdrop-self-sample · since 2026-07-11 · high — Dialog exportedBackdrop 回落 LocalOverlayBackdrop 会自采闪退；须拆环保留输入栏对齐。（sources: v14706-backdrop-liquid-glass-c）
- **mem-096** · scene: frosted-extend-eats-content-gap · since 2026-07-11 · high — frostedDrawExtendTop 加在采样源会把整页内容上移吃掉顶栏 16dp 间距。（sources: v14706-backdrop-liquid-glass-c）
- **mem-097** · scene: backdrop-clamp-top-blur · since 2026-07-11 · high — Backdrop TileMode.Clamp 无 RenderEffect 时不扩 padding，顶边 blur 核被裁呈「丢 blur」。（sources: v14706-backdrop-liquid-glass-c）
- **mem-107** · scene: podcast-article-shared-lazyliststate · since 2026-07-14 · high — 播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` remount 后须捕获 mount 前位置并 `scrollToItem`；仅同 `rememberSaveable` key 仍会双实例/视觉回顶。（sources: v14708-rotation-page-state-preserve; memory-okf-dedup; supersedes:mem-108）
- **mem-110** · scene: selection-settle-dataSettled · since 2026-07-14 · high — `shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic.isNotEmpty()`）；禁止用恒含「全部」的 `topics.isNotEmpty()` 当 settled。（sources: v14708-rotation-page-state-preserve）
- **mem-113** · scene: unified-panel-symmetric-motion · since 2026-07-18 · high — 掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + hide 前再覆写对称 motion。（sources: v14709-local-hdr-display-arch）
- **mem-114** · scene: per-layer-hdr-gles · since 2026-07-18 · high — 本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `SurfaceView.setDesiredHdrHeadroom` + GLES/AGSL 输出 peak>1，禁依赖 lockHardwareCanvas 的 8bit Paint。（sources: v14709-local-hdr-display-arch）
- **mem-124** · scene: hdr-glow-follow-no-snapshot · since 2026-08-14 · high — 已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 SurfaceView，否则跟手卡。（sources: v14713-liquid-fusion-edge-light）
- **mem-131** · scene: favorite-summary-global-flag · since 2026-08-17 · medium — 收藏任务禁止只用全局 `favoriteAutoSummaryGenerating` 单旗标代表多篇；须按 link + 租约。（sources: v14715-batch1-unified-ai-feed）
- **mem-132** · scene: cpu-mmap-no-touch-pages · since 2026-08-17 · high — CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工作集：decode 从 ~14 掉到 ~4 tok/s，二次 generate 干净页被回收致掉档）。（sources: v14715-batch1-unified-ai-feed; memory-okf-dedup; supersedes:mem-133）
- **mem-139** · scene: glow-release-frame-cap · since 2026-08-18 · high — Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光晕消散须 withFrameNanos 且单帧最多吃 16ms。（sources: v14716-npu-mainlite-cleanup-glow-feed-cache）

- **mem-232** · scene: compose-snapshot-senseless-comparison · since 2026-09-05 · medium — Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时用 `@Suppress("SENSELESS_COMPARISON")`，不要为消警告加冗余条件。（sources: v14809-home-subscription-settings-vm）
- **mem-233** · scene: m3-internal-suppress-names · since 2026-09-05 · medium — 压 M3 internal（INVISIBLE_MEMBER/INVISIBLE_REFERENCE）告警不要再加抑制名（UNSUPPORTED/UNSPECIFIED 等），会引入第二条「UNSPECIFIED」告警；保留原有一对即可。（sources: v14809-home-subscription-settings-vm）
- **mem-237** · scene: coil-dynamic-network-gating · since 2026-09-06 · high — Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们做动态门控（pending 禁网、Referer 重试）时策略翻转不重发请求，已失败请求永久悬空；须 `key(...)` 重建 painter 或让 cacheKey/data 随策略变。（sources: v14810-system-fixes）
- **mem-238** · scene: coloros-hans-network-gate · since 2026-09-06 · high — ColorOS HANS 防火墙限制非前台 UID 联网（`activeNetwork` 无 VALIDATED）；冷启动「进程已起、UID 未完成 fg 切换」有 ~1s 窗口（log：`Destroyed live tcp sockets` → `state to fg`）。环境受限类跳过（网络/能力）必须配补偿重试，否则该次触发永久丢失。（sources: v14810-system-fixes）
- **mem-239** · scene: lifecycle-stable-state-debounce · since 2026-09-06 · high — ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 副作用（取消前台任务、启动后台运行）须再延迟 ~1s 提交，回前台撤销。（sources: v14810-system-fixes）
- **mem-240** · scene: scheduler-lock-no-long-run · since 2026-09-06 · high — 调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新快照补轮）。（sources: v14810-system-fixes）
- **mem-250** · scene: insight-cloud-lease-skip-merge · since 2026-09-15 · high — 首页 skip-merge 必须释放云端租约，不得绑在 bump 上；速览占 lane 空等分流会全卡死。（sources: v14902-ai-feed-topic-clusters）
- **mem-251** · scene: prevec-yield-jni-only · since 2026-09-15 · high — 预向量化让路只认端侧摘要 JNI 占用；云端摘要排队不得当 onDevice；占用计数须包住全部 return。（sources: v14902-ai-feed-topic-clusters）
- **mem-252** · scene: cli-no-empty-anomaly-alias · since 2026-09-15 · high — 旧异常条拆掉后禁止留 `home.anomaly.open` / `expand` 空壳令；组标题只留 `home.heap.title`。（sources: v14902-ai-feed-topic-clusters）
- **mem-254** · scene: home-heap-order-recency · since 2026-09-15 · high — 主题组按组内最新一篇分 24h/7天/更早，禁止用 NOW 档把旧堆顶到最前；组内仍是读>稍后>可跳过。（sources: v14902-ai-feed-topic-clusters）
- **mem-255** · scene: inbox-triage-incremental-pending · since 2026-09-15 · high — 自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合。（sources: v14902-ai-feed-topic-clusters）
- **mem-260** · scene: cli-chrome-clip-viewport-only · since 2026-09-17 · high — CLI 给列表卡让开顶底栏时，只裁落在列表视口内的滚动内容；竖屏文章 overlay 的关闭/菜单钮禁止一并裁。（sources: v14903-architecture-overhaul）
- **mem-262** · scene: process-graph-bind-must-guard · since 2026-09-17 · high — 新 ProcessGraph bind 必须有守卫并接到三阶段清单，禁止只靠全量单测碰巧扫到。（sources: v14903-architecture-overhaul）
- **mem-263** · scene: visible-for-tests-not-in-prod · since 2026-09-17 · high — 生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 Release。（sources: v14903-architecture-overhaul）
- **mem-264** · scene: gradle-doLast-no-task-project · since 2026-09-17 · high — Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好。（sources: v14903-architecture-overhaul）
- **mem-265** · scene: gallery-chrome-outside-source · since 2026-09-17 · high — 全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → prepareTree 栈溢出 SIGSEGV。禁止在源子树里把 `LocalInsidePageBackdropSource` 设成 false 冒充在源外。禁止为此拆玻璃 / tint-only / 关按压形变。（sources: debug-gallery-self-sample-20260917; related:mem-194; related:mem-186; related:mem-095）
- **mem-267** · scene: card-list-soft-shared-names · since 2026-09-20 · high — 多列表共用的进出/错开/弹簧位移必须叫 `CardListSoft*`；禁止 `HomeFeed*` / `newsFeed*` 冒充共用名。（sources: v14904-feed-card-soft-motion）
- **mem-268** · scene: empty-soft-list-keep-column · since 2026-09-20 · high — 柔和档列表空态须保持 `LazyColumn` 挂着、空态叠上；禁止卸成空 Box 换闪切。（sources: v14904-feed-card-soft-motion）
- **mem-269** · scene: article-waf-two-gates · since 2026-09-20 · high — WAF 浏览器门控与人机门控禁止揉成一个布尔；空白文档上的过期 token 不算过关；未确认人机禁止 skip OkHttp；落盘失败不得 Failed 拆人机窗。（sources: v14904-feed-card-soft-motion）
- **mem-270** · scene: offscreen-stay-enter-in-place · since 2026-09-20 · high — 屏外仍留下的卡必须就地淡入，禁止从旧下标弹簧飞过来冒充柔和。（sources: v14904-feed-card-soft-motion）
- **mem-273** · scene: article-waf-tip-fulltext-close · since 2026-09-20 · high — 文章验证 tip 以全文已在收口，禁止跟解锁倒计时挂死，禁止为 tip 另开 API。（sources: v14904-feed-card-soft-motion）
- **mem-274** · scene: cold-start-tab-layer · since 2026-09-23 · high — 冷启动抠耗时不得把离屏 TAB 整棵卸出树，否则第一次切过去会现挂整页。（sources: v14905-ai-triage-merge-ignore）
- **mem-275** · scene: home-filter-vs-snapshot · since 2026-09-23 · high — 来源/日期/状态筛选不得改已存组序；本次进程里筛选仍要生效，冷启动恢复默认。（sources: v14905-ai-triage-merge-ignore）
- **mem-277** · scene: triage-refresh-tip-one-source · since 2026-10-05 · high — 分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住再消失。（sources: v14907-detail-optimizations）
- **mem-278** · scene: heap-move-persist-first-screen · since 2026-10-05 · high — 更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组。（sources: v14907-detail-optimizations）

- **mem-279** · scene: keepalive-overlay-idle · since 2026-10-13 · high — 1px 保活窗仅「已武装」不得单独显示。没有推理、没有预向量化余量、也不在等资讯缓存时必须收；等缓存或仍有余量必须留。退后台仍武装。（sources: v14908-debug-only-podcast-edge-blur）
- **mem-280** · scene: orphan-inference-live-update · since 2026-10-13 · high — 没有可见推理车道时禁止用「推理任务进行中」占位再挂前台服务。只有预向量化时文案必须写预向量化。（sources: v14908-debug-only-podcast-edge-blur）
- **mem-281** · scene: glass-edge-blur-bitmap-pad · since 2026-10-13 · high — Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透明材质垫页面底色。流动色要在同一次采样里外扩，不能垫固定色圈。（sources: v14908-debug-only-podcast-edge-blur）
- **mem-294** · scene: compose-112-window-coord-cache · since 2026-11-22 · high — Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`、`localToScreen`、`positionOnScreen` 读到根偏移缓存，漏掉布局阶段的负向摆放（横屏列表伸进侧栏的 `place(-侧栏宽)`），结果偏一个侧栏宽。树外光晕和 HDR 采样槽同样禁止用这些接口。必须走坐标链（`localToWindowByCoordinateChain` 等）；整块矩形只走一次 `unclippedBoundsInWindowByCoordinateChain`，禁止逐角各走一遍，也禁止加固定像素补偿。守卫 `WindowPositionByCoordinateChainGuardTest`，例外只减不增。（sources: v15006-miniplayer-dark-page-motion; v14908-debug-only-podcast-edge-blur; supersedes:mem-282）
- **mem-295** · scene: podcast-collapse-curve · since 2026-11-22 · high — 播客全页收起禁止倒放展开曲线。该曲线前段走完绝大部分，倒放后后段会陡。收起和展开必须成对看整段，现为同曲线 700 毫秒。（sources: v15006-miniplayer-dark-page-motion）
- **mem-296** · scene: miniplayer-plate-gap · since 2026-11-22 · high — 迷你播放器只跟底板左缘平移以保住间距，自身不缩放。修播放器不得拆掉底岛玻璃层上已有的按压缩放。（sources: v15006-miniplayer-dark-page-motion）
- **mem-297** · scene: podcast-card-dissolve-leak · since 2026-11-22 · high — 播客全页溶成迷你播放器只挂在迷你播放器路径。从卡片打开再收回不得套上播放器图标和玻璃。（sources: v15006-miniplayer-dark-page-motion）
- **mem-298** · scene: return-rect-shared-path · since 2026-11-22 · high — 收回落点一条路径一条口径。在所有收回上加「位置差不多就别改」，会把另一条收回钉在旧位置。（sources: v15006-miniplayer-dark-page-motion）
- **mem-299** · scene: miniplayer-stop-countdown · since 2026-11-22 · high — 迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆环走完才消失并真正停止。停止图标禁止改红。（sources: v15006-miniplayer-dark-page-motion）
- **mem-300** · scene: back-glow-not-dismiss-fast · since 2026-11-22 · high — 「收起光晕更快」不得把返回按钮从 640ms 压到约 220ms。返回对照日志里的毫秒，并沉在父栏下面。（sources: v15006-miniplayer-dark-page-motion）
- **mem-283** · scene: fullscreen-cover-skip-draw · since 2026-11-21 · high — 竖屏全屏盖住已选栏目后只停画、不卸树。须等页面长满且不透明，禁止按固定时长判断已盖住，也禁止为修空白删掉停画。录首页快照时不得停画。（sources: v14908-debug-only-podcast-edge-blur; v15005-pane-motion-miniplayer-podcast）
- **mem-291** · scene: landscape-back-hidden-tab · since 2026-11-21 · high — 横屏没在看的栏目不得登记系统返回，否则一次返回会先关掉背后那一栏。当前栏没有子页时也不去关背后。（sources: v15005-pane-motion-miniplayer-podcast）
- **mem-292** · scene: rotation-return-live-entry · since 2026-11-21 · high — 转屏后收回用当前布局里的入口，露出一截算还在眼前。禁止用转屏前截图，也禁止只靠点击后很短的新鲜度。（sources: v15005-pane-motion-miniplayer-podcast）
- **mem-284** · scene: podcast-fullscreen-skip-shell-entry · since 2026-10-13 · high — 全屏上一首或下一首：播放器没装着当前这一集时，只改壳层展开中的播客，不改播放器，也不记在某一个横屏或竖屏宿主。（sources: v14908-debug-only-podcast-edge-blur）
- **mem-285** · scene: press-anim-layer-phase · since 2026-12-03 · high — 按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵控件。不得因此改小弹簧或缩放地板。（sources: v14908-debug-only-podcast-edge-blur; v15012-article-body-fixes）

## 测试与验证

- **mem-343** · scene: baseline-refresh-idle-no-cards · since 2026-12-27 · high — 基线走查等首页刷新结束时，不能拿资讯卡是否出现来判断。横屏下拉时卡会从观察里消失，只看取消刷新和「正在刷新」。（sources: v15105-habit-insight-prevec）
- **mem-327** · scene: baseline-long-article-viewport · since 2026-12-24 · high — 采集脚本的长文字数门槛按当时屏幕高度相对长边缩小；矮视口接受露出大半且中心在屏内的卡片。不得改产品正文来凑，也不得沿用竖屏固定字数。（sources: v15012-article-body-fixes; v15105-habit-insight-prevec）
- **mem-325** · scene: pdf-r8-reflected-members · since 2026-12-01 · high — androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller` 须 ProGuard keep 并守卫锁住；否则仅正式包丢横竖屏恢复与回顶停惯性。（sources: v15011-bugfix-batch）
- **mem-326** · scene: coldstart-thermal-sample-freshness · since 2026-12-01 · high — 冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal headroom` 常恒为 0、不可单独当「不闲」；`dumpsys cpuinfo` 可能是过期窗口。须用实时 top/温度，并先排热与尖刺再归因代码或基线；未分清热限频不得猛改产品代码。（sources: v15011-bugfix-batch; v15010-rss-open-source; supersedes:mem-322）
- **mem-314** · scene: baseline-walk-ai-mode · since 2026-11-25 · high — 采集 baseline 走查找「查看更多」前必须先把资讯列表切到 AI 分流。普通列表没有这个入口。（sources: v15008-detail-optimizations）
- **mem-315** · scene: cold-start-wait-outside-app · since 2026-11-25 · high — 冷启动比的是首页就绪。WaitTime 比 TotalTime 多出来的是系统在拉起前的等待，应用改不了。（sources: v15008-detail-optimizations）
- **mem-305** · scene: baseline-startup-carry · since 2026-11-24 · high — 刷新 baseline 时，方法还在正式包里就必须保留上一份启动规则。封面预热、来源 logo、着色器缓存从启动段消失则不得写回、不得安装。走查没跑全之前，不要用冷启动数字下变慢的结论。（sources: v15007-landscape-left-island）
- **mem-311** · scene: walk-both-orientations · since 2026-11-24 · high — 进页套餐和正式包冷启动都要竖屏、横屏各一遍。直板机调试包横屏必须真的以横屏界面起来，不能只拧系统方向。（sources: v15007-landscape-left-island）
- **mem-312** · scene: walk-real-targets · since 2026-12-24 · high — 走查点播客卡播放键，点完禁止再甩。查看更多进文章多的专题，禁止点筛选。设置只滑父栏。矮横屏一次上划拉到空档另一头。长文先找到再甩。选点看观察里可点区域，禁止 0.12 碎步滑动。失败只许改脚本。（sources: v15007-landscape-left-island; v15104-study-habit-usage）
- **mem-153** · scene: debug-androidtest-no-connected · since 2026-08-22 · high — 无 `compileReleaseAndroidTestKotlin` 时 `compileDebugAndroidTestKotlin` 即项目等价；禁 connectedAndroidTest。（sources: v14719-unplanned-dep-bumps）
- **mem-187** · scene: stop6-partial-qa-contract · since 2026-08-26 · high — `accept-partial-qa` 须在 `manual-qa.md` 标未测项+STOP_6 写明缺口；禁未测行勾 PASS。（sources: v14720-island-livephoto-article-media; v14802-unified-list-scroll-arch）
- **mem-192** · scene: coloros-logcat-livephoto-wash · since 2026-10-13 · high — Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户点测哪包就分析哪包；禁止测 Release 却拉 debug。卡顿先抓 perfetto，分主线程、渲染线程和 GPU。复测前实时采集须 `-b all`，禁 `--uid`/`--pid`/`-T`。分析升级禁止装机后先 `logcat -c`，须整份 `-d -b all` 落盘后再本地裁。（sources: v14802-unified-list-scroll-arch; v14805-dcs-latin-word-digit-spacing; v14904-feed-card-soft-motion; v14908-debug-only-podcast-edge-blur; v14903-architecture-overhaul; supersedes:mem-256）
- **mem-302** · scene: debug-session-install-time · since 2026-11-22 · high — 调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准。（sources: v15006-miniplayer-dark-page-motion）
- **mem-261** · scene: tablet-landscape-cli-open-pin · since 2026-09-17 · high — 平板横屏开文套餐须先锁竖屏或只点可点卡；hits 有 `article.card` 不等于 tappable，禁止把 CLI 假红当产品没卡。（sources: v14903-architecture-overhaul）
- **mem-009** · scene: manual-qa-feed-cover · since 2026-06-27 · high — 封面 QA：清 Coil 缓存（保留数据）后已缓存封面仍显示；永久 logo 须 feed 刷新恢复。（sources: info-card-cache-ui-glass-14620）
- **mem-014** · scene: manual-qa-home-filter-video · since 2026-06-28 · high — 来源筛选回归：爱范儿→打开视频→外跳返回→切「全部来源」须恢复全量；腾讯视频 v.qq.com 封面须显示；视频外链须经 `VideoPlatformLauncher`。（sources: stabilize-ai-task-routing-and-inference; article-content-video-fix）
- **mem-016** · scene: manual-qa-ai-insight-partial · since 2026-06-28 · high — AI 速览中途停止且已有成功条目须出现单条「部分运行成功」历史卡；取消收尾须在 NonCancellable 写 DataStore。（sources: unified-panel-gesture-ai-insight-batch-closeout）
- **mem-025** · scene: manual-qa-ai-insight-handoff · since 2026-06-30 · high — handoff 验收须 log：`claimed=true` + `生成中 n/N` 单调增；禁 dismiss/retain 当有 newPending。（sources: ai-insight-batch-handoff-scheduler）
- **mem-028** · scene: manual-qa-capability-toggle · since 2026-06-30 · high — Release toggle：disable 无 `evictTasksForDisabledCapability`；re-enable 见 `startBatchWorker claimed=true`（若有 pending）。（sources: foreground-capability-lifecycle）
- **mem-038** · scene: test-data-business-reality · since 2026-07-01 · high — 测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布当天收录、7 天未收藏清理），致 R10 异常修正误触发；改测试数据对齐「发布当天被 LightSpot 收录」的现实后才正确验证排序逻辑。（sources: ai-insight-batch-filter-fix）
- **mem-043** · scene: adb-debug-package-id · since 2026-08-29 · high — installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）。声称安装成功或已修好须同时给出 adb install 输出 + 该包 lastUpdateTime/versionName + 用户复现步骤结果。禁止只查错包名或空口。（sources: v14702-unified-glass-feed-notifications; post-phase5-incidents; memory-okf-dedup; supersedes:mem-048; supersedes:mem-052）
- **mem-056** · scene: tdd-sync-with-dev · since 2026-07-06 · high · phases:2,3,5,6 — 单测失败时禁止为绿测改用户已验收 OK 的生产代码；开发改行为须同 task 同步改单测。（sources: v14703-release）
- **mem-057** · scene: read-test-pitfalls-mandatory · since 2026-07-06 · high · phases:1-6 — Phase 1–6 必读 §测试与验证 + §实现陷阱 + mem-056；测试数据/断言须对齐业务现实（mem-038）。（sources: v14703-release; v14707-glass-pipeline-arch）
- **mem-075** · scene: liquid-glass-deform-test · since 2026-07-09 · high — 形变单测 `LiquidGlassDeformTest` 覆盖 reach/饱和；改 `UnifiedInteractiveChromePhysics` 常量须同步单测。（sources: unified-interactive-chrome-physics）
- **mem-098** · scene: liquid-glass-anr-dialog-tag-asserts · since 2026-07-11 · high — ANR/弹窗宽度/Tag 形变/方案 C 后端须有 *RegressionTest 死断言，禁止空口「已加固」。（sources: v14706-backdrop-liquid-glass-c）
- **mem-103** · scene: regression-test-source-path · since 2026-07-12 · high — Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../app/src/...` 回退路径，否则源码锁假红。（sources: v14707-glass-pipeline-arch）
- **mem-104** · scene: glass-session-regression-suite · since 2026-07-12 · high — `GlassSampleSession*` / `OverlayCaptureStack*` / `GlassZBand*` / `LiquidGlassApi31*` / `UiProtectionWindow*` 单测须随 Session 矩阵或保护窗变更同步更新。（sources: v14707-glass-pipeline-arch）
- **mem-115** · scene: hdr-verification-debug · since 2026-08-29 · high — HDR/Live 验收须 debug 页 `HdrVerificationActivity` **内嵌**厂商样本（禁资讯流偶发当 PASS）；必须看验证页**静图**角标是否糊到静图（只测实况会漏 SkipNested）。（sources: v14709-local-hdr-display-arch; v14720-island-livephoto-article-media; v14803-unified-glass-sampling-rss-hdr; memory-okf-dedup; supersedes:mem-175; supersedes:mem-201）
- **mem-241** · scene: version-compare-same-code-form · since 2026-10-05 · high — 版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的机器上再测，都会造出变慢假象。降级安装会触发迁移拒绝。（sources: v14810-system-fixes; v14907-detail-optimizations）

## 变更日志

| date | change | + | ~ | - |
|------|--------|---|---|---|
| 2026-12-27 | memory-cleanup-2026-12-27 | 0 | 24 | 15 |
| 2026-12-27 | v15105-habit-insight-prevec | 6 | 1 | 0 |
| 2026-12-24 | v15104-study-habit-usage | 7 | 1 | 0 |
| 2026-12-03 | v15012-article-body-fixes | 1 | 2 | 0 |
| 2026-12-01 | v15011-bugfix-batch | 3 | 0 | 0 |
| 2026-11-29 | v15010-rss-open-source | 4 | 0 | 0 |
| 2026-11-26 | v15009-detail-optimizations | 3 | 0 | 0 |
| 2026-11-25 | v15008-detail-optimizations | 3 | 0 | 0 |
| 2026-11-24 | v15007-landscape-left-island | 10 | 0 | 0 |
| 2026-11-22 | v15006-miniplayer-dark-page-motion | 8 | 0 | 0 |
| 2026-11-21 | v15005-pane-motion-miniplayer-podcast | 3 | 1 | 0 |
| 2026-11-17 | v15001-design-refresh | 4 | 0 | 0 |
| 2026-10-15 | existing-feature-optimizations | 1 | 0 | 0 |
| 2026-10-13 | v14908-debug-only-podcast-edge-blur | 7 | 1 | 0 |
| 2026-10-05 | v14907-detail-optimizations | 3 | 1 | 0 |
| 2026-09-23 | v14905-ai-triage-merge-ignore | 2 | 0 | 0 |
| 2026-09-20 | v14904-feed-card-soft-motion | 7 | 2 | 0 |
| 2026-09-17 | debug-gallery-self-sample（mem-265） | 1 | 0 | 0 |
| 2026-09-17 | v14903-architecture-overhaul | 8 | 1 | 0 |
| 2026-09-15 | v14902-ai-feed-topic-clusters | 7 | 0 | 0 |
| 2026-09-10 | v14901-app-cli | 7 | 1 | 0 |
| 2026-09-06 | v14810-system-fixes | 6 | 0 | 0 |
| 2026-09-05 | v14809-home-subscription-settings-vm（Phase7 补收尾） | 3 | 1 | 0 |
| 2026-09-05 | v14809-home-subscription-settings-vm | 3 | 0 | 0 |
| 2026-09-02 | v14807-data-upgrade-podcast-experience | 6 | 0 | 0 |
| 2026-09-01 | v14806-ai-search-semantic-priority | 9 | 2 | 0 |
| 2026-08-31 | v14805-dcs-latin-word-digit-spacing | 5 | 3 | 0 |
| 2026-08-30 | v14804-debug-disk-log-npu-dead-cleanup | 8 | 2 | 0 |
| 2026-08-29 | memory-okf-dedup-query | 0 | 13 | 17 |
| 2026-06-27 | info-card-cache-ui-glass-14620 | 9 | 0 | 0 |
| 2026-06-28 | stabilize-ai-task-routing-and-inference | 5 | 0 | 0 |
| 2026-06-28 | unified-panel-gesture-ai-insight-batch-closeout | 2 | 0 | 0 |
| 2026-06-28 | foreground-task-executor-lease | 3 | 0 | 0 |
| 2026-06-30 | ai-insight-batch-handoff-scheduler | 6 | 0 | 0 |
| 2026-06-30 | foreground-capability-lifecycle | 5 | 0 | 0 |
| 2026-06-30 | article-content-video-fix | 2 | 2 | 0 |
| 2026-07-01 | inference-queue-bug-b-crash-prevec-npu-refactor | 3 | 0 | 0 |
| 2026-07-01 | ai-insight-batch-filter-fix | 4 | 0 | 0 |
| 2026-07-02 | frosted-to-liquid-glass | 3 | 1 | 0 |
| 2026-07-04 | v14702-unified-glass-feed-notifications | 11 | 0 | 0 |
| 2026-07-04 | v14702-phase7-supplement-fullscreen | 2 | 1 | 0 |
| 2026-07-06 | v14703-release | 3 | 0 | 0 |
| 2026-07-06 | v14704-unified-bugfix-image-cache-dcs | 4 | 0 | 0 |
| 2026-07-07 | v14705-postrelease-session-fixes | 2 | 1 | 0 |
| 2026-07-08 | v14706-overlay-backdrop-follow-hand | 2 | 1 | 0 |
| 2026-07-09 | v14705-unified-bottom-toolbar-destructive-chrome | 3 | 0 | 0 |
| 2026-07-09 | unified-interactive-chrome-physics | 5 | 0 | 0 |
| 2026-07-11 | v14706-backdrop-liquid-glass-c | 23 | 2 | 6 |
| 2026-07-12 | v14707-glass-pipeline-arch | 6 | 1 | 0 |
| 2026-07-14 | v14708-rotation-page-state-preserve | 8 | 0 | 5 |
| 2026-07-18 | v14709-local-hdr-display-arch | 5 | 0 | 0 |
| 2026-07-26 | v14710-foreground-power-thermal | 1 | 1 | 0 |
| 2026-08-14 | v14713-liquid-fusion-edge-light | 3 | 1 | 0 |
| 2026-08-14 | v14713-liquid-fusion-edge-light（圆边/呼吸收尾） | 3 | 1 | 0 |
| 2026-08-17 | v14715-batch1-unified-ai-feed | 9 | 0 | 0 |
| 2026-08-18 | v14716-npu-mainlite-cleanup-glow-feed-cache | 6 | 0 | 0 |
| 2026-08-22 | v14717-cpu-residency-npu-dead-cleanup | 5 | 2 | 0 |
| 2026-08-22 | v14718-agp-compose-coil-bump | 4 | 0 | 0 |
| 2026-08-22 | v14719-unplanned-dep-bumps | 7 | 0 | 0 |
| 2026-08-26 | v14720-island-livephoto-article-media（Phase 7 补全） | 27 | 0 | 0 |
| 2026-08-29 | v14803-unified-glass-sampling-rss-hdr | 3 | 4 | 0 |
| 2026-08-29 | v14803-session-memory-backfill | 6 | 1 | 0 |
