# STOP_5 全文 — v15009-detail-optimizations

> 总结轮 A。聊天只放查阅包 lite 与待决策。本文件是本关全文。
> 过关题本关**不问**：真机三项里「你亲自看过」还没满足。

## 阶段状态

- phase: 5
- change: v15009-detail-optimizations
- state: `openspec/changes/v15009-detail-optimizations/.req-deliver-state.json`
- 分支: `req/v15009-detail-optimizations`
- gates.STOP_5: pending（不得写成 passed）

## 任务

`tasks.md` 10 组均已勾完。实现在本关之前已经落地；本轮补勾选、补实现回顾、补构建证据。

## 构建与测试（2026-11-26）

命令：

```bash
./gradlew :app:compileDebugKotlin :app:compileReleaseKotlin :app:testReleaseUnitTest --offline --console=plain
```

- 调试编译：错误 0，警告 0
- 发布编译：错误 0，警告 0
- 单测：4751，失败 0，错误 0，跳过 0
- 日志：`/tmp/ls-stop5-build.log`
- 缓清风险项：0

遵守 mem-042：没有对照 HEAD 还原。遵守 mem-056：本轮没有为绿测改已装过的产品行为。遵守 mem-243：读屏返回仍是按下真实命中点，没有改路由。

## 真机已做（不是你的口头确认）

- 调试包 `1.5.0.09-debug` 曾装到 PMA120（04:50:41），正式包 `1.5.0.09` 带 `.dm` 装到 PMA120（05:04:45，`reason=install-dm`）。
- 进页脚本第一次停在横屏 `nav.settings.back`（缺少内容）。修完命中登记后重跑，退出码 0，基线写入 20855 行。
- 正式包冷启动 10 次全是冷启动。首页就绪均值 198.5 ms、中位数 193 ms。记录 `~/Desktop/adb-logs/release-coldstart-20261126-0508.txt`。对比同设备上一份 `20261125-1903`（1.5.0.08）：首页就绪均值少 7.6 ms。`TotalTime` 均值 151.2 对 151.9；`WaitTime` 均值 157.3 对 168.8。
- 当前连接设备已换成 OPD2515。两包都装过：调试 `lastUpdateTime=2026-11-26 05:13:13`，正式 `05:13:26` 且 `reason=install-dm`。

## 未关闭

没有你在修复之后新报的、还没改的缺陷。下拉刷新那次你报过，代码已改并装过调试包，你还没说手机上已好。超长图全屏手势你要自己看，也还没回结果。

## 门禁三项

| 项 | 状态 |
|---|---|
| 调试与发布构建错误和警告都是 0 | 满足 |
| 你亲自在真机上看过、没问题 | **不满足** |
| 没有新的修改需求 | 满足 |

因此本关待决策不含收尾过关。

## 实现回顾

已写入 `implementation-retrospective.md`（下拉刷新收起、横屏残留返回钮）。不是空壳。

## 待决策（给人看的话）

代码和自动检查都过了。七条改动里，你还没说自己在手机上看过、没问题。现在不能收尾归档。
