# STOP_6 — 交付验收

## 阶段状态

- change：`v14807-data-upgrade-podcast-experience`
- phase：6
- last_hard_stop：STOP_6（本关 Ask 未过）
- `stop6-gate` 上次取值：`user-verified-ok`（用户口头确认真机没问题；清单未测行仍不勾通过）
- status：in_progress
- git_committed：false
- 本轮更新：`2026-09-02T16:30:00+08:00`

## 进验收前扫描

全文：`summaries/PRE_QA.md`。用户选择先扫再验收。

## 全量测试

- 曾跑：`./gradlew :app:testReleaseUnitTest --offline` → `BUILD SUCCESSFUL`；未跑 androidTest / connectedAndroidTest（mem-153）
- 本轮缺陷修复后另跑：`PodcastAudioAssetsTest`、`FeedRefreshUnchangedTest`、`PodcastIntroBedTest`、`PodcastAutoContinueTest`、`PodcastPlaybackProgressSsoTGuardTest` → 绿
- **未**在本轮重跑全量 `testReleaseUnitTest`

## 上次过关后已修的缺陷

### 资讯刷新：新卡上屏后又消失

- 根因：3 秒保护窗后自动刷新与手动刷新抢写；旧 warmup 快照整表盖内存列表（mem-090 同类）。
- 代码：`uiIsAheadOfFeedSnapshot` 禁止旧快照盖新 link；自动刷新与手动刷新共用 `refreshJob`。
- 用户否决分源流式上屏。
- Debug 日志（`~/Desktop/adb-logs/debug-feed-cards-fix-verify-20260902.log`）未抓到刷新正文；列表 `total=332` 未变。用户说「先这样吧」。
- `manual-qa.md` **不得**把该现象勾成通过（mem-187）。

### 播客 BGM 循环太短

- 资产：从 8 秒起到渐隐前整段循环回 8 秒；接点 0.35 秒等功率交叉。片头仍 8 秒。旧播客不用重编码。
- 装包（mem-043）：
  - Debug `com.xmankevin.lightspot.debug` / `1.4.8.07-debug` / `lastUpdateTime=2026-09-02 16:14:40`
  - Release `com.xmankevin.lightspot` / `1.4.8.07` / `lastUpdateTime=2026-09-02 16:15:40`
- 用户听后说「可以了」。
- `原创音频长循环` 行要求扬声器/耳机/三类分项，**仍不勾 PASS**。

### 自动续播开关开着不续播（本轮已改代码，人眼未勾）

- 根因：曲尾 `pauseAtEndOfMediaItems` 先把「正在播」写成否；倒计时判定还要求刚才在播，或 `STATE_ENDED` 时仍显示在播。
- 代码：`isNaturalPlaybackEnd` 认自然结束；`onPlayWhenReadyChanged` 启动续播。
- `manual-qa.md` 自动续播行 **仍不勾 PASS**。
- 本轮装包（mem-043）：
  - Debug `com.xmankevin.lightspot.debug` / `1.4.8.07-debug` / `lastUpdateTime=2026-09-02 16:28:48`
  - Release `com.xmankevin.lightspot` / `1.4.8.07` / `lastUpdateTime=2026-09-02 16:30:23`

### 其它本会话改动（非本关清单项）

- RSS 条件 GET / 没变的源不进展示文案流水线。
- 冷启动列表保护窗 8 秒改 3 秒（用户要求看效果，未改回）。

## 真机 / 手工清单

- `manual-qa.md`：**全部仍 PENDING**。不得用口头「可以了」勾未测行。
- 升级页：历史日志 Succeeded ≠ 人眼看过。
- 播客进度/字幕/切歌/BGM 音量/时间轴/倍速/后台/Service 重建：本轮未按表逐项点。
- 普通冷启动逐帧、TalkBack、200% 字体、跨版本夹具：未测。

## 门禁三项

| 项 | 状态 |
|---|---|
| 真机/等价交付验证 | 未完成（清单未勾；BGM 循环仅口头可以） |
| 无 BUG | 资讯新卡消失：已改代码，人眼/日志未钉死；自动续播：已改代码，等人眼播完听倒计时；其余清单未测 |
| 无新增修改需求 | 本轮用户说「可以了，走下一步」——指验收流程，不是授权归档 |

**不可归档。** 助手不能宣布可收尾。仅用户在 Ask 轮选「我已经在真机上看过了，没问题」才进收尾。

## 实现回顾

- 已定稿补：资讯新卡被旧快照盖掉、BGM 整段余量循环 + 0.35 秒接点、自动续播曲尾判定。
- `memory-candidates.md` 已 append 上述两条。
- `spec-drift-notes.md` 已记 BGM 不再短裁 groove。

## Memory（本关）

- mem-187：未测行不勾 PASS
- mem-153：未跑 androidTest
- mem-043：Debug/Release 包名与 lastUpdateTime 已记录
- mem-042：未 git restore / 未对照 HEAD
- mem-076：未为卡顿拆玻璃/形变
- mem-090：刷新覆盖与「第二次冷启动才看见新资讯」同类，已按 UI 超前跳过处理
- mem-180：尚未进收尾，未写 session-memory-digest
- mem-011 / mem-154：本轮未改 sections 缓存 / Coil prune
- mem-189：本轮未改列表滚动入口
- mem-115：本轮不做 HDR 验收冒充通过

## 待决策（Ask 轮用表中 id，本总结轮不弹窗）

| id | 人话 |
|---|---|
| `stop6-gate` | 过关：你亲自在真机上按清单看过、认为可以归档了吗？只有选「已经看过、没问题」才会收尾。 |
