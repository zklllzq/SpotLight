# Tasks — v14904-feed-card-soft-motion

> 默认 `type: behavior`（RED→GREEN→BUILD）；`verify-build` 走 Verify→BUILD。触 mem-076/004/011/090/227/231/083/042 的步骤须在完成标准里自检。禁止关玻璃/关回弹、禁止改 chip 边距、禁止页面直读总容器、禁止涨 HomeScreen、禁止另做飞入卡。
>
> 版本号与 README/UPGRADE **最后**做（动效单测绿之后）。本 change 跳过视觉 mockup 审阅（用户已选不要出图）。

## 1. 柔和档时长与错开 · type: behavior

- [x] 1.1 **RED** `HomeFeedListItemAnimationsTest.listTransform_stayDoesNotDelayLikeStaggerEnter` 仍断言淡入 250 / 淡出 100。**GREEN**：入场 450ms 淡入+短位移、退场 300ms 淡出；留下项仍 MediumBouncy。**BUILD**：该测试类通过。MUST NOT 改 `ListItemPlacementAnimationSpec` 320ms
- [x] 1.2 **RED** `staggerDelay_stepsThenCaps` 仍是 40ms / 封顶 240ms，且按整列下标。**GREEN**：只按本批新 key 序 45ms 一步，最多 8 张（第 8 张延迟 315ms）；第 9 张及之后延迟同第 8 张。留下的 key 延迟 0。**BUILD** 通过
- [x] 1.3 **RED** 离开项没有缩到 0.94。**GREEN**：`newsFeedAnimateItemModifier` 对离开项缩到 0.94，与淡出同一条修饰符，源码无 SoftEnterCard / 第二套飞入卡。**BUILD** 通过

## 2. 打断、冷启动、搜索瞬间到位 · type: behavior

- [x] 2.1 **RED** hold 期 `homeFeedHeldMotionKeys` 丢弃 incoming，连续改字会播完旧批。**GREEN**：新一批 enter/leave/stay 立刻替换 hold。单测：hold 中再来一套不同 key，scene 跟最新套。**BUILD** 通过
- [x] 2.2 **RED** 若有人把 `previous == null` 当成全表 enter。**GREEN**：`firstComposition_doesNotTreatAllKeysAsEnter` 与 `homeFeedShouldFreezeMotionToIdle(appearAnimationsReady=false, searchMode=false)` 仍成立；解冻不得对当前已可见 key 补播入场。**BUILD** 通过
- [x] 2.3 **Verify** `HomeSearchListScenePolicyTest`：已滚动进搜索仍 instant snap。**GREEN**：禁止调用 380ms 回顶。`UnifiedBackToTopScroll` 时长仍 380。**BUILD** 通过

## 3. 两页接线 · type: behavior

- [x] 3.1 **RED** `AiSearchResultScreen` 无 `newsFeedAnimateItemModifier`。**GREEN**：全量结果列表项挂上同一修饰符；改查询走最新 key。源码守卫或单测绿。**BUILD** 通过。Screen 不直读 AppContainer（mem-231）
- [x] 3.2 **RED** `TopicHeapArticlesScreen` 无该修饰符。**GREEN**：查看更多 L2 列表项挂上同一档。禁止为回顶顿挫关 far preJump 或加近顶 Lite 预组。**BUILD** 通过
- [x] 3.3 **Verify** `HomeScreen.kt` 行数 ≤ 1071（FileSizeBudget）。本 change 不往该文件加接线

## 4. 禁降视觉与回归 · type: verify-build

- [x] 4.1 跑通禁降视觉四件套：`AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest`。失败不得靠关玻璃/关回弹/改边距做绿（mem-076/004）
- [x] 4.2 跑通 `HomeScreenSubscriptionGuardTest`、`SettingsScreenNoAppContainerGuardTest`、`UnifiedDialogWidthRegressionTest`、`SettingsCardRowConventionTest`（本 change 不得误改）
- [x] 4.3 跑通 `HomeFeedListMotionPolicyTest`、`HomeFeedListItemAnimationsTest`、`HomeSearchListScenePolicyTest`、`SummaryCollapsePlacementPolicyTest`（收起窗不 replay 位移仍成立）

## 5. 版本号更新 · type: verify-build

- [x] 5.1 **Verify** 现状 `versionName=1.4.9.03` / `versionCode=14903`。写入 `1.4.9.04` / `14904`（仅授权字段）。**BUILD**：`app/build.gradle.kts` 与 `ToolchainPinGuardTest` 钉 14904
- [x] 5.2 追加 `LightSpotV14904Migration.declaration()` 且登记 `home_feed_date_filter_v14904`（`selected_source_filter` 增加日期键）。**RED**：缺声明或误写无存储变化。**GREEN**：14903→14904 保留来源、缺日期当空集、不整表刷库。Manifest / Factory 接入。**BUILD** 通过

## 6. README 与 UPGRADE 刷新 · type: verify-build

- [x] 6.1 UPGRADE 新开 1.4.9.04 块：柔和进出、错开最多 8、同一列、已滚动瞬间到位、全量结果与查看更多、五张列表接线、有存储变化与覆盖安装语义。禁止一句「优化动画」（mem-083）
- [x] 6.2 README 同步 1.4.9.04。自检无重复、与实现一致
- [x] 6.3 本 task 完成：两文件均出现 1.4.9.04 且主题写全

## 7. 验收底稿 · type: verify-build

- [x] 7.1 写 `manual-qa.md`：冷启动第一次无入场、普通↔AI 柔和、顶上进搜索挪位、滚过进搜索瞬间到位、连续改字打断、超过 8 张后段一起到、搜空时卡退场后走现有空页、遮罩揭开且编号没变不补播入场、全量结果进出、查看更多进出（回顶顿挫不记缺陷）、按压回弹与玻璃仍在。表含场景/步骤/期望/证据/状态
