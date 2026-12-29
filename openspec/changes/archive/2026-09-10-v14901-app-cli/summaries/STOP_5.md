# STOP_5 全文 — v14901-app-cli

## VERDICT

实现任务已勾完。调试/发布 APK 均能打出。发布编译仍有 **1 条**历史告警（统一面板压系统内部动画），用户已接受风险带着过。

## 进度

`tasks.md` 7 组全部 `[x]`（拆除旧剧本、通道、观察四件套、运行时/排队/环境、目录与真手指、产品同步、版本与文档）。

Phase 5 续跑（仍未 commit）：大屏 leftover 面、弹窗挡开文算失败、`serial --run`、总结 HTML 分段/表头大白话并写入 skill「总结 HTML（每次都必须）」。

## 测试

- 本 change CLI 守卫 / 说明书：`CliAdapterSourceGuardTest`、`CliAgentGuideTest` 本轮绿。
- 开文假成功：`CliFingerContractTest.articleOpenLooksDoneRequiresChromeAndNoDialog` 已有。
- 全量 `testReleaseUnitTest` **本轮未重跑**。
- 禁降视觉四件套未为本 change 拆掉 Backdrop / tint-only / Tag 形变。

## 双构建门禁

| 构建 | 命令 | 错误 | 警告 |
|---|---|---|---|
| 调试 | `./gradlew :app:assembleDebug` | 0 | 1（与发布同源） |
| 发布 | `./gradlew :app:assembleRelease` + `compileReleaseKotlin --rerun-tasks` | 0 | 1 |

产物：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release.apk`。

缓清风险项（1 条）：`UnifiedPanel.kt:222` `@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")` 覆盖 M3 `showMotionSpec`。编译器对抑制本身出 UNSPECIFIED 元警告。去掉抑制会立刻编不过（m3 1.4.0 仍 internal）；改反射更脆。用户已选 **接受风险，先带着过**。

## 文档刷新

- `README.md`：版本 1.4.9.01；自动化改为 `lsctl`（+9/−8）。
- `UPGRADE.md`：新开 `{#upgrade-14901}` 命令行化 / 拆旧剧本 / 观察四件套（+22/−1）。无存储变更。

## 版本

`versionName 1.4.9.01` / `versionCode 14901`。迁移 `14901` + `noStorageChanges`。

## manual-qa

未开始。

## visual_preview

`enabled: false`；`approved: false`。

## 待决定

用户已选去验收。进验收前要不要先自动扫一遍改动：未问。
