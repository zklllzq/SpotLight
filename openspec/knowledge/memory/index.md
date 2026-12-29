# Project Memory (OKF)

## 边界与禁区

* [横屏父栏顶板必须铺到屏幕左缘，只在竖岛和迷你播放器形状上硬镂空。这是贴边模糊不得越过侧栏的一处例外，仍不得越过父子级分割线](./constraints/mem-303-landscape-parent-top-plate-hollow.md) - 横屏父栏顶板必须铺到屏幕左缘，只在竖岛和迷你播放器形状上硬镂空。这是贴边模糊不得越过侧栏的一处例外，仍不得越过父子级分割

* [「岛、高动态、实况、封面表四项不齐就不能升版本号」已从活记忆删除。它只约束过 1.4.7.20。禁止写回](./constraints/mem-287-four-pillar-version-gate-removed.md) - 「岛、高动态、实况、封面表四项不齐就不能升版本号」已从活记忆删除。它只约束过 1.4.7.20。禁止写回

* [UnifiedDialog 长内容渐隐须用 `VerticalScrollWithFadeEdge` 上层遮罩，禁止 DstIn 裁切内容层](./constraints/mem-001-unified-dialog-fade.md) - UnifiedDialog 长内容渐隐须用 `VerticalScrollWithFadeEdge` 上层遮罩，禁止 D

* [GIF/`UnifiedAnimatedImage` 排除 static crossfade；正文 Cached 图走 `ArticleBodyImage` 直](./constraints/mem-002-unified-image-crossfade.md) - GIF/`UnifiedAnimatedImage` 排除 static crossfade；正文 Cached 图走 

