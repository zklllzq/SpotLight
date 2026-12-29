---
type: Implementation Retrospective
title: Implementation — v14807-data-upgrade-podcast-experience
description: Phase artifact (implementation-retrospective.md) for change v14807-data-upgrade-podcast-experience.
tags: [req-to-deliver, implementation, phase-5, v14807-data-upgrade-podcast-experience]
timestamp: 2026-09-02T08:51:13Z
change: v14807-data-upgrade-podcast-experience
---
# Implementation Retrospective

## Bug 修复链

- **组件/路径**：`InferenceTaskCoordinator` / `InferenceTaskHistoryDataStore` / `LlmTaskRouter`
  - **现象**：OpenCL 预编译完成后推理任务历史整表消失；加载阶段文案写成「加载 OpenCL 模型」。
  - **根因**：完成路径把 JNI warmup 残留 MNN 指标写入历史表；`parseRecordList` 失败当 `[]` 再写入盖掉旧记录。
  - **最终解法**：预编译不采残留 MNN；解析失败禁止空表覆盖（有内存副本则恢复）；阶段文案改为「加载模型中」。
  - **勿再犯**：warmup/预编译不是用户推理任务，禁止把 native 残留当历史记录落盘。

- **组件/路径**：`HomeTabLayerComposition` / `LightSpotHomeTabPagerLayers`
  - **现象**：资讯 → 播客 → 设置 → 再回资讯必卡一下。
  - **根因**：资讯 TAB 离屏后整棵卸树（避免隐藏 Feed 被页源录到），切回等于重挂整份 Feed。
  - **最终解法**：访问后 sticky keepAlive；完全离屏 skip-draw。可见层仍完整 Backdrop + 形变（mem-076）。
  - **勿再犯**：为少采玻璃而卸可见将回来的整棵 TAB；离屏只跳过绘制，不要拆 keepAlive 或降玻璃。

- **组件/路径**：`HomeViewModel` / `FeedListCompare.uiIsAheadOfFeedSnapshot`
  - **现象**：刷新后新资讯卡已上屏，随后整表消失。
  - **根因**：缩短冷启动列表保护窗后，启动自动刷新与手动刷新抢写；`loadFromCacheOnly` / 延后 flush 用落后 warmup 快照整表盖内存列表。
  - **尝试1**：按源完成就往列表推（用户否决「别这么改」后删除）。
  - **最终解法**：UI 已有快照没有的 link 时禁止整表替换；启动自动刷新与手动刷新共用 `refreshJob`，点刷新会取消自动刷新。
  - **勿再犯**：不得用旧 warmup/磁盘快照整表替换「UI 超前」的列表；不得为躲竞态把保护窗拉回更长等待冒充修好。

- **组件/路径**：`scripts/generate-podcast-audio-assets.py` / `podcast_bgm_*.wav`
  - **现象**：BGM 循环段只有约 9–16 秒，听来听去就那一小截。
  - **根因**：生成管线按可循环 groove 短裁（每日 4 小节、话题 8 小节），且旧交叉淡化把开头和自己混合，等于没淡。
  - **最终解法**：BGM 从源曲 8 秒起到渐隐前整段循环回 8 秒；末尾 0.35 秒等功率接到起点。旧播客不用重编码。
  - **勿再犯**：不要再为「对拍」把可用音乐剪成十几秒；接点淡化必须做在文件末尾对开头，不能淡开头自己。

- **组件/路径**：`PodcastPlaybackEngine` / `PodcastAutoContinue`
  - **现象**：自动续播开关开着，一首播完不倒计时、不接下一条。
  - **根因**：播放器 `pauseAtEndOfMediaItems` 在曲尾先把「正在播」写成否；续播判定还要求「刚才在播」，于是倒计时起不来。`STATE_ENDED` 到达时 `isPlaying` 也可能仍为 true。
  - **最终解法**：自然结束（`STATE_ENDED` / `END_OF_MEDIA_ITEM`）不再依赖「刚才还在播」；`onPlayWhenReadyChanged` 在发布状态前捕获并启动续播。
  - **勿再犯**：曲尾拦截自动进下一首后，续播判定不得再要求 transport 仍显示正在播放。

## 组件回归风险

- 资讯列表：`loadFromCacheOnly` 在 prune/空盘时仍可整表清空；与「UI 超前跳过」不是同一条。改快照策略时勿误伤 prune。
- 播客 BGM：循环文件变长后 ExoPlayer `REPEAT_MODE_ALL` 仍整文件循环；时间轴 `% duration` 仍然成立。禁止再给 BGM 文件加 clipping 从 0 播（会把 8 秒片头主题叠进正文）。
- 自动续播：`pauseAtEndOfMediaItems` 必须保留（否则会无倒计时直接进下一首）；修判定，不要关掉曲尾暂停去「顺便连播」。文章页起播若只塞当前一条，队列里没有下一首，开关开着也不会续播。
- 资讯 TAB keepAlive / skip-draw 与本次刷新覆盖修复正交，勿为列表闪卡再卸树。

## 反复修改与试错

- 资讯刷新：用户否决分源流式上屏；改为整表完成后写入 + 禁止旧快照盖新卡。
- 冷启动保护窗 8 秒改 3 秒后刷新竞态更容易撞上；用户要求看效果，未改回 8 秒。
- BGM：先问加长几档，用户改为「整曲从 8 秒起、去掉静音尾巴」；再加长接点淡化到 0.35 秒。

## 最终行为

- 符合资格的系统 TTS 播客：片头仍 8 秒；BGM 独立轨从 8 秒余量循环，接点 0.35 秒交叉。
- 首页手动刷新：立即上屏；不得被随后旧 warmup/自动刷新整表盖掉新 link。
- 未测的升级页人眼、TalkBack、跨版本夹具、30 分钟 BGM 性能等不得标通过。

