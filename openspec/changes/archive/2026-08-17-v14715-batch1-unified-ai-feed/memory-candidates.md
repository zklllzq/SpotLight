# memory-candidates — v14715-batch1-unified-ai-feed

- [架构锚点] UnifiedMenu 锚点取父 Box 而非触发控件；SettingRow 须把 Menu 挂右侧值区 | scene: unified-menu-anchor-trigger | source: Phase1 v14715 | confidence: high
- [边界与禁区] 玻璃背板对比只改前景 token/icon，禁止调 scrim/blur/去 Haze | scene: glass-fg-contrast-no-scrim | source: Phase1 v14715 | confidence: high
- [实现陷阱] 收藏任务全局 favoriteAutoSummaryGenerating 单旗标，多篇并发会互相抹状态 | scene: favorite-summary-global-flag | source: Phase1 v14715 | confidence: medium
- [用户强调] 清资讯缓存确认文案必须短，且写明不可恢复 | scene: cleanup-copy-short-irreversible | source: Phase2 v14715 | confidence: high
- [用户强调] 清理后倒计时用 UnifiedDialog 不可关，不用 toast | scene: cleanup-countdown-dialog | source: Phase2 v14715 | confidence: high
- [用户强调] 「全部状态」菜单四项不要 leading icon；禁止擅自换成 NewReleases/History 等无关图标 | scene: home-status-menu-no-leading-icon | source: STOP6 v14715 | confidence: high
- [实现陷阱] CPU mmap 大权重二次 generate：prefill 可正常、decode 掉档=干净页被回收；generate 前 fadvise WILLNEED | scene: cpu-mmap-second-decode-fault | source: STOP6 v14715 | confidence: high
- [用户强调] 连续任意次端侧任务（含 JSON 重试）decode 除热控外不得掉档，须正常速度+正常质量 | scene: on-device-decode-stable | source: STOP6 v14715 | confidence: high
- [实现陷阱] CPU 权重 mincore/整文件触页会挤掉 MNN 工作集，第一次 decode 从 ~14 tok/s 掉到 ~4；禁止再做阻塞补页 | scene: cpu-weight-mincore-regress | source: STOP6 v14715 | confidence: high
