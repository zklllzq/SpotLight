## 1. Formatter 规则 v2

- [x] 1.1 **RED** 对照表未绿：东亚省略号 `⋯`、英文 `…`、`iPhone 15`、`Switch2`/`PS5`/`CO2`、`$99`、`20%`、`2020-2025`、东亚 Body 末尾 `。`
- [x] 1.2 **GREEN** `isEastAsian`、单位/货币/化学/专有、单词↔数字；`FORMATTER_VERSION=2`；只改 Formatter，调用方仍走 Gateway（mem-058）
- [x] 1.3 **BUILD** `DisplayCopyFormatterTest` / `DisplayCopyGatewayTest` / `DisplayCopySpanCoalescerTest` / `DisplayCopyFormatterPerformanceTest`
- [x] 1.4 本 task 完成

## 2. Feed 展示副本与两档清理

- [x] 2.1 **RED** 无 Store 或业务 `getAll`；prune / 清资讯缓存未同时删文章+Feed 副本
- [x] 2.2 **GREEN** `FeedDisplayCopySidecarStore`（标题/摘要/日期/速览 + 原文译文）；`deleteForLinks`；列表移除两档都删；单篇重载只删文章副本（勿塞进 `deleteArticleBlockCaches`）
- [x] 2.3 **GREEN** 清资讯缓存扩删副本，确认文案与倒计时不改（mem-126）；不碰 Coil（mem-154）
- [x] 2.4 **BUILD** sidecar 单测 + 清理守卫
- [x] 2.5 本 task 完成

## 3. 废除预热与先原文

- [x] 3.1 **RED** `FeedDisplayCopyViewportGuardTest` 仍锁旧预热/降级
- [x] 3.2 **GREEN** 删除视口预热与 `scrollDegraded` 决定标题预计算；全部 `FeedCard` 只读按 link 副本（首页/稍后读/主题/不感兴趣/搜索/面板）
- [x] 3.3 **BUILD** 守卫改锁「不再预热 / 不再先原文」
- [x] 3.4 本 task 完成

## 4. 刚刷到 / 冷启动 / 译文 / 写失败

- [x] 4.1 **RED** 新条目先入可见列表再算；冷启动主线程排队读完全库；切原文重写未变侧
- [x] 4.2 **GREEN** 写入管线算一次+落盘一次后再进列表；列表线程不算不写
- [x] 4.3 **GREEN** 冷启动只读命中项、先首屏并行、其余按序后台；不挡 `refreshFeeds`（mem-007/090）；不污染 sections（mem-011）
- [x] 4.4 **GREEN** 切原文只换字段；写失败同份可再写一次，下次打开当未命中
- [x] 4.5 **BUILD** 窗口单测
- [x] 4.6 本 task 完成

## 5. 升级窗与进度弹窗壳

- [x] 5.1 **RED** 升级无 DCS 刷新；进度窗未调用 `UnifiedDialog(`；可见不足 1000ms
- [x] 5.2 **GREEN** 覆盖安装按 raw link 写完文章+Feed 副本再进首页；幂等键；最少 1s；新安装不扫
- [x] 5.3 **GREEN** 进度窗收口统一弹窗壳+DisplayText；宽度 24/280–560；进场合成正确（mem-077/085/148）；禁止关模糊换绿（mem-076）
- [x] 5.4 **BUILD** `UnifiedDialogWidthRegressionTest` + 进度窗守卫
- [x] 5.5 本 task 完成

## 6. 固定字面量扫全

- [x] 6.1 **RED** 三层 UI 仍有与规则不一致的字面量
- [x] 6.2 **GREEN** 扫 `ui/unified` + `ui/business` + `ui/screens`，不一致的源码写死；`precomputed=true`；动态串仍走 Gateway
- [x] 6.3 **BUILD** 抽检守卫
- [x] 6.4 本 task 完成

## 7. 版本号更新

- [x] 7.1 核对当前 1.4.8.04 / 14804
- [x] 7.2 写入 1.4.8.05 / 14805（只改授权字段）
- [x] 7.3 **BUILD** 产物版本一致
- [x] 7.4 本 task 完成

## 8. README 与 UPGRADE 刷新

- [x] 8.1 UPGRADE 新开 1.4.8.05 块：规则、Feed 副本、固定文案、清理联动、升级窗（mem-083）
- [x] 8.2 README 对齐本 change
- [x] 8.3 自检无重复、与实现一致
- [x] 8.4 本 task 完成

## 9. 视觉定稿

- [x] 9.1 本 change 跳过视觉效果图审阅（只要文字方案）