* [全局仅方案 C（Kyant Backdrop）；方案 B/Haze 与液态玻璃总开关已移除。禁止加回 Haze 冒充 C，禁止恢复 `LocalLiquidGl](./constraints/mem-003-liquid-glass-c-backdrop-pipeline.md) - 全局仅方案 C（Kyant Backdrop）；方案 B/Haze 与液态玻璃总开关已移除。禁止加回 Haze 冒充 C

* [修复 chip 按压缩放裁切时禁止改 padding/margin/contentPadding/行高；见 unified-components 边距铁律](./constraints/mem-004-chip-layout-margins.md) - 修复 chip 按压缩放裁切时禁止改 padding/margin/contentPadding/行高；见 unifie

* [icon+文案删除按钮与 `UnifiedDeleteConfirmDialog` 确认钮须 `unifiedDestructiveActionColor()`](./constraints/mem-068-destructive-action-color.md) - icon+文案删除按钮与 `UnifiedDeleteConfirmDialog` 确认钮须 `unifiedDestr

* [用户说回退一笔只动一笔；禁止 git restore 整文件、禁止私自对照 HEAD/`git show HEAD` 当正确版还原](./constraints/mem-042-no-rollback-without-head.md) - 用户说回退一笔只动一笔；禁止 git restore 整文件、禁止私自对照 HEAD/`git show HEAD` 当

* [Panel/Dialog 背后模糊禁止 `FLAG_BLUR_BEHIND`；页内 RenderEffect（dim 方案）+ window dimAmount](./constraints/mem-066-overlay-backdrop-no-window-blur.md) - Panel/Dialog 背后模糊禁止 `FLAG_BLUR_BEHIND`；页内 RenderEffect（dim 方

* [morph 滑入态（搜索/摘要添加）须 morph 阶段 `clipToBounds()`；`layoutProgress >= 0.999f` 时 `grap](./constraints/mem-071-interactive-chrome-press-clip.md) - morph 滑入态（搜索/摘要添加）须 morph 阶段 `clipToBounds()`；`layoutProgres

* [AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选](./constraints/mem-020-ai-insight-batch-merge.md) - AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsigh

* [worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值导致 merge 清空 pe](./constraints/mem-021-ai-insight-worker-claim.md) - worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch

* [taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegr](./constraints/mem-033-lazycolumn-key-dedup.md) - taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask`

* [禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除，禁止加回。此类降视觉反复被否，须架构修](./constraints/mem-076-anr-no-degrade-visual.md) - 禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除

* [UnifiedDialog 禁止默认拉满全宽；禁止为躲裁切改弹窗宽高/内容区尺寸。宽度拉满、内容滑出框、按压被裁、背板采样错误曾同会话多轮回归](./constraints/mem-077-unified-dialog-width-no-fullbleed.md) - UnifiedDialog 禁止默认拉满全宽；禁止为躲裁切改弹窗宽高/内容区尺寸。宽度拉满、内容滑出框、按压被裁、背板采

* [弹窗/面板滚动硬裁与按压溢出须解耦；FormField/Tag 按压可溢出内容区框但滚动内容不得突破框](./constraints/mem-078-unified-dialog-scroll-press-decouple.md) - 弹窗/面板滚动硬裁与按压溢出须解耦；FormField/Tag 按压可溢出内容区框但滚动内容不得突破框

* [可交互 UnifiedTag 必须接 UnifiedInteractiveChrome；禁止 Popup 双图层或旁路 pressOverflow。按压裁切、无](./constraints/mem-079-unified-tag-chrome-no-popup.md) - 可交互 UnifiedTag 必须接 UnifiedInteractiveChrome；禁止 Popup 双图层或旁路

* [禁止用顶栏/玻璃层画过父子级分割线或侧栏边界来「修」贴边 blur。顶栏状态栏上缘 blur 丢失、贴侧栏渐隐，同样不得越界偷修](./constraints/mem-080-blur-no-cross-pane-boundary.md) - 禁止用顶栏/玻璃层画过父子级分割线或侧栏边界来「修」贴边 blur。顶栏状态栏上缘 blur 丢失、贴侧栏渐隐，同样不得

* [面板伸缩/拖把手全程不得降级液态玻璃（禁拖拽期关 lens）](./constraints/mem-081-panel-drag-keep-liquid-glass.md) - 面板伸缩/拖把手全程不得降级液态玻璃（禁拖拽期关 lens）

* [旋转过渡禁止用旋转前截图/FillBounds 拉伸作遮罩，禁止延长 `OrientationTransition.beginFreeze` 盖闪；须 Pres](./constraints/mem-105-rotation-freeze-no-stretch.md) - 旋转过渡禁止用旋转前截图/FillBounds 拉伸作遮罩，禁止延长 `OrientationTransition.be

* [圆边 AA 须背板与光晕同一条 SDF 覆盖率；Kyant clip 用 AABB Outline，真圆弧留给 lens。禁止 arcW/额外弧线/keepou](./constraints/mem-122-shape-aa-no-arc.md) - 圆边 AA 须背板与光晕同一条 SDF 覆盖率；Kyant clip 用 AABB Outline，真圆弧留给 lens

* [玻璃背板对比只改前景 token/icon，禁止调 Menu/BottomBar scrim/blur 或拆 Backdrop](./constraints/mem-125-glass-fg-contrast-no-scrim.md) - 玻璃背板对比只改前景 token/icon，禁止调 Menu/BottomBar scrim/blur 或拆 Backd

* [禁止首次手势走 SDR、禁止按满光晕等 HDR、禁止竖屏空闲预热满屏 glow GL](./constraints/mem-134-glow-no-sdr-hold-warmup.md) - 禁止首次手势走 SDR、禁止按满光晕等 HDR、禁止竖屏空闲预热满屏 glow GL

* [视频块与封面永不打 HDR 角标](./constraints/mem-173-video-never-hdr-badge.md) - 视频块与封面永不打 HDR 角标

* [Live+HDR 须同时可开；禁为性能/冲突静默关 Live 或关 HDR；总开关关仅 HDR 回落 SDR，Live 仍播](./constraints/mem-170-live-hdr-coexist-no-degrade.md) - Live+HDR 须同时可开；禁为性能/冲突静默关 Live 或关 HDR；总开关关仅 HDR 回落 SDR，Live 

* [禁止借采样重构回滚 `frostedChromeBarColor` / `GradientCardFrostedMaterialFillAlpha`（主题色/微](./constraints/mem-200-frosted-chrome-fill-no-rollback.md) - 禁止借采样重构回滚 `frostedChromeBarColor` / `GradientCardFrostedMate

* [`FORMATTER_VERSION` 升级须覆盖安装窗内写完文章+Feed 展示副本再进首页；新安装不扫空库、不弹升级窗](./constraints/mem-211-dcs-upgrade-full-rewrite.md) - `FORMATTER_VERSION` 升级须覆盖安装窗内写完文章+Feed 展示副本再进首页；新安装不扫空库、不弹升级

* [列表移除/7 天 prune/清资讯缓存须连坐删文章+Feed 展示副本；单篇重载只删文章副本，禁止把 Feed 副本无条件塞进 `deleteArticleB](./constraints/mem-212-dcs-sidecar-lifetime.md) - 列表移除/7 天 prune/清资讯缓存须连坐删文章+Feed 展示副本；单篇重载只删文章副本，禁止把 Feed 副本无

* [资讯页在 AI 分流和普通列表之间切换不得重排主题组；已关注组不得因此被抬到时间带前面](./constraints/mem-276-list-mode-switch-no-heap-reorder.md) - 资讯页在 AI 分流和普通列表之间切换不得重排主题组；已关注组不得因此被抬到时间带前面


## 用户强调

* [性能方案禁止乐观估算开销。必须按极端资讯推算并实测：几百张图、几十张 HDR 与实况大图、上千个文字块；按单层或单项实测开销乘到最坏数量，超出一帧预算就不交付、](./emphasis/mem-331-perf-plan-worst-case-articles.md) - 性能方案禁止乐观估算开销。必须按极端资讯推算并实测：几百张图、几十张 HDR 与实况大图、上千个文字块；按单层或单项实测

* [火山私人字段历史按一整套增减，禁止按单字段各记一条](./emphasis/mem-320-volc-credential-bundle-history.md) - 火山私人字段历史按一整套增减，禁止按单字段各记一条

* [开源保留固定资源号与固定 App-Key；私人字段不得写死，未配置不得回退内置值](./emphasis/mem-321-open-source-cloud-credentials.md) - 开源保留固定资源号与固定 App-Key；私人字段不得写死，未配置不得回退内置值

* [端侧模型驻留不得挡住离开超过 30 分钟后的资讯自动刷新。禁止为此关掉驻留或拆玻璃按压。搜索模式仍不能下拉](./emphasis/mem-318-residency-must-not-block-refresh.md) - 端侧模型驻留不得挡住离开超过 30 分钟后的资讯自动刷新。禁止为此关掉驻留或拆玻璃按压。搜索模式仍不能下拉

* [驻留开关仅 CPU 后端预载/跳过空闲卸载；OpenCL 不得靠此开关常驻；默认关，升级 true→false](./emphasis/mem-140-model-residency-cpu-only.md) - 驻留开关仅 CPU 后端预载/跳过空闲卸载；OpenCL 不得靠此开关常驻；默认关，升级 true→false

* [「已缓存」以 ImageCacheRepository/DataStore 为准，Coil miss 须从 Repository 灌回，非仅 Coil 命中](./emphasis/mem-005-image-cache-authoritative.md) - 「已缓存」以 ImageCacheRepository/DataStore 为准，Coil miss 须从 Reposi

* [禁止通过缩短收藏/标签 LLM 输入正文换端侧性能；须从 OP_ENCODER 缓存隔离、调度让步、JSON 修复、会话 reset 等路径优化](./emphasis/mem-010-llm-prompt-quality.md) - 禁止通过缩短收藏/标签 LLM 输入正文换端侧性能；须从 OP_ENCODER 缓存隔离、调度让步、JSON 修复、会话

* [统一面板正文滚动不得驱动 sheet 收起；把手部分下拉后上滑松手须回弹展开；遮罩/模糊须跟手渐变（blur 与 dim 同源 scrim，draw 阶段更新 ](./emphasis/mem-015-unified-panel-gesture.md) - 统一面板正文滚动不得驱动 sheet 收起；把手部分下拉后上滑松手须回弹展开；遮罩/模糊须跟手渐变（blur 与 dim

* [修 AI 速览须先拉 logcat 再改；禁止 pending/phase 补丁式双入口（kick+resume）](./emphasis/mem-022-ai-insight-debug-discipline.md) - 修 AI 速览须先拉 logcat 再改；禁止 pending/phase 补丁式双入口（kick+resume）

* [用户列表取消设 `userStopRequested`；能力 disable 不设，以便 re-enable 自动 schedule](./emphasis/mem-029-capability-userstop-separation.md) - 用户列表取消设 `userStopRequested`；能力 disable 不设，以便 re-enable 自动 sc

* [铁律/禁令须写入 `.cursor/rules/`；禁止仅会话口头「记下了」](./emphasis/mem-047-rules-not-verbal-promise.md) - 铁律/禁令须写入 `.cursor/rules/`；禁止仅会话口头「记下了」

* [「透明度减弱」= 更不透（提高 scrim），不是更透](./emphasis/mem-082-opacity-weaken-means-more-opaque.md) - 「透明度减弱」= 更不透（提高 scrim），不是更透

* [UPGRADE/README 版本条目须覆盖本会话全部大主题（含液态玻璃正式引入），禁止薄摘要敷衍](./emphasis/mem-083-upgrade-full-session-summary.md) - UPGRADE/README 版本条目须覆盖本会话全部大主题（含液态玻璃正式引入），禁止薄摘要敷衍

* [按压态层级须高于当前显示区内相邻组件；须遵循 chip-press / interactive-chrome 规则，禁止口头答应不落地](./emphasis/mem-084-press-z-order-follow-rules.md) - 按压态层级须高于当前显示区内相邻组件；须遵循 chip-press / interactive-chrome 规则，禁止

* [禁止擅自为 `window.colorMode` 切换加黑遮罩淡出等未授权视觉手段；仅用户本轮书面要求才可加](./emphasis/mem-116-no-unauthorized-colormode-flash.md) - 禁止擅自为 `window.colorMode` 切换加黑遮罩淡出等未授权视觉手段；仅用户本轮书面要求才可加

* [组件上组件（glass-on-glass）毛玻璃/液态玻璃采样角色矩阵（`GlassSampleSession`/`GlassSampleRole`）不得为降耗](./emphasis/mem-118-glass-on-glass-sample-freeze.md) - 组件上组件（glass-on-glass）毛玻璃/液态玻璃采样角色矩阵（`GlassSampleSession`/`Gl

* [邻域融球/邻居内缘光真机否决后须整段拆除源码与单测，禁止留开关或半残交互场](./emphasis/mem-119-fusion-visual-veto-full-strip.md) - 邻域融球/邻居内缘光真机否决后须整段拆除源码与单测，禁止留开关或半残交互场

* [UnifiedMenu 四象限落点不是从按压形变弹出；不得把象限 QA 当「从形变长出」验收](./emphasis/mem-120-menu-not-from-press-deform.md) - UnifiedMenu 四象限落点不是从按压形变弹出；不得把象限 QA 当「从形变长出」验收

* [光晕柔化须窄核基线 + 叠加项；禁止把 HDR/SDR 统一到宽核；柔球须有符号距离 `dist−ρ`，禁止 `dist/ρ` 碎成孤立亮点。核边靠次级 hal](./emphasis/mem-121-glow-softness-narrow-core.md) - 光晕柔化须窄核基线 + 叠加项；禁止把 HDR/SDR 统一到宽核；柔球须有符号距离 `dist−ρ`，禁止 `dist

* [按住无论是否移动都要呼吸（瓣心距脉冲 + 柔球慢旋）；禁止抬峰值、铺满组件、退回宽核](./emphasis/mem-123-glow-breath-hold.md) - 按住无论是否移动都要呼吸（瓣心距脉冲 + 柔球慢旋）；禁止抬峰值、铺满组件、退回宽核

* [清资讯缓存确认文案必须短且写明不可恢复；清理后倒计时用 UnifiedDialog 不可关，不用 toast。扩删展示副本时确认文案与倒计时不得改写](./emphasis/mem-126-cleanup-copy-short-irreversible.md) - 清资讯缓存确认文案必须短且写明不可恢复；清理后倒计时用 UnifiedDialog 不可关，不用 toast。扩删展示副

* [「全部状态」菜单四项不要 leading icon；禁止擅自换成与未读/已读无关的图标](./emphasis/mem-128-home-status-menu-no-leading-icon.md) - 「全部状态」菜单四项不要 leading icon；禁止擅自换成与未读/已读无关的图标

* [连续任意次端侧任务（含 JSON 重试）decode 除热控外不得掉档，须正常速度与质量](./emphasis/mem-129-on-device-decode-stable.md) - 连续任意次端侧任务（含 JSON 重试）decode 除热控外不得掉档，须正常速度与质量

* [拆除旧 QNN/NeuroPilot NPU 路径不得影响 CPU/OpenCL/Main/Hexagon 任何逻辑](./emphasis/mem-135-npu-removal-orthogonal.md) - 拆除旧 QNN/NeuroPilot NPU 路径不得影响 CPU/OpenCL/Main/Hexagon 任何逻辑

* [普通点击光晕消散须保持改前 640ms + 2.2 淡入；禁止为修切 TAB 全局改短/改硬。首次切 TAB 快散是横竖屏/父子级同一问题，禁止当成仅竖屏](./emphasis/mem-136-glow-release-keep-feel.md) - 普通点击光晕消散须保持改前 640ms + 2.2 淡入；禁止为修切 TAB 全局改短/改硬。首次切 TAB 快散是横竖

* [Phase 7 必须先把本 change **整段会话**（Explore→QA 全部操作、踩坑、回退、真机、单测债务、用户纠正）写成 `session-mem](./emphasis/mem-180-req-deliver-phase7-full-session-memory.md) - Phase 7 必须先把本 change **整段会话**（Explore→QA 全部操作、踩坑、回退、真机、单测债务、

* [HDR/LIVE 角标必须就地画在媒体表面；禁止页源外 portal/Host。用户已两笔回退](./emphasis/mem-196-media-badge-no-page-portal.md) - HDR/LIVE 角标必须就地画在媒体表面；禁止页源外 portal/Host。用户已两笔回退

* [新 memory 与既有 `mem-*` **同 scene 矛盾**时须 **AskQuestion 交用户决策**；禁止静默覆盖或只写候选不晋升](./emphasis/mem-181-memory-conflict-ask-user.md) - 新 memory 与既有 `mem-*` **同 scene 矛盾**时须 **AskQuestion 交用户决策**；

* [Phase 1–6 每条用户指令处理前必须 G-MEM：index 按 phase + **域包强制命中** + `okf-rag.sh query --gme](./emphasis/mem-188-req-deliver-gmem-every-instruction.md) - Phase 1–6 每条用户指令处理前必须 G-MEM：index 按 phase + **域包强制命中** + `ok

* [QA 验收合同以 STOP_1/proposal 收窄范围为准；禁按 INIT 原文「全站图片/视频封面 HDR」打回](./emphasis/mem-184-scope-qa-contract-stop1.md) - QA 验收合同以 STOP_1/proposal 收窄范围为准；禁按 INIT 原文「全站图片/视频封面 HDR」打回

* [Debug 会话 zip 须写完并 SHA 对读一致才清空；失败/成功都用短 toast，卡内不写结果句](./emphasis/mem-202-debug-session-sha-clear.md) - Debug 会话 zip 须写完并 SHA 对读一致才清空；失败/成功都用短 toast，卡内不写结果句

* [本进程 logcat 泵读不到则不得发版；禁止只靠推理 mirror 顶替](./emphasis/mem-203-debug-logcat-pump-required.md) - 本进程 logcat 泵读不到则不得发版；禁止只靠推理 mirror 顶替

* [旧 NPU 文案可留在历史展示；存储档 `npu` 归一为 CPU，不得再当可选加载档。Hexagon 是另一档，机型支持时可另选](./emphasis/mem-209-npu-settings-vocab-keep.md) - 旧 NPU 文案可留在历史展示；存储档 `npu` 归一为 CPU，不得再当可选加载档。Hexagon 是另一档，机型支

* [能力被用户关闭导致后台任务无法运行时，UI 状态须诚实显示「不可用 + 原因」，不得显示误导性「已暂停」；pending 标记保留，开启能力后自动续跑](./emphasis/mem-242-capability-disabled-honest-state.md) - 能力被用户关闭导致后台任务无法运行时，UI 状态须诚实显示「不可用 + 原因」，不得显示误导性「已暂停」；pending

* [首页 AI 分流必须是普通资讯卡 + 同一套 DCS；禁止另做堆卡大图加瘦行](./emphasis/mem-253-home-ai-ordinary-cards.md) - 首页 AI 分流必须是普通资讯卡 + 同一套 DCS；禁止另做堆卡大图加瘦行

* [冷启动首页日期筛选与已读未读一样回到全部；磁盘可留日期键，首屏必须清日期](./emphasis/mem-272-cold-start-date-filter-clears.md) - 冷启动首页日期筛选与已读未读一样回到全部；磁盘可留日期键，首屏必须清日期

* [迷你播放器进度环在手指还按着卡片进度条时跟着转，真机否决。只回退这一笔；松手、快进、快退后的缓动保留](./emphasis/mem-301-miniplayer-ring-scrub.md) - 迷你播放器进度环在手指还按着卡片进度条时跟着转，真机否决。只回退这一笔；松手、快进、快退后的缓动保留

* [书房摘要卡顶部小字必须写「本周我的习惯」，不得再写 AI 画像或阅读洞察](./emphasis/mem-340-study-habit-kicker.md) - 书房摘要卡顶部小字必须写「本周我的习惯」，不得再写 AI 画像或阅读洞察

* [习惯页和书房摘要卡进出过渡底色保持极光，不得中途铺纯色或发黑。用户没要求时不得改统一卡片圆角](./emphasis/mem-334-habit-card-aurora-no-radius.md) - 习惯页和书房摘要卡进出过渡底色保持极光，不得中途铺纯色或发黑。用户没要求时不得改统一卡片圆角


## 历史反复

* [顶栏/卡内圆钮玻璃、描边、阴影须与胶囊同源（BackgroundLayer+Foreground；顶栏 floating / 卡内 0.5dp）；圆钮平台阴影 ](./recurring/mem-044-unified-circle-shadow-octagon.md) - 顶栏/卡内圆钮玻璃、描边、阴影须与胶囊同源（BackgroundLayer+Foreground；顶栏 floating

* [Feed 卡禁止未格式化原文顶上；刚刷到须在写入管线算一次落盘一次后再进可见列表；禁止视口预热与滑动先原文。组成员/异常证据标题只认快照 DCS（与 RSS 原](./recurring/mem-213-dcs-feed-no-raw-fallback.md) - Feed 卡禁止未格式化原文顶上；刚刷到须在写入管线算一次落盘一次后再进可见列表；禁止视口预热与滑动先原文。组成员/异常

* [全屏看图走 `ArticleFullscreenGallery*` + 锚点注册表 + Coordinator；禁止退回会卡死的旧路径](./recurring/mem-045-article-fullscreen-image-freeze.md) - 全屏看图走 `ArticleFullscreenGallery*` + 锚点注册表 + Coordinator；禁止退回

* [文章回顶 overlay/正文层与 postScrollMotionSuppressMs 反复改错；禁止对齐 HEAD 修回顶动效](./recurring/mem-046-article-back-to-top-motion.md) - 文章回顶 overlay/正文层与 postScrollMotionSuppressMs 反复改错；禁止对齐 HEAD 

* [UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站同一管线，文章页特判仅作对照不得复制分支。对齐须唯一函数 `resolve](./recurring/mem-049-unified-menu-systemic-only.md) - UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站同一管线，文章页特判仅作对照不得复

