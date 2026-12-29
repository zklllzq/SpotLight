# Tasks: v14802-unified-list-scroll-arch

## 1. 版本号更新

- [x] 1.1 核对当前 `versionName`/`versionCode`（应为 1.4.8.01 / 14801）
- [x] 1.2 写入目标 **1.4.8.02** / **14802**（仅授权字段；不改 targetSdk）
- [x] 1.3 新增 `V14802VersionPinGuardTest`（保留既有历史 pin tests）
- [x] 1.4 **RED** → **GREEN** → **BUILD**：产物版本与目标一致
- [x] 1.5 本 task 完成

## 2. 守卫 RED（统一滚动契约）

- [x] 2.1 新增/扩展源码守卫：`ProvideUnifiedListScroll`（或最终名）存在于 `ui/unified/`
- [x] 2.2 守卫：`SettingsScreen` 主列表不得裸 Lazy 无统一入口/FastScrolling
- [x] 2.3 守卫：统一入口及资讯/播客薄封装禁止列表滚动路径调用 `setUiPerformanceProtected`
- [x] 2.4 守卫：方案 B 不强制建卡池；方案 C 设置主列表走池路径（或等价策略断言）
- [x] 2.5 确认既有 `HomeSnapshotDrawModeTest` / `PodcastScreenPerfHelpersTest` / `ListUnderOverlayHoldTest` / `HomeTabLayerCompositionTest` 仍覆盖收编 WIP
- [x] 2.6 **RED**（先红）→ 本 task 完成

## 3. 统一入口 GREEN

- [x] 3.1 实现 `ProvideUnifiedListScroll`（FastScrolling + 可选卡池门控）
- [x] 3.2 资讯 `NewsFeedListScroll` 薄封装委托统一入口（保留 BackToTop Lite 参数）
- [x] 3.3 播客 `PodcastListScroll` 薄封装委托统一入口
- [x] 3.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 4. 设置列表对齐

- [x] 4.1 `SettingsScreen` 主 LazyColumn 外包统一入口 + 方案 C 卡池
- [x] 4.2 `SettingsSubpageLazyScaffold` 换统一入口
- [x] 4.3 `SettingsSubpageScaffold` 非 Lazy 滚动桥（失败降级 idle；禁假 FastScrolling）
- [x] 4.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 5. Tab 壳 toolbarVisible 收敛

- [x] 5.1 全仓确认 `toolbarVisibleState` / `toolbarVisible` 无有效订阅方（STOP_2 must-fix）
- [x] 5.2 删除无效写读与无用参数传递；保留 `portraitBottomTabScrollVisible`
- [x] 5.3 自检：未改底栏 haze 架构（mem-067）
- [x] 5.4 **RED** → **GREEN** → **BUILD** → 本 task 完成

## 6. WIP 收编确认

- [x] 6.1 DirectDraw 正常滚动路径与守卫在本 change diff 内
- [x] 6.2 播客卡池 / 恒 snap animateItem 在本 change diff 内
- [x] 6.3 离屏 Home `composeHomeTabLayer` 在本 change diff 内
- [x] 6.4 **BUILD** → 本 task 完成

## 7. 记忆与禁区自检

- [x] 7.1 自检未引入去 Haze / tint-only / 拆按压形变（mem-076）
- [x] 7.2 自检未旁路玻璃采样 Policy / 双采（mem-099/100）
- [x] 7.3 自检未改冷启 feed defer / refresh 契约（mem-007）
- [x] 7.4 自检未改 Dialog 滚动/按压解耦路径（mem-078）
- [x] 7.5 跑 ANR 四件套 + `UnifiedDialogWidthRegressionTest`
- [x] 7.6 **RED** → **GREEN** → 本 task 完成

## 8. README 与 UPGRADE 刷新

- [x] 8.1 UPGRADE：新增 **1.4.8.02** 块（对齐列表会话 + 设置补齐 + WIP；写明 2B 地板、不承诺零顿感）
- [x] 8.2 README：与本 change 对齐
- [x] 8.3 自检：无重复、与实现一致
- [x] 8.4 本 task 完成

## 9. Debug 安装与人工 QA

- [x] 9.1 `assembleDebug` / `installDebug` → 包名 `com.xmankevin.lightspot.debug`
- [x] 9.2 按 `manual-qa.md` 勾验（资讯/播客/设置主列表/四非 Lazy 子页/冷启/顶栏玻璃跟手/底栏）— STOP_5 `qa-pass-tested-paths`；缺口见 manual-qa
- [x] 9.3 报告 `lastUpdateTime` / `versionName`
- [x] 9.4 本 task 完成

## 视觉定稿

本 change **已确认跳过**视觉 mockup 审阅（STOP_3 `visual-review-no`）。
