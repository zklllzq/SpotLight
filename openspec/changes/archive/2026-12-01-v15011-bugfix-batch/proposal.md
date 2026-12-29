## Why

真机调试包上，刷新后 AI 分流取消再刷不触发、普通列表无跟随胶囊、源站验证 PDF 空转、客户端渲染失败页被当正文、端侧 JSON 解析重试无效、Key/模型清空后能力开关不关、模型未部署文案不清、摘要排队仍显示「生成中」。需要按既有 Policy/Coordinator 所有者系统性收口，并升到 1.5.0.11。

## What Changes

- 分流：用户取消未成功收尾的入队须 unclaim；能力开启时普通列表刷新也 notify 并武装胶囊（不重排主题组）。
- 源站验证：保留可见弹窗新建 WebView；expire cookie 与非 HTML 收口进 Policy；禁止挪 1dp WebView 进弹窗。
- 客户端渲染：失败/诊断壳不得落盘为正文；走失败缓存。
- 端侧：结构化解析失败（非「空壳一次重生」）须 forceUnload 后再试。
- 能力可用性：云端 Key / 槽位「从有变无」时按矩阵写 DISABLED（进程级订阅；遵守开关首帧 hydration）。
- 设置文案：未部署说明与「导入模型 Zip 压缩包」按钮；CLI 表面同步。
- 摘要卡：排队显示「等待前序任务」+ 统一沙漏旋转；生成中另态。
- 版本：`1.5.0.11` / `15011`；README + UPGRADE 刷新。
- 不改：5031d541 主线程优化路径、液态玻璃/HDR 采样、chip 边距、Router 门面边界。

## Capabilities

### New Capabilities

- `ai-capability-availability`: 云端 Key 与端侧槽位有效性变化时，能力 ModelChoice 自动 DISABLED 的规则与进程级写入。
- `summary-card-generation-states`: 摘要卡排队 waiting 与 generating 的文案与图标态。

### Modified Capabilities

- `home-ai-feed-topic-clusters`: 取消未成功分流须释放候选 claim，以便同 key 可再自动分流。
- `feed-refresh-visibility`: 能力开启时普通列表刷新也触发分流跟随与胶囊，且不得因 listMode 早退。
- `article-content-rendering`: 可见人机验证 expire/非 HTML 收口；浏览器渲染结果质量门拒绝诊断壳落盘。
- `on-device-mnn-inference`: 结构化解析失败计入须 forceUnload 的重试恢复；未部署/导入 Zip 文案。
- `favorite-summary-quality`: 澄清空壳一次重生仍不 unload；`no_json_object` 等解析失败走 forceUnload（与空壳区分）。
- `app-cli-command-catalog` / `app-cli-product-sync`: 导入按钮表面文案对齐（命令编号不变）。

## Impact

- 分流：`InboxTriageCoordinator`、`HomeFeedRefresh`、`HomeForegroundPipeline`、相关守卫/单测。
- 文章：`ArticleWafUnlockPolicy` / Coordinator / WebView、`ClientRenderedShellPolicy`、Engine persist 门。
- 端侧：`ResidencyRetryUnloadPolicy`、Router generate / Runner 重试。
- 设置：`CapabilityAvailabilityPolicy` + graph 进程订阅、`ModelSlotCard`、DisplayText、CLI。
- 摘要：`SummaryCoordinator`、`SummaryCard`、`AppIconStore`、`rememberPullRefreshSpinDegrees`。
- 版本与文档：`app/build.gradle.kts`、`README.md`、`UPGRADE.md`。

## 项目记忆合规

- mem-076 / mem-141：本 change 不得为 unload/ANR 降玻璃或拆形变。
- mem-143：#6 只在「从有变无」写 DISABLED，不得默认先关或制造首帧闪关。
- mem-276：#4 只跟随分流，不得切模式重排主题组。
- mem-318：不得因本批改动挡住满 30 分钟自动刷新。
- mem-273：验证 tip 仍以全文收口，不另开 tip API。
- mem-140：驻留仍为 CPU-only 口径；forceUnload 不扩大 OpenCL 常驻。
- mem-042：禁止擅自回滚；向前修。
- mem-188：实现阶段每条用户指令续读 G-MEM。