* [方案 C 中心细线禁止用关 lens「修」掉折射色散；须保留玻璃质感换修法](./recurring/mem-089-scheme-c-hairline-no-kill-lens.md) - 方案 C 中心细线禁止用关 lens「修」掉折射色散；须保留玻璃质感换修法

* [已拉取新资讯本轮列表不更新须第二次冷启动 — bootstrap 优先旧快照 + defer 早标 lastLoaded](./recurring/mem-090-feed-refresh-second-cold-start.md) - 已拉取新资讯本轮列表不更新须第二次冷启动 — bootstrap 优先旧快照 + defer 早标 lastLoaded

* [修 Feed 后冷启动分流卡半张矮高再跳高 — restore 前须有数据收起高占位](./recurring/mem-091-triage-card-half-height-jump.md) - 修 Feed 后冷启动分流卡半张矮高再跳高 — restore 前须有数据收起高占位

* [旋转顶栏底板闪/内容上跳：禁 `key(orientation)` 重建 Backdrop；顶栏高度须进程级 holder；勿靠延长 freeze](./recurring/mem-112-rotation-topbar-flash.md) - 旋转顶栏底板闪/内容上跳：禁 `key(orientation)` 重建 Backdrop；顶栏高度须进程级 holde

* [禁止「只给可见前台建源」（进出场两层都要录）。常驻预热因功耗回退，勿再当默认；`active` 挡空 overlay 报名，当前仍按 active 建源](./recurring/mem-199-foreground-host-source-always-warm.md) - 禁止「只给可见前台建源」（进出场两层都要录）。常驻预热因功耗回退，勿再当默认；`active` 挡空 overlay 报

* [用户说「样式/颜色」时禁止改调用组件；页内无显式底色的 `UnifiedCapsuleButton` 用 SkipNested 对齐卡内，禁止换成 `Unifi](./recurring/mem-206-page-body-capsule-skipnested.md) - 用户说「样式/颜色」时禁止改调用组件；页内无显式底色的 `UnifiedCapsuleButton` 用 SkipNes


## 架构锚点

* [正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组各占一层；图片、HDR、实况、视频、嵌入](./architecture/mem-330-article-body-text-layer-groups.md) - 正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组

* [使用时长只在前台、后台出声播客、推理正在跑、预向量化正在跑时累计；排队、暂停、播完不算。前后台同时满足只加一份。离开立刻存，计时期间每分钟再存。杀进程只用上次已](./architecture/mem-332-usage-duration-count-states.md) - 使用时长只在前台、后台出声播客、推理正在跑、预向量化正在跑时累计；排队、暂停、播完不算。前后台同时满足只加一份。离开立刻

* [异常组时间轴对本地资讯的身份在证据链写入分组时记下；组装分组只补空白，不覆盖已有链接；首页打开不再整表重扫](./architecture/mem-313-anomaly-evidence-cached-link.md) - 异常组时间轴对本地资讯的身份在证据链写入分组时记下；组装分组只补空白，不覆盖已有链接；首页打开不再整表重扫

* [旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMake 不得随包拷 QNN/NeuroPil](./architecture/mem-142-npu-dead-cleanup.md) - 旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMak

* [推理任务 CPU/`mnn_cpu` 标签须 `DeveloperBoard`；禁止与「端侧」Memory 共用 icon](./architecture/mem-210-inference-cpu-backend-icon.md) - 推理任务 CPU/`mnn_cpu` 标签须 `DeveloperBoard`；禁止与「端侧」Memory 共用 ico

* [Feed 封面须单例 Coordinator + 优先 DataStore 灌 Coil；多 Screen 同 URL 共享代际/退避/永久 logo 状态](./architecture/mem-006-feed-cover-coordinator.md) - Feed 封面须单例 Coordinator + 优先 DataStore 灌 Coil；多 Screen 同 URL 

* [冷启动稳定窗（~8s）只 defer 列表全量替换，不 defer 后台 `refreshFeeds` 网络 fetch](./architecture/mem-007-cold-start-feed-stable.md) - 冷启动稳定窗（~8s）只 defer 列表全量替换，不 defer 后台 `refreshFeeds` 网络 fetch

* [Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`schedulePendingFeedRefres](./architecture/mem-013-feed-pending-flush.md) - Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`sched

* [前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted`、`reportToI](./architecture/mem-017-foreground-task-lease.md) - 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `tas

* [AI 速览 pending/worker/handoff 唯一权威：`AiInsightBatchScheduler` + `scheduleExecution](./architecture/mem-023-ai-insight-batch-scheduler.md) - AI 速览 pending/worker/handoff 唯一权威：`AiInsightBatchScheduler` 

* [能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `ev](./architecture/mem-026-capability-lifecycle-batch-stop.md) - 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancel

* [争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWorkBlockers`。档位 CPU/GP](./architecture/mem-034-prevec-npu-contention-source.md) - 争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWor

* [N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow（coordinator 维护 `Con](./architecture/mem-035-per-task-state-flow.md) - N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow

