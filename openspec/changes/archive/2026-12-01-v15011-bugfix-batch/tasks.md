# Tasks — v15011-bugfix-batch

## 1. 版本与文档 · type: verify-build

### Task: 版本号更新 · type: verify-build
- [x] Verify：当前 `app/build.gradle.kts` 为 1.5.0.10 / 15010
- [x] 写入 versionName `1.5.0.11`、versionCode `15011`
- [x] BUILD：assemble 产物或 dumpsys 与目标一致
- [x] 本 task 完成

### Task: README 与 UPGRADE 刷新 · type: verify-build
- [x] UPGRADE：新增 `1.5.0.11` 块，写清本版八项主题（去冗）
- [x] README：与本 change 能力对齐
- [x] 自检：无重复、与实现一致
- [x] 本 task 完成

## 2. 分流 claim / 普通列表跟随 · type: behavior

### Task: 取消未成功分流 unclaim · type: behavior
- [x] RED：单测证明 cancel 后同 key 仍 Hold already-enqueued；或 claim 入队即写 DS 的现状可证伪
- [x] GREEN：入队 claim **只写内存**；`setLastTriagedCandidateKey` 仅成功落盘后；`unclaimIncomplete` + 取消路径调用；成功落盘后取消不清 durable（design A 修订）
- [x] BUILD：`InboxTriageCoordinatorTest` / `HomeForegroundPipelineTest` 绿；守卫锁 claim 入队不写 DS
- [x] 本 task 完成

### Task: 普通列表刷新跟随分流 · type: behavior
- [x] RED：守卫/测证明 `schedulePullTriageFollowAfterRefresh` 仍因 listMode!=AI 早退
- [x] GREEN：去掉 listMode 门闩；capability+pending 即 notify；不重排 heap（mem-276）
- [x] BUILD：`HomePullTriageFollowReleaseTest` / `HomeAiHeapUiGuardTest` / `HomeForegroundPipelineTest` 绿
- [x] 本 task 完成

## 3. 文章验证与 client-render · type: behavior

### Task: WAF expire / 非 HTML Policy · type: behavior
- [x] RED：可见 recreate 无条件 expire 或 PDF keepVisible 空转可复现于测
- [x] GREEN：Policy 分支 expire；非 HTML 退出空转；Host 仍禁 movableContentOf
- [x] BUILD：`ArticleWafHumanCaptchaUnlockGuardTest` / `ArticleWafUnlockPolicyPollTest` 绿
- [x] 本 task 完成

### Task: client-render 失败壳质量门 · type: behavior
- [x] RED：诊断壳可被标 ready/persist 的失败断言
- [x] GREEN：poll 核拒绝诊断壳；失败走 FailureCache；Engine 不成功落盘
- [x] BUILD：`ClientRenderBrowserChannelGuardTest` / Policy 测绿
- [x] 本 task 完成

## 4. 端侧解析恢复 · type: behavior

### Task: 结构化解析失败 forceUnload · type: behavior
- [x] RED：residency ON + no_json_object 时 shouldForceUnload 为 false（或路径不传 force）
- [x] GREEN：Policy + 重试入口；空壳一次重生仍不 unload
- [x] BUILD：`ResidencyRetryUnloadPolicyTest` 绿
- [x] 本 task 完成

## 5. 能力可用性与模型文案 · type: behavior

### Task: CapabilityAvailabilityPolicy + 进程订阅 · type: behavior
- [x] RED：无进程写入者 / 矩阵未覆盖的失败断言
- [x] GREEN：矩阵见 design B；from-has-to-empty；mem-143 无首帧闪关
- [x] BUILD：Policy 单测 + 装配守卫绿
- [x] 本 task 完成

### Task: ModelSlot 未部署与 Zip 导入文案 · type: behavior
- [x] RED：旧文案仍存在的守卫失败（或 Verify 指出旧串）
- [x] GREEN：DisplayText 定稿文案；CLI 表面同步；命令 id 不变
- [x] BUILD：`CliAdapterSourceGuardTest` 绿
- [x] 本 task 完成

## 6. 摘要 waiting 态 · type: behavior

### Task: Summary waiting vs generating · type: behavior
- [x] RED：queued 仍显示「生成中」或 Progress 环
- [x] GREEN：waiting 文案+HourglassTop+`rememberPullRefreshSpinDegrees`；generating 另态
- [x] BUILD：`SummaryCoordinatorGuardTest` / `UnifiedIconCallGuardTest` 绿
- [x] 本 task 完成

## 7. 验收 · type: verify-build

### Task: 双构建清零与 manual-qa · type: verify-build
- [x] Verify：`manual-qa.md` 场景表已写（八项 + 版本）
- [x] BUILD：assembleDebug + assembleRelease 错误与警告均为 0
- [x] installDebug 已装上（真机 manual-qa 勾选仍待用户）
- [x] 本 task 完成（用户 2026-12-01 确认 manual-qa 10 项全部通过）
