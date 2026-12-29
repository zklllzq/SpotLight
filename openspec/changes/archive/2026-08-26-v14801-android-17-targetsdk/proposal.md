## Why

LightSpot 当前 `targetSdk = 36`，需在 **1.4.8.01** 升至 **Android 17（targetSdk 37）** 以满足商店与系统行为变更，并接入计划内的平台能力（Alarm 看门狗、xHE-AAC、古典 v3 签名、Manifest/网络兼容）。侧载 release 用户须能**同 keystore 覆盖安装**且核心功能无回归。

## What Changes

- **版本 / targetSdk**：`1.4.8.01` / `14801`；`app` + `macrobenchmark` `targetSdk = 37`；新增 `V14801VersionPinGuardTest`，**保留** `V14720VersionPinGuardTest`
- **Manifest / 平台兼容**：NPU `uses-feature`；**preemptive** `network_security_config`（ECH/CT 按域兜底）；大屏 sw600 已有路径回归；后台内嵌视频 pause（不干扰播客 FGS）
- **预向量化**：`PreVecScheduler` 接入 `AlarmManager` `OnAlarmListener` 看门狗（替代纯协程长 delay stall 恢复）
- **播客编码**：`AudioEncoder` 优先 `c2.android.xheaac.encoder`，**128 kbps 固定**，失败回退 QTI HW → software AAC
- **Release 签名**：`enableV3Signing = true`（古典 v3）；**不做** v3.2 后量子；发版 `apksigner verify --print-certs` SHA-256 须与上一 release 一致
- **lock-free MessageQueue**：随 target 37 系统侧生效，无业务代码
- **PRD 遗留（STOP_2）**：**首版不接** `JobScheduler` / `ArticleAutoCacheJobService`；`Desktop recreateOnConfigChanges` 真机后再定
- **开发流程**：Phase 5 前 checkout `feature/v14801-android-17-targetsdk`，不在 `main` 开发

## Capabilities

### New Capabilities

- `android-17-platform-compat`：Android 17 targetSdk 行为兼容（Manifest NPU、network_security_config、后台视频 pause、大屏/WebView 守卫）
- `podcast-audio-encoding`：播客 TTS 编码器链（xHE-AAC 优先 + 回退）

### Modified Capabilities

- `android-build-toolchain`：1.4.8.01 版本钉点、targetSdk 37、release v3 签名与覆盖安装验收
- `pre-vectorization-runtime`：AlarmManager OnAlarmListener stall 看门狗

## Impact

| 域 | 主文件 |
|----|--------|
| 版本/target | `app/build.gradle.kts`, `macrobenchmark/build.gradle.kts` |
| Manifest / 网络 | `AndroidManifest.xml`, `res/xml/network_security_config.xml` |
| 大屏 / 视频 | `CandybarPortraitLock.kt`, `UnifiedWebVideoPlayer.kt`, `ActiveVideoPlayerCoordinator.kt` |
| 预向量化 | `PreVecScheduler.kt`, 新 `PreVecAlarmWatchdog.kt` |
| 播客 | `AudioEncoder.kt`, `PodcastService.kt` |
| 单测 | `V14801VersionPinGuardTest`, `*Android17*RegressionTest`, `AudioEncoderTest` 扩展 |
| 文档 | `UPGRADE.md`, `README.md` |

## 项目记忆合规

| memory | 遵守方式 |
|--------|----------|
| mem-076 / mem-087 | 四条 ANR 铁律 + `UnifiedDialogWidthRegressionTest` 为 Phase 5/6 门禁；禁止降 Haze/形变/tint-only |
| mem-004 | 大屏/WebView 修不动 chip 冻结 dp |
| mem-034 | PreVec Alarm 接入仍走 `NativeInferenceContentionPolicy`，不旁路争用判定 |
| mem-042 | 禁止无授权 git restore / 对齐 HEAD |
| mem-083 | UPGRADE 1.4.8.01 须覆盖本 change 全部主题 |
| mem-141 | MemoryLimiter 真机压测标准写入 design（STOP_2 must-fix） |
