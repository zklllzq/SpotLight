# STOP_4 — 统一方案审计

## 阶段状态

- change：`v14807-data-upgrade-podcast-experience`
- phase：4
- status：hard_stop
- branch：`main`
- baseline commit：`6f1c7390`
- completed_at：`2026-09-01T12:56:49+08:00`

## 结论

**VERDICT：可实施（DONE_WITH_CONCERNS）**

产品、设计、工程、根因、代码健康和项目记忆审计已完成。阻断缺口均已写回 proposal/design/specs/tasks/manual-qa；无未回答决定。唯一保留风险为用户明确接受：播放 Service 被系统重建后，BGM 从当前类型资源的0位置重新开始，不恢复回收前相位。

## 规格真改动

- 总计44项：42项ADDED、2项MODIFIED。
- 新能力：版本感知迁移、品牌冷启动壳、播客播放状态、播客动态BGM。
- 修改能力：播客音频编码、配置导入导出、DCS升级策略。
- `openspec validate --strict --json "v14807-data-upgrade-podcast-experience"`：passed，0 issues。

## 主要审计加固

### 迁移与启动

- 进程级single-flight + runId writer lease；停滞必须确认旧writer安全停止后才自动重试一次。
- 双代迁移状态快照、checksum、manifest/step schema版本和损坏恢复。
- `CLEANUP_PREPARED → ITEM_DONE → VALIDATED → TERMINAL_COMMITTED`，终态提交后才回收隔离区。
- RECOVERABLE / PERMANENT / STALL / INSUFFICIENT_SPACE 四类失败。
- 完整历史storage catalog黄金夹具和各清理kill-point恢复。
- Application、AppContainer、MainActivity、生命周期、Scheduler/Worker和Service统一受StartupGate约束。
- BootstrapStores / MigrationDependencies / DeferredRuntime显式接口与StartupReadyToken。

### 播客播放

- Service内PlaybackStateStore唯一写，UI/Controller只读；400ms progress不通过MediaSession广播整份状态。
- Service单消费者command actor串行处理字幕seek、手动/自动切歌和系统媒体控制；迟到transition回调拒绝。
- MainActivity、Pager、非当前Tab、列表容器和非当前卡片不随高频position重组。
- 独立PodcastPlaybackPositionStore，每15秒checkpoint；记忆关闭时任何路径都不写。

### 动态音频

- `scriptOrigin` 与 `synthesisOrigin` 分离；仅14807+本机Android系统TTS且正文起点有效时启用BGM。
- BGM使用墙钟1x；只在seek/切歌/片头边界重定位。
- slider preview使用owner token/revision，旋转/离页/导入/Service重连拒绝旧预览。
- 不加运行时limiter/ducking；人声100%，用BGM资产headroom和30%离线合成峰值门禁。
- 严格预算：列表卡顿率≤基线+1个百分点、CPU≤+3个百分点、PSS≤+16MB、30分钟underrun=0。
- 结构化有界诊断，禁止记录正文、字幕、标题原文、配置值或音频内容。

### 设计与无障碍

- 普通启动：主题背景+固定品牌图标，无文字、百分比、Spinner或二次Logo入场。
- 升级/失败：无卡片全屏Column；品牌在上，阶段/数量/横向确定型进度在中下，失败操作在底部。
- TalkBack只自动播报阶段；聚焦进度条时可读当前百分比。
- 200%字体、48dp触控区、横竖屏、迁移中切主题和减少动态效果均纳入验收。
- 用户正式豁免效果图；用现有品牌资源、文字规格和真机逐帧录像/截图验收。

## 代码健康基线

- `:app:compileDebugKotlin`：passed。
- `:app:testReleaseUnitTest`：2999项中3项改前已红；已纳入修订过时守卫任务。
- `:app:lintDebug`：18 errors、78 warnings、6 hints；已选择本版本全部清零，不使用baseline/全局禁用。
- 综合分：6.1/10，代码健康清债已作为实现前置任务。

## Memory 合规

PASS：mem-010、035、042、058、076、083、090、091、107、151、182、188、189、211、212、214。

## 视觉预览

- enabled：false
- required：false
- waiver：普通冷启动仅复用现有品牌视觉，按文字规格和真机逐帧验收。
- approved files：无（已正式豁免，不构成缺口）。

## 待决定

无。

## 过关选项

- `prep-apply`：可以，准备开始写代码。
- `revise-audit`：审计结论要改。
- `revise-tasks-only`：只改待办清单。
- `abort`：先停，这次不做了。
