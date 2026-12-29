# STOP_5 — v15006-miniplayer-dark-page-motion

## 查阅包

| 项 | 值 |
|---|---|
| 进度 | Phase 5，任务已全部勾完，尚未过关 |
| 完成任务 | 15/15（1.1–1.5、2.1、3.1、4.1、5.1、6.1、7.1、8.1、8.2、9.1、9.2） |
| 测试 | `:app:testReleaseUnitTest` 4647 通过，0 跳过，0 失败，0 错误 |
| manual-qa 完成度 | 无本 change 的 manual-qa 清单。真机已确认：横屏子栏收回偏右已修好。冷启动 10 次已记录。迷你播放器手势、深色页面底、光晕收起未在本轮逐项再点 |
| 调试构建错误/警告 | 0 / 0 |
| 发布构建错误/警告 | 0 / 0 |
| 缓清风险项 | 0 |
| 未关闭缺陷 | 全页收到迷你播放器的衔接，用户选择先接受这版，不再改 |
| 门禁三项 | 构建清零：是。真机整包由你确认「没问题且没有新改动」：尚未。无新增需求：当前没有未做的新需求 |
| 真机环轮次 | 偏右：多轮后按坐标链修好，你已确认。其后：记忆 mem-294、baseline 刷新、正式冷启动 1 轮 |
| retrospective | 第一版只写了偏右一条，用户指出整段会话的错改和回归没记。已按每一次「已测试」重写，含日志拉错、收起曲线、底岛形变、停止倒计时、返回光晕、溶解串线、落点回归。过关题未问 |

## 构建证据

命令（2026-11-22，`--offline`）：

```bash
./gradlew :app:compileDebugKotlin :app:compileReleaseKotlin :app:testReleaseUnitTest --offline
```

- 退出码 0，`BUILD SUCCESSFUL in 1m 7s`
- `^w: ` 计数 0，无 `^e: `
- 单测 4647 / 0 失败 / 0 错误

更早同夜：调试包 `com.xmankevin.lightspot.debug` 1.5.0.06-debug，lastUpdateTime 2026-11-22 00:25:40。正式包经 `scripts/install-release.sh --build` 重装，1.5.0.06，lastUpdateTime 2026-11-22 00:37:24，`reason=install-dm`。其后没有再改 Kotlin 源码。

## 冷启动（正式口径，不作为缺陷）

`scripts/coldstart-release.sh`，10/10 COLD。首页就绪均值 203.0 ms，中位数 195.0 ms；去掉第一次后均值 194.9 ms、中位数 195.0 ms。这台设备以往 223 次中位数 205.0 ms，去掉第一次的中位数少 10.0 ms（-4.9%）。记录：`~/Desktop/adb-logs/release-coldstart-20261122-0048.txt`。

## 基线配置

`scripts/refresh-baseline-prof.sh --walk` 已写回 `app/src/main/baseline-prof.txt`（17089 行）。启动段 2065 条均为 `HSP`，进页段 15003 条均为 `HP`，启动段没有 `S`。

## 规格漂移

无。偏右修复落实的是既有「收回按入口当下窗口位置」，没有改本 change 的 delta spec。

## 待决策（下一轮才问，本文件不代替提问）

构建已清零，回顾已定稿，没有未关缺陷。还差你确认：这版在手机上整包看过、没有问题、也没有新要改的。确认之后才进入收尾归档。