* [用户可见文案格式化唯一入口 `DisplayCopyGateway`；Screen/business/unified 禁止直调 `DisplayCopyForm](./architecture/mem-058-display-copy-gateway.md) - 用户可见文案格式化唯一入口 `DisplayCopyGateway`；Screen/business/unified 禁

* [竖屏 TAB 底栏与编辑模式操作栏须共用 `UnifiedBottomCapsuleBar` + `ui/business/` 业务项；禁止 Screen 自建](./architecture/mem-069-bottom-toolbar-unified-capsule.md) - 竖屏 TAB 底栏与编辑模式操作栏须共用 `UnifiedBottomCapsuleBar` + `ui/busines

* [按压形变/缩放/光晕物理须 `UnifiedInteractiveChromePhysics` + `UnifiedInteractiveChromeState](./architecture/mem-070-unified-interactive-chrome-physics.md) - 按压形变/缩放/光晕物理须 `UnifiedInteractiveChromePhysics` + `UnifiedIn

* [底栏 TAB/Rail/菜单滑动预选中须 `isPreviewed` + `performUnifiedInteractiveChromePreviewHapt](./architecture/mem-073-interactive-chrome-preview.md) - 底栏 TAB/Rail/菜单滑动预选中须 `isPreviewed` + `performUnifiedInteract

* [独立 VRI 背板唯一策略 `LiquidGlassBlurBackendPolicy`：有 Backdrop→C，无源→TintOnly；禁止 Haze](./architecture/mem-092-liquid-glass-blur-backend-policy.md) - 独立 VRI 背板唯一策略 `LiquidGlassBlurBackendPolicy`：有 Backdrop→C，无源

* [Page/TopBar/MenuSample/Overlay/Card Backdrop CompositionLocal 分离，禁止自采样环](./architecture/mem-093-liquid-glass-backdrop-locals.md) - Page/TopBar/MenuSample/Overlay/Card Backdrop CompositionLoca

* [`ensureFeedCacheWarmedForUi` 优先 `warmedSnapshot`；defer 禁止提前 lastLoaded；`schedule](./architecture/mem-094-feed-warmup-prefer-warmed.md) - `ensureFeedCacheWarmedForUi` 优先 `warmedSnapshot`；defer 禁止提前 

* [L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBarList/MenuSample/Car](./architecture/mem-099-glass-sample-session.md) - L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBa

* [嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdrop 注入内层 `LocalPageCo](./architecture/mem-100-overlay-capture-stack.md) - 嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdr

* [`UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 错峰；保护窗 bounded（overl](./architecture/mem-101-ui-performance-protect-window.md) - `UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 

* [横竖屏 remount 状态经 `RotationPageStatePreserver`+`RotationDataBootstrap`；禁止合并竖屏 over](./architecture/mem-109-rotation-page-state-preserver.md) - 横竖屏 remount 状态经 `RotationPageStatePreserver`+`RotationDataBo

* [主窗口保持 SDR；HDR 仅局部（全屏 Activity/窗口 colorMode、内联 SurfaceView per-layer、光晕 overlay）；](./architecture/mem-117-local-hdr-main-window-sdr.md) - 主窗口保持 SDR；HDR 仅局部（全屏 Activity/窗口 colorMode、内联 SurfaceView pe

* [UnifiedMenu 锚点取父 Box 而非触发控件；SettingRow 须把 Menu 挂右侧值区](./architecture/mem-130-unified-menu-anchor-trigger.md) - UnifiedMenu 锚点取父 Box 而非触发控件；SettingRow 须把 Menu 挂右侧值区

* [端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向量、或预计算成为第三件。排队/暂停可并存](./architecture/mem-138-on-device-single-running.md) - 端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向

* [Maven `backdrop` **不含**导航岛；catalog `LiquidBottomTabs` 仅为参考，岛运动学/命中须自实现](./architecture/mem-183-kyant-backdrop-not-island-widget.md) - Maven `backdrop` **不含**导航岛；catalog `LiquidBottomTabs` 仅为参考，岛

* [底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染色层须兄弟叠放（岛禁止做 layerBa](./architecture/mem-186-bottom-capsule-island-stack.md) - 底栏方案 C：外条采页 → 隐藏染色 layerBackdrop → 岛 CombinedBackdrop；岛与外条/染

* [`SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdrops`；HDR 角标须在 `Media](./architecture/mem-193-skipnested-merges-hdr-slots.md) - `SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdr

* [弹窗/面板/普通卡/渐变卡/实况封面禁止 `rememberLayerBackdrop`；全屏画廊仅 overlay 本次调用建源。实况封面 HDR Surfa](./architecture/mem-194-nested-layerbackdrop-forbidden.md) - 弹窗/面板/普通卡/渐变卡/实况封面禁止 `rememberLayerBackdrop`；全屏画廊仅 overlay 本

* [UnifiedMenu 禁止 `MenuSampleOrigin`；顶栏与页内一律当前全页源。顶栏禁止 KeyTopBar portal](./architecture/mem-195-menu-current-full-page-source.md) - UnifiedMenu 禁止 `MenuSampleOrigin`；顶栏与页内一律当前全页源。顶栏禁止 KeyTopBa

* [Page / 前台 Host / TopBar list / 画廊 / Island tabs / Switch·Slider 轨的 `rememberLaye](./architecture/mem-198-layerbackdrop-sites-not-mergeable.md) - Page / 前台 Host / TopBar list / 画廊 / Island tabs / Switch·Sli

* [资讯/播客/设置主列表/设置 Lazy 子页滚动会话唯一入口 `ProvideUnifiedListScroll`；薄封装可保留，禁 Screen 层永久分叉 ](./architecture/mem-189-provide-unified-list-scroll.md) - 资讯/播客/设置主列表/设置 Lazy 子页滚动会话唯一入口 `ProvideUnifiedListScroll`；薄封

* [用户主动 AI 搜索的向量加载不得套安静窗/界面保护窗/自身队列忙；保护窗只让预计算错峰](./architecture/mem-216-ai-search-embed-load-exempt.md) - 用户主动 AI 搜索的向量加载不得套安静窗/界面保护窗/自身队列忙；保护窗只让预计算错峰

* [交互 AI 搜索并行路径禁止等到整段生成结束；档位仍只问 `NativeInferenceContentionPolicy`，预计算路径不另写判断](./architecture/mem-217-ai-search-no-wait-generation-idle.md) - 交互 AI 搜索并行路径禁止等到整段生成结束；档位仍只问 `NativeInferenceContentionPolic

* [主题标签选择缓存走 `TopicTagSelectionRepository`（主题页与面板共用）；Screen/冷启动禁止直读 DataStore 预热该缓存](./architecture/mem-234-topic-tag-selection-repo.md) - 主题标签选择缓存走 `TopicTagSelectionRepository`（主题页与面板共用）；Screen/冷启动

* [大屏观察分左栏/右栏/leftover；首页 TAB 时右栏可仍是设置子页。首页相关判断以左栏为准，禁止把整窗写成已回首页](./architecture/mem-246-cli-pane-leftover.md) - 大屏观察分左栏/右栏/leftover；首页 TAB 时右栏可仍是设置子页。首页相关判断以左栏为准，禁止把整窗写成已回首

* [连发由宿主机 `lsctl serial --id <场景> --run` 逐步跑已有命令；`--run` 不进套接字。目录不加 `journey.*`。套餐链](./architecture/mem-248-cli-serial-run-no-journey.md) - 连发由宿主机 `lsctl serial --id <场景> --run` 逐步跑已有命令；`--run` 不进套接字。


## 流程偏好

* [开源仓可先建空仓；合入与推送延后到收尾后经 main。推公开仓须干净树/公开导出：不得带 Spec、OKF、RAG；graphify-out、traces、密钥](./process/mem-323-github-push-after-phase7-main.md) - 开源仓可先建空仓；合入与推送延后到收尾后经 main。推公开仓须干净树/公开导出：不得带 Spec、OKF、RAG；gr

* [本仓不要并行两个 Kotlin compile（debug+release），Kotlin daemon 会 OOM](./process/mem-151-no-parallel-kotlin-compile.md) - 本仓不要并行两个 Kotlin compile（debug+release），Kotlin daemon 会 OOM

* [工具链大版本升须拆批：先 AGP+Gradle 门禁绿，再 BOM+Coil+版本；同分支顺序门禁，勿一次整包难归因](./process/mem-145-toolchain-split-batch.md) - 工具链大版本升须拆批：先 AGP+Gradle 门禁绿，再 BOM+Coil+版本；同分支顺序门禁，勿一次整包难归因

* [Gradle Daemon 已钉 toolchain 21，编译已钉 toolchain 25；工具链 change 的 UPGRADE/tasks 须写明这两个 JDK，避免贡献者只装其中一个](./process/mem-147-gradle-toolchain.md) - Gradle Daemon 已钉 toolchain 21，编译已钉 toolchain 25；工具链 change 的

* [本 change 新增 `*RegressionTest`/源码锁须对应 memory 或 spec-drift；禁只剩单测无项目记忆](./process/mem-182-regression-guard-needs-memory.md) - 本 change 新增 `*RegressionTest`/源码锁须对应 memory 或 spec-drift；禁只剩

* [列表滚动 change 收编 WIP 须白名单；菜单/Dialog 等越界脏文件禁打进同 PR；密度等原排除项须 STOP 显式修订才可纳入](./process/mem-190-list-scroll-wip-whitelist.md) - 列表滚动 change 收编 WIP 须白名单；菜单/Dialog 等越界脏文件禁打进同 PR；密度等原排除项须 STO

* [规范串与原文相同就跳过读副本：先不改；收益不明显且 miss 易空标题](./process/mem-215-dcs-identity-skip-sidecar-deferred.md) - 规范串与原文相同就跳过读副本：先不改；收益不明显且 miss 易空标题

* [「Screen 禁直读 AppContainer」覆盖设置子页 + 首页 + 列表页（稍后读/主题/推理/不感兴趣/关注/问题盒/简报/洞察/播客切片）；铁律 ](./process/mem-231-screen-no-appcontainer-direct.md) - 「Screen 禁直读 AppContainer」覆盖设置子页 + 首页 + 列表页（稍后读/主题/推理/不感兴趣/关注

* [命令会话总结 HTML 每次都写；分段与表头用大白话（停在哪一页、左栏、右栏、还留着旧页）；跟 skill / `lsctl help|collect` 同一套](./process/mem-249-cli-html-plain-in-skill.md) - 命令会话总结 HTML 每次都写；分段与表头用大白话（停在哪一页、左栏、右栏、还留着旧页）；跟 skill / `lsc

* [用户已书面指定「按已有 plan/canvas 落地、不要再问范围」时，explore 记为先看现有方案；禁止把同一句话当未选题反复问](./process/mem-257-plan-canvas-already-locked.md) - 用户已书面指定「按已有 plan/canvas 落地、不要再问范围」时，explore 记为先看现有方案；禁止把同一句话

* [用户明示目标版本时，「旧 plan 不 bump」让位于「七阶段完成后再写版本字段」；禁止把过期 plan 句当成禁 bump](./process/mem-258-explicit-version-after-stages.md) - 用户明示目标版本时，「旧 plan 不 bump」让位于「七阶段完成后再写版本字段」；禁止把过期 plan 句当成禁 b

* [change 真机基线只留 `recipe.json` / `record.py`；会话、截图、完整 log、对照快照不入库、可删](./process/mem-259-baselines-recipes-only.md) - change 真机基线只留 `recipe.json` / `record.py`；会话、截图、完整 log、对照快照不

* [探索不得把会话开始时的 `git status` 快照当成「现在还没提交」；已在仓库历史里的改动不是本 change 包袱](./process/mem-266-explore-not-stale-git-status.md) - 探索不得把会话开始时的 `git status` 快照当成「现在还没提交」；已在仓库历史里的改动不是本 change 包

* [所有 DeepSeek 云端请求整次等待统一 60 秒，不按能力再分档。长口播稿仍可能超时，不得借此改玻璃或形变](./process/mem-293-cloud-call-timeout-60s.md) - 所有 DeepSeek 云端请求整次等待统一 60 秒，不按能力再分档。长口播稿仍可能超时，不得借此改玻璃或形变


## 实现陷阱

* [关注和排斥倾向的披露必须是关系图：主题当枢纽，标签挂在所属主题下。真机否定星图或星云后整套撤掉，禁止再画三维星图](./pitfalls/mem-339-insight-disclosure-graph.md) - 关注和排斥倾向的披露必须是关系图：主题当枢纽，标签挂在所属主题下。真机否定星图或星云后整套撤掉，禁止再画三维星图

* [未收藏阅读事实保留 1 年，只给读过、深度、主题占比、漂移、盲点计算。总结和分流提示词仍只看近 7 天](./pitfalls/mem-341-reading-facts-one-year.md) - 未收藏阅读事实保留 1 年，只给读过、深度、主题占比、漂移、盲点计算。总结和分流提示词仍只看近 7 天

* [阅读洞察周期快照并进画像同一份存储。不感兴趣向量库仍独立，习惯页统计、导出和配置导入导出仍须带上，不能只看主向量库](./pitfalls/mem-342-insight-merged-into-profile.md) - 阅读洞察周期快照并进画像同一份存储。不感兴趣向量库仍独立，习惯页统计、导出和配置导入导出仍须带上，不能只看主向量库

* [换周期时洞察卡高度跟着内容变，列表走统一位移。洞察卡和漂移卡不再套高度形变](./pitfalls/mem-344-insight-period-list-motion.md) - 换周期时洞察卡高度跟着内容变，列表走统一位移。洞察卡和漂移卡不再套高度形变

* [异常组外部证据卡标题只留报纸或网页标题，不得把记者署名和正文粘进去](./pitfalls/mem-338-anomaly-evidence-title-byline.md) - 异常组外部证据卡标题只留报纸或网页标题，不得把记者署名和正文粘进去

* [设置页 Embedding / Main 校验是用户主动操作，不得走后台让路门控。内存不够走 CPU 时，仍能推理的模型不得报失败。动态形状未完成时成功提示不加](./pitfalls/mem-336-embedding-validate-no-yield.md) - 设置页 Embedding / Main 校验是用户主动操作，不得走后台让路门控。内存不够走 CPU 时，仍能推理的模型

* [书房摘要卡上的本周读过、平均深度、盲点和主题占比必须与习惯页选「本周」同一套计算](./pitfalls/mem-335-habit-summary-week-metrics.md) - 书房摘要卡上的本周读过、平均深度、盲点和主题占比必须与习惯页选「本周」同一套计算

* [阅读洞察分类、漂移、盲点的点名必须是完整短语，最多 16 字，写不下就不用，禁止截半截](./pitfalls/mem-333-reading-insight-complete-phrase.md) - 阅读洞察分类、漂移、盲点的点名必须是完整短语，最多 16 字，写不下就不用，禁止截半截

* [每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值相等的 `ModifierNodeEle](./pitfalls/mem-329-modifier-lambda-never-skips.md) - 每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值

* [内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深比。会话正文与页面已读出的正文内容相同时](./pitfalls/mem-328-compose-content-equal-list-swap.md) - 内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深

* [应用内 PDF 横竖屏须用阅读线页内比例做会话记忆；拆树瞬间第 1 页采样不得覆盖旧锚点；关篇等宿主 detach 再关文档；禁止用透明度藏阅读器等恢复](./pitfalls/mem-324-pdf-session-anchor-reading-line.md) - 应用内 PDF 横竖屏须用阅读线页内比例做会话记忆；拆树瞬间第 1 页采样不得覆盖旧锚点；关篇等宿主 detach 再关

* [横屏右栏残留的设置子页即使当前栏目未选中，只要还在窗口里，调试包命中和读屏就必须保留。禁止只因未选中删掉返回钮。左栏可以不登记](./pitfalls/mem-316-cli-hit-visible-leftover.md) - 横屏右栏残留的设置子页即使当前栏目未选中，只要还在窗口里，调试包命中和读屏就必须保留。禁止只因未选中删掉返回钮。左栏可以

* [下拉刷新收起被打断时，回弹没走完不得先清「正在按住」而留下位移，否则胶囊停在「下拉刷新」](./pitfalls/mem-317-pull-refresh-close-holding.md) - 下拉刷新收起被打断时，回弹没走完不得先清「正在按住」而留下位移，否则胶囊停在「下拉刷新」

* [交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .value；只靠闭包带过去的值宿主不会跟着变，冷](./pitfalls/mem-319-floating-portal-read-state.md) - 交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .valu

* [命令行要点某一行时，必须点它露出来、且没被顶栏、侧栏或系统手势带挡住的那一块。行不在树上就按既定方向甩，滑不动才换方向。禁止再写不看命中框的固定位置](./pitfalls/mem-304-cli-tap-visible-slice.md) - 命令行要点某一行时，必须点它露出来、且没被顶栏、侧栏或系统手势带挡住的那一块。行不在树上就按既定方向甩，滑不动才换方向。

* [横屏左栏必须是竖屏底岛转成竖向。禁止另画一列 TAB。样式、间距、按压和光晕都跟竖屏岛，做出来不像就重做](./pitfalls/mem-306-landscape-island-is-portrait-island.md) - 横屏左栏必须是竖屏底岛转成竖向。禁止另画一列 TAB。样式、间距、按压和光晕都跟竖屏岛，做出来不像就重做

* [岛上选中和未选中只能有一份字，避让只挪格内那一份。横屏太矮不做摄像头避让。一格最矮不低于迷你播放器，高屏可以更高](./pitfalls/mem-307-island-slot-one-label.md) - 岛上选中和未选中只能有一份字，避让只挪格内那一份。横屏太矮不做摄像头避让。一格最矮不低于迷你播放器，高屏可以更高

* [横屏岛和播放器整组贴屏幕底，离底 32dp，播放器在上，岛不让位。不是垂直居中。按压放大可以越过这 32dp，不得裁切](./pitfalls/mem-308-landscape-island-bottom-32.md) - 横屏岛和播放器整组贴屏幕底，离底 32dp，播放器在上，岛不让位。不是垂直居中。按压放大可以越过这 32dp，不得裁切

* [父栏顶板不要 8dp 或更宽的渐隐。镂空跟着岛和播放器的形变。禁止为去掉浅色块把筛选行撤出左栏，也禁止私自把 8dp 改成 20dp](./pitfalls/mem-309-top-plate-no-fade-band.md) - 父栏顶板不要 8dp 或更宽的渐隐。镂空跟着岛和播放器的形变。禁止为去掉浅色块把筛选行撤出左栏，也禁止私自把 8dp 改

* [换栏时伸进左栏的内容被裁，只关裁切不够。承载透明度的那一层要向左伸出左栏宽，缩放留在内层](./pitfalls/mem-310-tab-switch-alpha-layer-extent.md) - 换栏时伸进左栏的内容被裁，只关裁切不够。承载透明度的那一层要向左伸出左栏宽，缩放留在内层

* [版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记](./pitfalls/mem-288-migration-version-continuity.md) - 版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记

* [资讯页退出搜索时，列表顶距只用顶栏实测高度。禁止用筛选行完全展开后的估算高度抢先把摘要卡和列表顶到位](./pitfalls/mem-289-home-search-exit-motion.md) - 资讯页退出搜索时，列表顶距只用顶栏实测高度。禁止用筛选行完全展开后的估算高度抢先把摘要卡和列表顶到位

* [面板不要缩放玻璃来假装从触发点长开。真机否定后保持底部升起。禁止改玻璃采样或拖拽期关玻璃来配合这种动画](./pitfalls/mem-290-panel-trigger-scale-rejected.md) - 面板不要缩放玻璃来假装从触发点长开。真机否定后保持底部升起。禁止改玻璃采样或拖拽期关玻璃来配合这种动画

* [统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面板里的高度过渡直接到最终值；禁止改玻璃、](./pitfalls/mem-286-unified-panel-open-content-size.md) - 统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面

* [CLI 多步必须打到真实命中点（DOWN 按住再 UP），禁止只写路由/开关终态；按住等待不得堵主线程](./pitfalls/mem-243-cli-finger-tap.md) - CLI 多步必须打到真实命中点（DOWN 按住再 UP），禁止只写路由/开关终态；按住等待不得堵主线程

* [已在目标页/目标开关态也必须重放按压；已在前台禁止再起 CliWarmActivity，否则动画在暂停窗口播完用户只看到终态](./pitfalls/mem-244-cli-visible-gesture.md) - 已在目标页/目标开关态也必须重放按压；已在前台禁止再起 CliWarmActivity，否则动画在暂停窗口播完用户只看到

* [开关命令只朝 `--enabled` 拨一次；已在目标态不得先拨反再拨回](./pitfalls/mem-245-cli-switch-once.md) - 开关命令只朝 `--enabled` 拨一次；已在目标态不得先拨反再拨回

* [有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog.confirm`。禁止用清理数据的确认](./pitfalls/mem-247-cli-dialog-blocks-open.md) - 有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog

* [息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 ColorOS 上丢事件](./pitfalls/mem-218-prevec-screenoff-exported-broadcast.md) - 息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 Co

* [1px 保活浮层必须保留。浮层在且 Activity 未 Resume 须判非交互；禁止拆浮层换续跑。NotStarted 不得计入 FGS 保活](./pitfalls/mem-219-prevec-keepalive-overlay-lifecycle.md) - 1px 保活浮层必须保留。浮层在且 Activity 未 Resume 须判非交互；禁止拆浮层换续跑。NotStarte

* [`RUNNING_FULL` 必须用 FULL 档；禁止因屏幕仍亮降成 CONCESSION。已是 FULL 时 ON_STOP 也必须再武装](./pitfalls/mem-220-prevec-full-profile-follows-mode.md) - `RUNNING_FULL` 必须用 FULL 档；禁止因屏幕仍亮降成 CONCESSION。已是 FULL 时 ON_

* [ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onStop` 立刻武装保活，浮层在则 ON_](./pitfalls/mem-221-prevec-keepalive-activity-onstop.md) - ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onS

* [ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁止先 release 留空窗](./pitfalls/mem-222-prevec-screenoff-oplus-force-release-wakelock.md) - ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁

* [ColorOS Hans LcdOff 可冻整个 UID。自启动/关联启动深链失败禁止回落应用详情冒充；只能打开设置搜索。禁止静音媒体假播放豁免](./pitfalls/mem-223-prevec-screenoff-hans-lcdoff-freeze.md) - ColorOS Hans LcdOff 可冻整个 UID。自启动/关联启动深链失败禁止回落应用详情冒充；只能打开设置搜索

* [横屏左滑卡须仍在列表里跟手伸进已有全页源的 Rail 带。禁止藏树内卡再画进源、左栏叠第二张、只垫窗外采样](./pitfalls/mem-224-landscape-swipe-under-rail-same-card.md) - 横屏左滑卡须仍在列表里跟手伸进已有全页源的 Rail 带。禁止藏树内卡再画进源、左栏叠第二张、只垫窗外采样

* [OpenCL/warmup 完成禁止把 JNI 残留 MNN 指标写入推理历史；解析失败禁止空表覆盖。与 mem-207 相邻，不是同一 scene](./pitfalls/mem-225-opencl-warmup-must-not-write-inference-history.md) - OpenCL/warmup 完成禁止把 JNI 残留 MNN 指标写入推理历史；解析失败禁止空表覆盖。与 mem-207

* [资讯 TAB 访问后须 keepAlive；完全离屏 skip-draw。禁止为少采玻璃卸树或关 Backdrop/形变](./pitfalls/mem-226-home-tab-offscreen-skip-draw-keep-alive.md) - 资讯 TAB 访问后须 keepAlive；完全离屏 skip-draw。禁止为少采玻璃卸树或关 Backdrop/形变

* [首页内存列表已有、warmup/磁盘快照没有的 link 时禁止整表替换；启动自动刷新与手动刷新须共用 Job。与 mem-090 相关，不是同一 scene](./pitfalls/mem-227-feed-ui-ahead-of-stale-snapshot.md) - 首页内存列表已有、warmup/磁盘快照没有的 link 时禁止整表替换；启动自动刷新与手动刷新须共用 Job。与 me

* [分类 BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒；接点约 0.35 秒等功率交叉。禁止短裁 groove、禁止开头和自己交叉](./pitfalls/mem-228-podcast-bgm-full-remainder-loop-xfade.md) - 分类 BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒；接点约 0.35 秒等功率交叉。禁止短裁 groove、禁止开

* [`pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得要求 tran](./pitfalls/mem-229-podcast-auto-continue-pause-at-end.md) - `pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_M

* [RSS 未变须条件 GET（ETag/Last-Modified）跳过正文与源级 DCS；禁止未变源当全量刷新](./pitfalls/mem-230-rss-conditional-get-skip-unchanged.md) - RSS 未变须条件 GET（ETag/Last-Modified）跳过正文与源级 DCS；禁止未变源当全量刷新

* [RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateF](./pitfalls/mem-235-feed-pubdate-retention.md) - RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`）

* [主题标签网格分页测宽用 `TextPaint` 估算，禁止在滚动/进视野路径用 Compose `TextMeasurer`](./pitfalls/mem-236-topic-tag-chip-measure.md) - 主题标签网格分页测宽用 `TextPaint` 估算，禁止在滚动/进视野路径用 Compose `TextMeasure

* [Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list_titles.json` 灌表，单条 ](./pitfalls/mem-214-dcs-feed-title-table-no-replace.md) - Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list

* [旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `setup-mnn-llm.sh` 的 `M](./pitfalls/mem-204-npu-pack-switch-is-dead-path.md) - 旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `se

* [调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射同一后端。旧 autotest 剧本已拆](./pitfalls/mem-205-autotest-three-tiers.md) - 调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射

* [warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_us`/`sample_us`；收藏空壳](./pitfalls/mem-207-llm-warmup-wipe-counters.md) - warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_

* [分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCenterOverflow`。高亮走现有唯一](./pitfalls/mem-155-pane-divider-glow-confine.md) - 分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCen

* [`orderedMediaGalleryItems` 须 walk `TableBlock`/`InlineImageSpan`；否则表内图不进全屏画廊与 he](./pitfalls/mem-156-article-table-gallery-walk.md) - `orderedMediaGalleryItems` 须 walk `TableBlock`/`InlineImageS

* [文章 Live/HDR 检测须保留原始文件字节；Coil 解码位图丢 XMP/尾部视频](./pitfalls/mem-157-article-media-original-bytes.md) - 文章 Live/HDR 检测须保留原始文件字节；Coil 解码位图丢 XMP/尾部视频

* [Catalog 滑条轨道 `drawBackdrop` 自采样会 HWUI 无限递归闪退；仅 thumb 白面 + gutter](./pitfalls/mem-159-catalog-slider-no-self-backdrop.md) - Catalog 滑条轨道 `drawBackdrop` 自采样会 HWUI 无限递归闪退；仅 thumb 白面 + gu

* [HDR 角标 `decodedHasGainmap` 在 `ArticleImageBlockContent`；HEIC 解码在 `LivePhotoStill](./pitfalls/mem-160-hdr-badge-decode-split.md) - HDR 角标 `decodedHasGainmap` 在 `ArticleImageBlockContent`；HEIC

* [岛拖动须 `DampedDragAnimation`+窗口坐标 `bottomCapsuleIslandFollowFinger`；松手 `CatalogBot](./pitfalls/mem-164-bottom-island-catalog-drag.md) - 岛拖动须 `DampedDragAnimation`+窗口坐标 `bottomCapsuleIslandFollowFi

* [`UnifiedCapsuleButton`/`UnifiedCircleButton` 只借 Catalog **玻璃**；按压禁 `InteractiveH](./pitfalls/mem-165-catalog-no-interactive-highlight.md) - `UnifiedCapsuleButton`/`UnifiedCircleButton` 只借 Catalog **玻璃

* [Catalog 开关/滑条着色走主题 `primary`；禁抄 iOS 绿 `#34C759` / 滑条蓝 `#0088FF`](./pitfalls/mem-166-catalog-theme-primary-not-ios.md) - Catalog 开关/滑条着色走主题 `primary`；禁抄 iOS 绿 `#34C759` / 滑条蓝 `#0088

* [`HdrGlassSampleBridge` 禁 `remember(slots)` 冻槽位/停 publish；滚动期 `onGloballyPosition](./pitfalls/mem-167-hdr-glass-no-freeze-slots.md) - `HdrGlassSampleBridge` 禁 `remember(slots)` 冻槽位/停 publish；滚动期

* [`HdrGlSurfaceSafety` 仅认本栏 `hostListScrollInProgress`；禁全局 `ListScrollSession` 推迟邻](./pitfalls/mem-168-hdr-surface-host-scroll-not-global.md) - `HdrGlSurfaceSafety` 仅认本栏 `hostListScrollInProgress`；禁全局 `Li

* [`ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgress` 互相覆盖](./pitfalls/mem-169-list-scroll-refcount.md) - `ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgres

* [sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数（本版 A/B 中点≈0.938）](./pitfalls/mem-191-ui-width-density-large-sw.md) - sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数

* [正文图：**单击**进全屏 gallery、**长按**播 Live；须在 Coordinator 写死优先级](./pitfalls/mem-172-article-tap-gallery-long-press-live.md) - 正文图：**单击**进全屏 gallery、**长按**播 Live；须在 Coordinator 写死优先级

* [HDR/Live 角标并排 8.dp；画不下 **裁在图内**；禁 `InteractiveChipPressPopup`](./pitfalls/mem-174-media-badge-8dp-clip-in-image.md) - HDR/Live 角标并排 8.dp；画不下 **裁在图内**；禁 `InteractiveChipPressPopup

* [文章预览 `shouldResolveRepositoryForArticlePreviewDisplay` 恒 false；预览走 URL，勿假设 dataM](./pitfalls/mem-177-article-preview-always-url.md) - 文章预览 `shouldResolveRepositoryForArticlePreviewDisplay` 恒 fal

* [光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgress=0` + `deferClockUn](./pitfalls/mem-178-show-press-finger-down-only.md) - 光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgres

* [岛光晕用岛自身 `shapeMask` 尺寸；禁砍半径/亮度「露邻项」（见 mem-076）](./pitfalls/mem-179-island-glow-no-shrink-for-neighbors.md) - 岛光晕用岛自身 `shapeMask` 尺寸；禁砍半径/亮度「露邻项」（见 mem-076）

* [Live 封面↔播放↔末帧切换须遵守 mem-002 静图/GIF crossfade 分叉，禁闪烁](./pitfalls/mem-185-live-crossfade-mem002.md) - Live 封面↔播放↔末帧切换须遵守 mem-002 静图/GIF crossfade 分叉，禁闪烁

* [覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePolicy` 分叉，勿先改 OkHttp/](./pitfalls/mem-154-coil-prune-align-feed.md) - 覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePo

* [AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.matching`.configureEac](./pitfalls/mem-150-agp9-test-task-matching.md) - AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.ma

* [OkHttp 5 在 Android classpath 上是 `okhttp-android`；钉点守卫须扫解析后的 `com.squareup.okhttp](./pitfalls/mem-149-okhttp-android-classpath-pin.md) - OkHttp 5 在 Android classpath 上是 `okhttp-android`；钉点守卫须扫解析后的 

* [KGP 与 AGP 超出完整支持表时，须在 UPGRADE 写明当时版本，并区分 compile-red / runtime-red 停机，禁止视觉降级换绿](./pitfalls/mem-146-kgp-agp-out-of-matrix.md) - KGP 与 AGP 超出完整支持表时，须在 UPGRADE 写明当时版本，并区分 compile-red / runti

* [UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `CompositingStrategy.Modu](./pitfalls/mem-148-dialog-overlay-modulate-alpha.md) - UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `Comp

* [AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先不画开关」；须预读或整页就绪后再首帧渲染](./pitfalls/mem-143-capability-switch-hydration.md) - AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先

* [首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `computeSections`。文章页视频外](./pitfalls/mem-011-home-feed-sections-cache.md) - 首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `com

* [`STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-enable 须 purge + `markR](./pitfalls/mem-027-capability-insight-stub.md) - `STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-ena

* [正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用 `ArticleImageLoadPh](./pitfalls/mem-031-article-body-image-pipeline.md) - 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用

* [worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`；禁止依](./pitfalls/mem-032-batch-empty-abort-reschedule.md) - worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 

* [`suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems` 在主线程跑 207 条正文过滤致 Da](./pitfalls/mem-036-suspend-fun-io-dispatch.md) - `suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems`

* [Dialog/Panel blur/透明度对齐须改 UnifiedGlassSurface 等单点，禁止 Screen 局部 patch 导致弹窗/面板/顶栏分](./pitfalls/mem-051-unified-overlay-glass-single-pipeline.md) - Dialog/Panel blur/透明度对齐须改 UnifiedGlassSurface 等单点，禁止 Screen 

* [全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；**禁止**用全屏层 `](./pitfalls/mem-053-article-fullscreen-gallery-hero.md) - 全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+

* [渐变摘要/分流卡内按钮/可选中标签 frosted 须 `GradientCardChromeScope` 内源；禁止用页 Feed 源或 `secondary](./pitfalls/mem-059-gradient-card-chrome-scope.md) - 渐变摘要/分流卡内按钮/可选中标签 frosted 须 `GradientCardChromeScope` 内源；禁止用

* [Coil keep set 禁止 per-px 全宽采样键爆炸；正文 HTTP URL 保留键须 bounded；冷启动 `collectImageCacheK](./pitfalls/mem-060-image-cache-keep-set.md) - Coil keep set 禁止 per-px 全宽采样键爆炸；正文 HTTP URL 保留键须 bounded；冷启动

* [预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标志并 `ensureRunning` 恢](./pitfalls/mem-062-prevec-watchdog-encode-lock.md) - 预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标

* [页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.renderEffect`（如 homeSnap](./pitfalls/mem-064-overlay-backdrop-blur-draw-phase.md) - 页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.rend

* [液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导致跟手割裂](./pitfalls/mem-074-interactive-chrome-deform-reach.md) - 液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导

* [Dialog exportedBackdrop 回落 LocalOverlayBackdrop 会自采闪退；须拆环保留输入栏对齐](./pitfalls/mem-095-dialog-backdrop-self-sample.md) - Dialog exportedBackdrop 回落 LocalOverlayBackdrop 会自采闪退；须拆环保留输

* [frostedDrawExtendTop 加在采样源会把整页内容上移吃掉顶栏 16dp 间距](./pitfalls/mem-096-frosted-extend-eats-content-gap.md) - frostedDrawExtendTop 加在采样源会把整页内容上移吃掉顶栏 16dp 间距

* [Backdrop TileMode.Clamp 无 RenderEffect 时不扩 padding，顶边 blur 核被裁呈「丢 blur」](./pitfalls/mem-097-backdrop-clamp-top-blur.md) - Backdrop TileMode.Clamp 无 RenderEffect 时不扩 padding，顶边 blur 核

* [播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` remount 后须捕获 mount 前位置并](./pitfalls/mem-107-podcast-article-shared-lazyliststate.md) - 播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` rem

* [`shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic.isNotEmpty()`）；禁止用恒](./pitfalls/mem-110-selection-settle-dataSettled.md) - `shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic

* [掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + ](./pitfalls/mem-113-unified-panel-symmetric-motion.md) - 掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 Fas

* [本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `SurfaceView.setDesiredHdrH](./pitfalls/mem-114-per-layer-hdr-gles.md) - 本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `Surfac

* [已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 SurfaceView，否则跟手卡](./pitfalls/mem-124-hdr-glow-follow-no-snapshot.md) - 已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 Surfac

* [收藏任务禁止只用全局 `favoriteAutoSummaryGenerating` 单旗标代表多篇；须按 link + 租约](./pitfalls/mem-131-favorite-summary-global-flag.md) - 收藏任务禁止只用全局 `favoriteAutoSummaryGenerating` 单旗标代表多篇；须按 link +

* [CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工作集：decode 从 ~14 掉到 ~](./pitfalls/mem-132-cpu-mmap-no-touch-pages.md) - CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工

* [Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光晕消散须 withFrameNanos ](./pitfalls/mem-139-glow-release-frame-cap.md) - Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光

* [Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时用 `@Suppr](./pitfalls/mem-232-compose-snapshot-senseless-comparison.md) - Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is al

* [压 M3 internal（INVISIBLE_MEMBER/INVISIBLE_REFERENCE）告警不要再加抑制名（UNSUPPORTED/UNSPECI](./pitfalls/mem-233-m3-internal-suppress-names.md) - 压 M3 internal（INVISIBLE_MEMBER/INVISIBLE_REFERENCE）告警不要再加抑制名

* [Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们做动态门控（pending 禁网、Ref](./pitfalls/mem-237-coil-dynamic-network-gating.md) - Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们

* [ColorOS HANS 防火墙限制非前台 UID 联网（`activeNetwork` 无 VALIDATED）；冷启动「进程已起、UID 未完成 fg 切换](./pitfalls/mem-238-coloros-hans-network-gate.md) - ColorOS HANS 防火墙限制非前台 UID 联网（`activeNetwork` 无 VALIDATED）；冷启

* [ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 副](./pitfalls/mem-239-lifecycle-stable-state-debounce.md) - ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/O

* [调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新快照补轮）](./pitfalls/mem-240-scheduler-lock-no-long-run.md) - 调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新

* [首页 skip-merge 必须释放云端租约，不得绑在 bump 上；速览占 lane 空等分流会全卡死](./pitfalls/mem-250-insight-cloud-lease-skip-merge.md) - 首页 skip-merge 必须释放云端租约，不得绑在 bump 上；速览占 lane 空等分流会全卡死

* [预向量化让路只认端侧摘要 JNI 占用；云端摘要排队不得当 onDevice；占用计数须包住全部 return](./pitfalls/mem-251-prevec-yield-jni-only.md) - 预向量化让路只认端侧摘要 JNI 占用；云端摘要排队不得当 onDevice；占用计数须包住全部 return

* [旧异常条拆掉后禁止留 `home.anomaly.open` / `expand` 空壳令；组标题只留 `home.heap.title`](./pitfalls/mem-252-cli-no-empty-anomaly-alias.md) - 旧异常条拆掉后禁止留 `home.anomaly.open` / `expand` 空壳令；组标题只留 `home.he

* [主题组按组内最新一篇分 24h/7天/更早，禁止用 NOW 档把旧堆顶到最前；组内仍是读>稍后>可跳过](./pitfalls/mem-254-home-heap-order-recency.md) - 主题组按组内最新一篇分 24h/7天/更早，禁止用 NOW 档把旧堆顶到最前；组内仍是读>稍后>可跳过

* [自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合](./pitfalls/mem-255-inbox-triage-incremental-pending.md) - 自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合

* [CLI 给列表卡让开顶底栏时，只裁落在列表视口内的滚动内容；竖屏文章 overlay 的关闭/菜单钮禁止一并裁](./pitfalls/mem-260-cli-chrome-clip-viewport-only.md) - CLI 给列表卡让开顶底栏时，只裁落在列表视口内的滚动内容；竖屏文章 overlay 的关闭/菜单钮禁止一并裁

* [新 ProcessGraph bind 必须有守卫并接到三阶段清单，禁止只靠全量单测碰巧扫到](./pitfalls/mem-262-process-graph-bind-must-guard.md) - 新 ProcessGraph bind 必须有守卫并接到三阶段清单，禁止只靠全量单测碰巧扫到

* [生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 Release](./pitfalls/mem-263-visible-for-tests-not-in-prod.md) - 生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 R

* [Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好](./pitfalls/mem-264-gradle-doLast-no-task-project.md) - Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout 

* [全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → prepareTree 栈溢出 SIGSEG](./pitfalls/mem-265-gallery-chrome-outside-source.md) - 全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → pr

* [多列表共用的进出/错开/弹簧位移必须叫 `CardListSoft*`；禁止 `HomeFeed*` / `newsFeed*` 冒充共用名](./pitfalls/mem-267-card-list-soft-shared-names.md) - 多列表共用的进出/错开/弹簧位移必须叫 `CardListSoft*`；禁止 `HomeFeed*` / `newsFe

* [柔和档列表空态须保持 `LazyColumn` 挂着、空态叠上；禁止卸成空 Box 换闪切](./pitfalls/mem-268-empty-soft-list-keep-column.md) - 柔和档列表空态须保持 `LazyColumn` 挂着、空态叠上；禁止卸成空 Box 换闪切

* [WAF 浏览器门控与人机门控禁止揉成一个布尔；空白文档上的过期 token 不算过关；未确认人机禁止 skip OkHttp；落盘失败不得 Failed 拆人机](./pitfalls/mem-269-article-waf-two-gates.md) - WAF 浏览器门控与人机门控禁止揉成一个布尔；空白文档上的过期 token 不算过关；未确认人机禁止 skip OkHt

* [屏外仍留下的卡必须就地淡入，禁止从旧下标弹簧飞过来冒充柔和](./pitfalls/mem-270-offscreen-stay-enter-in-place.md) - 屏外仍留下的卡必须就地淡入，禁止从旧下标弹簧飞过来冒充柔和

* [文章验证 tip 以全文已在收口，禁止跟解锁倒计时挂死，禁止为 tip 另开 API](./pitfalls/mem-273-article-waf-tip-fulltext-close.md) - 文章验证 tip 以全文已在收口，禁止跟解锁倒计时挂死，禁止为 tip 另开 API

* [冷启动抠耗时不得把离屏 TAB 整棵卸出树，否则第一次切过去会现挂整页](./pitfalls/mem-274-cold-start-tab-layer.md) - 冷启动抠耗时不得把离屏 TAB 整棵卸出树，否则第一次切过去会现挂整页

* [来源/日期/状态筛选不得改已存组序；本次进程里筛选仍要生效，冷启动恢复默认](./pitfalls/mem-275-home-filter-vs-snapshot.md) - 来源/日期/状态筛选不得改已存组序；本次进程里筛选仍要生效，冷启动恢复默认

* [分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住再消失](./pitfalls/mem-277-triage-refresh-tip-one-source.md) - 分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住

* [更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组](./pitfalls/mem-278-heap-move-persist-first-screen.md) - 更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组

* [1px 保活窗仅「已武装」不得单独显示。没有推理、没有预向量化余量、也不在等资讯缓存时必须收；等缓存或仍有余量必须留。退后台仍武装](./pitfalls/mem-279-keepalive-overlay-idle.md) - 1px 保活窗仅「已武装」不得单独显示。没有推理、没有预向量化余量、也不在等资讯缓存时必须收；等缓存或仍有余量必须留。退

* [没有可见推理车道时禁止用「推理任务进行中」占位再挂前台服务。只有预向量化时文案必须写预向量化](./pitfalls/mem-280-orphan-inference-live-update.md) - 没有可见推理车道时禁止用「推理任务进行中」占位再挂前台服务。只有预向量化时文案必须写预向量化

* [Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透明材质垫页面底色。流动色要在同一次采样里](./pitfalls/mem-281-glass-edge-blur-bitmap-pad.md) - Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透

* [Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`](./pitfalls/mem-294-compose-112-window-coord-cache.md) - Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRo

* [播客全页收起禁止倒放展开曲线。该曲线前段走完绝大部分，倒放后后段会陡。收起和展开必须成对看整段，现为同曲线 700 毫秒](./pitfalls/mem-295-podcast-collapse-curve.md) - 播客全页收起禁止倒放展开曲线。该曲线前段走完绝大部分，倒放后后段会陡。收起和展开必须成对看整段，现为同曲线 700 毫秒

* [迷你播放器只跟底板左缘平移以保住间距，自身不缩放。修播放器不得拆掉底岛玻璃层上已有的按压缩放](./pitfalls/mem-296-miniplayer-plate-gap.md) - 迷你播放器只跟底板左缘平移以保住间距，自身不缩放。修播放器不得拆掉底岛玻璃层上已有的按压缩放

* [播客全页溶成迷你播放器只挂在迷你播放器路径。从卡片打开再收回不得套上播放器图标和玻璃](./pitfalls/mem-297-podcast-card-dissolve-leak.md) - 播客全页溶成迷你播放器只挂在迷你播放器路径。从卡片打开再收回不得套上播放器图标和玻璃

* [收回落点一条路径一条口径。在所有收回上加「位置差不多就别改」，会把另一条收回钉在旧位置](./pitfalls/mem-298-return-rect-shared-path.md) - 收回落点一条路径一条口径。在所有收回上加「位置差不多就别改」，会把另一条收回钉在旧位置

* [迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆环走完才消失并真正停止。停止图标禁止改红](./pitfalls/mem-299-miniplayer-stop-countdown.md) - 迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆

* [「收起光晕更快」不得把返回按钮从 640ms 压到约 220ms。返回对照日志里的毫秒，并沉在父栏下面](./pitfalls/mem-300-back-glow-not-dismiss-fast.md) - 「收起光晕更快」不得把返回按钮从 640ms 压到约 220ms。返回对照日志里的毫秒，并沉在父栏下面

* [竖屏全屏盖住已选栏目后只停画、不卸树。须等页面长满且不透明，禁止按固定时长判断已盖住，也禁止为修空白删掉停画。录首页快照时不得停画](./pitfalls/mem-283-fullscreen-cover-skip-draw.md) - 竖屏全屏盖住已选栏目后只停画、不卸树。须等页面长满且不透明，禁止按固定时长判断已盖住，也禁止为修空白删掉停画。录首页快照

* [横屏没在看的栏目不得登记系统返回，否则一次返回会先关掉背后那一栏。当前栏没有子页时也不去关背后](./pitfalls/mem-291-landscape-back-hidden-tab.md) - 横屏没在看的栏目不得登记系统返回，否则一次返回会先关掉背后那一栏。当前栏没有子页时也不去关背后

* [转屏后收回用当前布局里的入口，露出一截算还在眼前。禁止用转屏前截图，也禁止只靠点击后很短的新鲜度](./pitfalls/mem-292-rotation-return-live-entry.md) - 转屏后收回用当前布局里的入口，露出一截算还在眼前。禁止用转屏前截图，也禁止只靠点击后很短的新鲜度

* [全屏上一首或下一首：播放器没装着当前这一集时，只改壳层展开中的播客，不改播放器，也不记在某一个横屏或竖屏宿主](./pitfalls/mem-284-podcast-fullscreen-skip-shell-entry.md) - 全屏上一首或下一首：播放器没装着当前这一集时，只改壳层展开中的播客，不改播放器，也不记在某一个横屏或竖屏宿主

* [按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵控件。不得因此改小弹簧或缩放地板](./pitfalls/mem-285-press-anim-layer-phase.md) - 按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵


## 测试与验证

* [基线走查等首页刷新结束时，不能拿资讯卡是否出现来判断。横屏下拉时卡会从观察里消失，只看取消刷新和「正在刷新」](./verification/mem-343-baseline-refresh-idle-no-cards.md) - 基线走查等首页刷新结束时，不能拿资讯卡是否出现来判断。横屏下拉时卡会从观察里消失，只看取消刷新和「正在刷新」

* [采集脚本的长文字数门槛按当时屏幕高度相对长边缩小；矮视口接受露出大半且中心在屏内的卡片。不得改产品正文来凑，也不得沿用竖屏固定字数](./verification/mem-327-baseline-long-article-viewport.md) - 采集脚本的长文字数门槛按当时屏幕高度相对长边缩小；矮视口接受露出大半且中心在屏内的卡片。不得改产品正文来凑，也不得沿用竖

* [androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller` 须 ProGuard keep 并守](./verification/mem-325-pdf-r8-reflected-members.md) - androidx.pdf 反射 `getPdfView$pdf_compose` 与 `PdfView.scroller

* [冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal headroom` 常恒为 0、不可单独当](./verification/mem-326-coldstart-thermal-sample-freshness.md) - 冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal h

* [采集 baseline 走查找「查看更多」前必须先把资讯列表切到 AI 分流。普通列表没有这个入口](./verification/mem-314-baseline-walk-ai-mode.md) - 采集 baseline 走查找「查看更多」前必须先把资讯列表切到 AI 分流。普通列表没有这个入口

* [冷启动比的是首页就绪。WaitTime 比 TotalTime 多出来的是系统在拉起前的等待，应用改不了](./verification/mem-315-cold-start-wait-outside-app.md) - 冷启动比的是首页就绪。WaitTime 比 TotalTime 多出来的是系统在拉起前的等待，应用改不了

* [刷新 baseline 时，方法还在正式包里就必须保留上一份启动规则。封面预热、来源 logo、着色器缓存从启动段消失则不得写回、不得安装。走查没跑全之前，不要](./verification/mem-305-baseline-startup-carry.md) - 刷新 baseline 时，方法还在正式包里就必须保留上一份启动规则。封面预热、来源 logo、着色器缓存从启动段消失则

* [进页套餐和正式包冷启动都要竖屏、横屏各一遍。直板机调试包横屏必须真的以横屏界面起来，不能只拧系统方向](./verification/mem-311-walk-both-orientations.md) - 进页套餐和正式包冷启动都要竖屏、横屏各一遍。直板机调试包横屏必须真的以横屏界面起来，不能只拧系统方向

* [走查点播客卡播放键，点完禁止再甩。查看更多进文章多的专题，禁止点筛选。设置只滑父栏。矮横屏一次上划拉到空档另一头。长文先找到再甩。选点看观察里可点区域，禁止 0](./verification/mem-312-walk-real-targets.md) - 走查点播客卡播放键，点完禁止再甩。查看更多进文章多的专题，禁止点筛选。设置只滑父栏。矮横屏一次上划拉到空档另一头。长文先

* [无 `compileReleaseAndroidTestKotlin` 时 `compileDebugAndroidTestKotlin` 即项目等价；禁 co](./verification/mem-153-debug-androidtest-no-connected.md) - 无 `compileReleaseAndroidTestKotlin` 时 `compileDebugAndroidTe

* [`accept-partial-qa` 须在 `manual-qa.md` 标未测项+STOP_6 写明缺口；禁未测行勾 PASS](./verification/mem-187-stop6-partial-qa-contract.md) - `accept-partial-qa` 须在 `manual-qa.md` 标未测项+STOP_6 写明缺口；禁未测行勾

* [Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户点测哪包就分析哪包；禁止测 Releas](./verification/mem-192-coloros-logcat-livephoto-wash.md) - Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户

* [调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准](./verification/mem-302-debug-session-install-time.md) - 调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package

* [平板横屏开文套餐须先锁竖屏或只点可点卡；hits 有 `article.card` 不等于 tappable，禁止把 CLI 假红当产品没卡](./verification/mem-261-tablet-landscape-cli-open-pin.md) - 平板横屏开文套餐须先锁竖屏或只点可点卡；hits 有 `article.card` 不等于 tappable，禁止把 C

* [封面 QA：清 Coil 缓存（保留数据）后已缓存封面仍显示；永久 logo 须 feed 刷新恢复](./verification/mem-009-manual-qa-feed-cover.md) - 封面 QA：清 Coil 缓存（保留数据）后已缓存封面仍显示；永久 logo 须 feed 刷新恢复

* [来源筛选回归：爱范儿→打开视频→外跳返回→切「全部来源」须恢复全量；腾讯视频 v.qq.com 封面须显示；视频外链须经 `VideoPlatformLaunc](./verification/mem-014-manual-qa-home-filter-video.md) - 来源筛选回归：爱范儿→打开视频→外跳返回→切「全部来源」须恢复全量；腾讯视频 v.qq.com 封面须显示；视频外链须经

* [AI 速览中途停止且已有成功条目须出现单条「部分运行成功」历史卡；取消收尾须在 NonCancellable 写 DataStore](./verification/mem-016-manual-qa-ai-insight-partial.md) - AI 速览中途停止且已有成功条目须出现单条「部分运行成功」历史卡；取消收尾须在 NonCancellable 写 Dat

* [handoff 验收须 log：`claimed=true` + `生成中 n/N` 单调增；禁 dismiss/retain 当有 newPending](./verification/mem-025-manual-qa-ai-insight-handoff.md) - handoff 验收须 log：`claimed=true` + `生成中 n/N` 单调增；禁 dismiss/ret

* [Release toggle：disable 无 `evictTasksForDisabledCapability`；re-enable 见 `startBat](./verification/mem-028-manual-qa-capability-toggle.md) - Release toggle：disable 无 `evictTasksForDisabledCapability`；r

* [测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布当天收录、7 天未收藏清理），致 R10](./verification/mem-038-test-data-business-reality.md) - 测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布

* [installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）。声称安装成功或已修好须同时给出 adb](./verification/mem-043-adb-debug-package-id.md) - installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）

* [单测失败时禁止为绿测改用户已验收 OK 的生产代码；开发改行为须同 task 同步改单测](./verification/mem-056-tdd-sync-with-dev.md) - 单测失败时禁止为绿测改用户已验收 OK 的生产代码；开发改行为须同 task 同步改单测

* [Phase 1–6 必读 §测试与验证 + §实现陷阱 + mem-056；测试数据/断言须对齐业务现实（mem-038）](./verification/mem-057-read-test-pitfalls-mandatory.md) - Phase 1–6 必读 §测试与验证 + §实现陷阱 + mem-056；测试数据/断言须对齐业务现实（mem-038

* [形变单测 `LiquidGlassDeformTest` 覆盖 reach/饱和；改 `UnifiedInteractiveChromePhysics` 常量须](./verification/mem-075-liquid-glass-deform-test.md) - 形变单测 `LiquidGlassDeformTest` 覆盖 reach/饱和；改 `UnifiedInteracti

* [ANR/弹窗宽度/Tag 形变/方案 C 后端须有 *RegressionTest 死断言，禁止空口「已加固」](./verification/mem-098-liquid-glass-anr-dialog-tag-asserts.md) - ANR/弹窗宽度/Tag 形变/方案 C 后端须有 *RegressionTest 死断言，禁止空口「已加固」

* [Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../app/src/...` 回退路径，否则](./verification/mem-103-regression-test-source-path.md) - Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../

* [`GlassSampleSession*` / `OverlayCaptureStack*` / `GlassZBand*` / `LiquidGlassApi](./verification/mem-104-glass-session-regression-suite.md) - `GlassSampleSession*` / `OverlayCaptureStack*` / `GlassZBand

* [HDR/Live 验收须 debug 页 `HdrVerificationActivity` **内嵌**厂商样本（禁资讯流偶发当 PASS）；必须看验证页**](./verification/mem-115-hdr-verification-debug.md) - HDR/Live 验收须 debug 页 `HdrVerificationActivity` **内嵌**厂商样本（禁资

* [版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的机器上再测，都会造出变慢假象。降级安装会](./verification/mem-241-version-compare-same-code-form.md) - 版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的

