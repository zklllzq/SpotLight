## 0. 开发分支（Phase 5 门禁）

- [ ] 0.1 **RED** — 确认当前在 `main` 且无未授权改动
- [ ] 0.2 创建并 checkout `feature/v14801-android-17-targetsdk`
- [ ] 0.3 后续全部 commit 仅在该分支直至 merge

## 1. 版本号更新

- [ ] 1.1 核对当前 versionName `1.4.7.20` / versionCode `14720` / targetSdk `36`
- [ ] 1.2 **RED** — 新增 `V14801VersionPinGuardTest`（断言 1.4.8.01 / 14801 / targetSdk 37）
- [ ] 1.3 写入 `app/build.gradle.kts` + `macrobenchmark/build.gradle.kts`：targetSdk 37、versionName 1.4.8.01、versionCode 14801
- [ ] 1.4 **GREEN** — `V14801VersionPinGuardTest` + 保留 `V14720VersionPinGuardTest` 仍绿
- [ ] 1.5 **BUILD** — `:app:assembleDebug`
- [ ] 1.6 本 task 完成

## 2. Android 17 平台兼容（Manifest / 网络 / 视频 / 大屏）

- [ ] 2.1 **RED** — `Android17PlatformCompatRegressionTest`（Manifest networkSecurityConfig、NPU feature 等源码守卫）
- [ ] 2.2 新建 `res/xml/network_security_config.xml` 并在 Manifest 引用（preemptive）
- [ ] 2.3 Manifest NPU `uses-feature` 等 Android 17 声明
- [ ] 2.4 `ActiveVideoPlayerCoordinator`：后台 pause 内嵌视频，排除播客 FGS / 全屏 VideoPlayerActivity
- [ ] 2.5 **RED** — `Android17LargeScreenRegressionTest`（sw600 / AdaptiveScaffold 守卫，不改 chip 边距）
- [ ] 2.6 **GREEN** — 2.x 单测通过
- [ ] 2.7 **BUILD** — `:app:assembleDebug`
- [ ] 2.8 本 task 完成

## 3. PreVec Alarm 看门狗

- [ ] 3.1 **RED** — `PreVecAlarmWatchdogTest` / `PreVecScheduler` stall 路径单测
- [ ] 3.2 实现 `PreVecAlarmWatchdog`（AlarmManager + OnAlarmListener）
- [ ] 3.3 接入 `PreVecScheduler`；精确闹钟不可用时降级协程
- [ ] 3.4 **GREEN** — 预向量化 runtime 相关单测
- [ ] 3.5 **BUILD** — `:app:assembleDebug`
- [ ] 3.6 本 task 完成

## 4. xHE-AAC 播客编码

- [ ] 4.1 **RED** — 扩展 `AudioEncoderTest`（编码器顺序 + 128kbps）
- [ ] 4.2 `AudioEncoder` 优先 `c2.android.xheaac.encoder` → QTI HW → software AAC
- [ ] 4.3 `PodcastService` 日志记录实际 codec
- [ ] 4.4 **GREEN** — `AudioEncoderTest`
- [ ] 4.5 **BUILD** — `:app:assembleDebug`
- [ ] 4.6 本 task 完成

## 5. Release 签名 v3 + 验收

- [ ] 5.1 **RED** — `VerifyReleaseApkSigningTest` 或 Gradle 任务断言 enableV3Signing
- [ ] 5.2 `signingConfigs.release` 启用 `enableV3Signing`（无 v3.2 PQC）
- [ ] 5.3 **BUILD** — `:app:assembleRelease`
- [ ] 5.4 运行 `apksigner verify --print-certs`，记录 SHA-256 与上一 release 一致
- [ ] 5.5 本 task 完成

## 6. 回归门禁

- [ ] 6.1 跑玻璃五件套 + `UnifiedDialogWidthRegressionTest`（mem-076）
- [ ] 6.2 跑 `Android17*RegressionTest` 全套
- [ ] 6.3 **BUILD** — `:app:testReleaseUnitTest` 相关套件全绿
- [ ] 6.4 本 task 完成

## 7. README 与 UPGRADE 刷新

- [ ] 7.1 UPGRADE 新增 **1.4.8.01** 块：targetSdk 37、兼容项、Alarm、xHE-AAC、v3 签名、MemoryLimiter 压测标准、JobScheduler 遗留
- [ ] 7.2 README 版本与 Android 17 说明对齐
- [ ] 7.3 自检无重复、与实现一致（mem-083）
- [ ] 7.4 本 task 完成

## 8. 真机 manual-qa

- [ ] 8.1 填写 `manual-qa.md`：installDebug（`com.xmankevin.lightspot.debug`）
- [ ] 8.2 MemoryLimiter 压测（design D7 标准，Android 17 真机）
- [ ] 8.3 播客生成 smoke（xHE-AAC 或回退路径）
- [ ] 8.4 覆盖安装 release SHA-256 验收（若本 change 发 release）
- [ ] 8.5 本 task 完成

本 change 跳过视觉 mockup 审阅（无 UI 变更）。
