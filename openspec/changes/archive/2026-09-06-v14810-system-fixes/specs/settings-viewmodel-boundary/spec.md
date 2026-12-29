## ADDED Requirements

### Requirement: 清偿 Screen 直读 AppContainer 既有违规

全部 Screen（含首页、文章页及列表页）SHALL 只订阅本页 ViewModel 获取页面数据；既有直读 `AppContainer` 的违规点 SHALL 在本 change 内逐页收口清偿，守卫测试违规清单 SHALL 清空；进程门控三豁免（性能保护窗、回到前台、embedding 加载触发）保持不变。

#### Scenario: 首页数据全部经 ViewModel

- **WHEN** 首页需要稍后读/分流等页面数据
- **THEN** 数据来自 `HomeViewModel` 切片，Screen 代码无任何 `AppContainer` 数据直读

#### Scenario: 文章页数据全部经 ViewModel

- **WHEN** 文章页需要仓库/缓存/主题分类等数据
- **THEN** 数据来自本页 ViewModel（或共享 VM 的切片），Screen 代码无任何 `AppContainer` 数据直读

#### Scenario: 守卫测试违规清单为空

- **WHEN** 运行 `HomeScreenSubscriptionGuardTest` 与 `SettingsScreenNoAppContainerGuardTest`
- **THEN** 两测试通过且既有违规豁免清单为空
