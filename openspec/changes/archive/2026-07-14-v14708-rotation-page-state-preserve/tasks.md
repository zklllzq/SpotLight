# Tasks — v14708-rotation-page-state-preserve

## 1. 机制 A — RotationPageStatePreserver（RED→GREEN）

- [x] 1.1 **RED** 单测：pageKey 隔离、selectedFilter/Tags/presented 跨「假 remount」保留
- [x] 1.2 **RED** 单测：SettingsSubPageRemountMemory 委托 Preserver 行为不变
- [x] 1.3 **RED** 单测：ArticleHeavyContentGateMemory 委托等价（A1 must-fix）
- [x] 1.4 **GREEN** 实现 `RotationPageStatePreserver.kt` + `rememberRotationPageState`
- [x] 1.5 **GREEN** RemountMemory / HeavyContentGate 改委托
- [x] 1.6 **BUILD** `:app:testReleaseUnitTest` Preserver 相关

## 2. 机制 B — RotationDataBootstrap

- [x] 2.1 **RED** 单测：`collectAsStateWithBootstrap` lastValue 命中
- [x] 2.2 **GREEN** `RotationDataBootstrap.kt` + ReadLater/NotInterested/Topic holders
- [x] 2.3 **GREEN** InferenceTaskDetail historyRecords bootstrap（S2）
- [x] 2.4 **GREEN** MyAiProfile 收编 bootstrap
- [x] 2.5 **BUILD** bootstrap 单测

## 3. 机制 C — shouldResetSelection

- [x] 3.1 **RED** settle gate 单测（settled/未 settled/无效 key）
- [x] 3.2 **GREEN** `UnifiedListAnimations.kt` 纯函数
- [x] 3.3 **BUILD** gate 单测

## 4. 机制 D — 重挂动画抑制

- [x] 4.1 **GREEN** 四 L2 页 + 全 L2 至少 D：presented 子树 `LocalHomeFeedSkipInitialListAnimations`
- [x] 4.2 **GREEN** 去 MyAiProfile 480ms；InferenceTaskDetail 列表抑制
- [x] 4.3 **BUILD** 确认 D 不在 HomeScreen 根 provides（A4）

## 5. 机制 E — scroll hoist

- [x] 5.1 **GREEN** `AdaptivePaneScrollStates` topic/category row saveable
- [x] 5.2 **GREEN** Topic/ReadLater 传入 `UnifiedTopBarFilterTagRow(listState)`
- [x] 5.3 **GREEN** 播客文章统一 `podcast:article_pane`（A3）
- [x] 5.4 **GREEN** 删 Topic/ReadLater 未用 topicRow 死代码
- [x] 5.5 **BUILD**

## 6. 横屏 L2 Push + Portrait Host 动画（S4/S5）

- [x] 6.1 **GREEN** PagerLayers 设置 L2 `PaneNavDirection.Push`
- [x] 6.2 **VERIFY** PortraitForegroundPageCaptureHost active 路径：先核对未提交补丁内容与 design D6/S5 一致，再纳入 commit（防止补丁与最终 design 跑偏）
- [x] 6.3 **QA** 真机：L2 进入 L1 不空、slide 正常

## 7. L2 四页接入 A–E + 其余 L2 至少 D（S1）

- [x] 7.1 TopicClassification 删自写补丁，接 A–E
- [x] 7.2 ReadLater 删自写补丁，接 A–E
- [x] 7.3 NotInterested 接 B+D
- [x] 7.4 MyAiProfile 接 B+D
- [x] 7.5 其余 L2（CloudLlm/Rss/…）至少 D
- [x] 7.6 **BUILD** assembleDebug

## 8. L3/L4 接线

- [x] 8.1 InferenceTaskDetail presented + bootstrap + D
- [x] 8.2 设置 Tab 文章 scroll 保持；播客 namespace 见 5.3
- [x] 8.3 **BUILD**

## 9. 回归单测

- [x] 9.1 铁律四件套 + UnifiedDialogWidth
- [x] 9.2 **BUILD** 全绿

## 10. 版本号更新

- [x] 10.1 versionCode **14708** / versionName **1.4.7.08**
- [x] 10.2 **BUILD** release 产物版本一致

## 11. README 与 UPGRADE 刷新（mem-083）

- [x] 11.1 UPGRADE §1.4.7.08 全会话摘要（五机制+横屏 L2+Host+验收）
- [x] 11.2 README 当前版本指向 §1.4.7.08
- [x] 11.3 本 task 完成

## 12. manual-qa + installRelease

- [x] 12.1 填写 `manual-qa.md`
- [x] 12.2 `./gradlew :app:installRelease` + 真机旋转验收（L2 四页/L3/资讯播客回归）
- [x] 12.3 本 task 完成

本 change 跳过视觉 mockup 审阅（`visual-preview-enabled: false`）。

**注**：不修改 `OrientationTransition.beginFreeze` 时长（STOP_2 A2 用户决策）。
