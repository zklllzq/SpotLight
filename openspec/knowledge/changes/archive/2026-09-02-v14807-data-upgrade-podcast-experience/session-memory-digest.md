---
type: Session Memory Digest
title: Session — v14807-data-upgrade-podcast-experience
description: Phase artifact (session-memory-digest.md) for change v14807-data-upgrade-podcast-experience.
tags: [req-to-deliver, memory, phase-7, v14807-data-upgrade-podcast-experience]
timestamp: 2026-09-02T08:51:13Z
change: v14807-data-upgrade-podcast-experience
---
# Session Memory Digest

## 整段会话做了什么

v14807 从「升级窗从八十多跳完」扩成整仓版本感知迁移 + 播客体验。版本 1.4.8.07 / 14807；Debug `com.xmankevin.lightspot.debug`，Release `com.xmankevin.lightspot`。change 名由 `v14807-version-aware-database-migration` 改为 `v14807-data-upgrade-podcast-experience`。SearchConversations 未命中其它会话；主输入为本会话与 transcript `8e38bfc5-076e-42eb-a3ff-8b3d3b8b95c8`。

Explore：旧编排写死百分比、启动即写 `last_version_code`、无变化存储仍可能被扫。用户追问相邻/跨版本是否只做差量。STOP_2 中途追加：播客卡片/全页进度不跟时间走、字幕 seek 后进度条仍停在最左、切歌不恢复记忆位置；端侧 TTS 按每日/文章/话题换片头，正文期叠加分类 BGM，音量走统一卡片+滑条。BGM 资格后来锁成「仅 14807 起新生成、明确端侧系统 TTS」；历史与云端不加。视觉预览豁免：普通冷启动复用现有主题底与品牌图标，不画效果图。

Critic / Propose / Audit：迁移改成 registry + 双代状态 + 单调进度 + 进程级 single-flight；无变化 DCS/packed 禁止重写。播客播放事实迁入 Service 内 `PodcastPlaybackEngine`，UI 只读；切歌走单消费者命令队列和递增 revision。审计 hold-scope、full-rewrite。STOP_4 确认命令队列、位置独立 Store、BGM 不抢焦点。STOP_5 对 Splash 首帧、TalkBack、升级首个百分比、正式真机全表选 accept-defer。

Apply：删 `UpgradeMigrationManager`，新引擎唯一入口；冷启动无升级任务不得再叠自定义品牌壳，有升级才进数据库升级页。Gradle Wrapper 钉 9.7.1；14803 守卫改锁 UPGRADE 历史锚点。播客拆 Engine / StateStore / PositionStore / BGM 协调。用户授权「把第五阶段所有 task 自动开发完」，后又怒查未完就进测。

QA：PMA120。启动闪退、二次升级、自定义壳、冷启动慢于当时 HEAD、封面后出、资讯→播客→设置回资讯卡一下、新资讯卡被旧快照盖掉、OpenCL 预编译清空推理历史、RSS 未变仍全量拉、BGM 循环只有十几秒、自动续播开关失效。用户否决按源流水上屏；保护窗 8 秒改 3 秒后未改回。BGM 最终：从源曲 8 秒起到渐隐前整段循环，接点 0.35 秒等功率交叉。自动续播：认曲尾 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，禁止关 `pauseAtEndOfMediaItems`。STOP_6：`test-what-we-can` → 用户口头「已在真机上看过、没问题」=`user-verified-ok`；未测行保持 PENDING。Phase 7：`continue-archive` + `sync-now`；9 条未勾 task 书面豁免后勾选归档。

## 踩坑与回退

- 启动即写版本键导致「已升完再冷启动又跑一遍」；须 bootstrap 先读两份旧记录再写。
- 无升级仍叠品牌壳；用户改成仅升级页，系统 Splash 接到首页或升级页首帧。
- 冷启动对标 HEAD 多轮：NPU 探测回潮（mem-204）、封面空再出、资讯 TAB 卸树再挂、保护窗过长。禁止对照 HEAD 整文件还原；禁止为快卸玻璃/形变。
- 用户否决分源流式上屏；改为整表完成后写入，且 UI 已有、快照没有的 link 禁止整表替换。启动自动刷新与手动刷新须共用 Job。
- OpenCL 预编译把 JNI 残留 MNN 指标写入推理历史，解析失败当空表覆盖。预编译不是用户任务。
- BGM 生成按 groove 短裁，交叉淡化把开头和自己混。用户改为整段 8 秒余量 + 末尾对开头交叉。
- 自动续播要求「刚才还在播」，但曲尾暂停先把 transport 写成未在播。修判定，不关曲尾暂停。文章页若队列只有一首，开关开着也不续播。
- 归档前 DCS 主规格缺 ≥50 字 Purpose；`cold-start-brand-shell` 归档写入主规格时丢掉第二句，须补「无升级不得再叠品牌壳」。
- 助手曾把「可以了」当成整表验收通过；STOP_6 只确认 BGM 听感，整表仍 PENDING。

## 真机与单测债务

- 设备 PMA120 `3B164D00Z7M00000`。自动续播修复后 Debug `lastUpdateTime=2026-09-02 16:28:48`，Release `16:30:23`，versionName `1.4.8.07` / `1.4.8.07-debug`。
- 用户口头确认所见没问题；`manual-qa.md` 整表仍 PENDING（mem-187）。豁免未测：改前基线、Splash 到首帧、TalkBack/200% 字体、扬声器/耳机三类试听、30 分钟性能、11.2–11.4、最终发版门禁。
- 单测：迁移窗口/单飞/进度、播客进度与续播、`PodcastAutoContinueTest`、Feed UI 超前、RSS 条件 GET、ANR/玻璃/Tag/弹窗宽/CardRow 相关回归曾绿。未跑 androidTest。
- `openspec validate --archived` 全库仍有历史归档失败；本 change 豁免勾选后应本条 valid。
- Gradle `gradle.properties` 保持 `-Xmx2048m`；Release R8 仅命令行 `-Xmx4096m`。

## 建议写入 memory 的候选

- [实现陷阱] OpenCL/warmup 完成禁止把 JNI 残留 MNN 写入推理历史；解析失败禁止空表覆盖 | scene: opencl-warmup-must-not-write-inference-history | high | 与 mem-207 相邻不同 scene
- [实现陷阱] 资讯 TAB 访问后 keepAlive，完全离屏 skip-draw；禁止为少采玻璃卸树或关 Backdrop/形变 | scene: home-tab-offscreen-skip-draw-keep-alive | high
- [实现陷阱] 首页内存列表已有、warmup/磁盘快照没有的 link 时禁止整表替换；启动自动刷新与手动刷新共用 Job | scene: feed-ui-ahead-of-stale-snapshot | high | 与 mem-090 相关不同 scene
- [实现陷阱] 分类 BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒，接点约 0.35 秒等功率交叉；禁止短裁 groove、禁止开头和自己交叉 | scene: podcast-bgm-full-remainder-loop-xfade | high
- [实现陷阱] `pauseAtEndOfMediaItems` 曲尾后自动续播须认 STATE_ENDED / END_OF_MEDIA_ITEM，不得要求 transport 仍在播；禁止关曲尾暂停来连播 | scene: podcast-auto-continue-pause-at-end | high
- [实现陷阱] RSS 未变须条件 GET（ETag/Last-Modified）跳过正文与源级 DCS；禁止未变源当全量刷新 | scene: rss-conditional-get-skip-unchanged | high
