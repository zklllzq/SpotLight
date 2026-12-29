---
type: Session Memory Digest
title: Session — v14901-app-cli
description: Phase artifact (session-memory-digest.md) for change v14901-app-cli.
tags: [req-to-deliver, memory, phase-7, v14901-app-cli]
timestamp: 2026-09-10T03:47:17Z
change: v14901-app-cli
---
# Session Memory Digest

## 整段会话做了什么

1.4.9.01 应用命令行化：拆旧 autotest，调试包只走 `scripts/lsctl`。全流程 Explore→Critic→Propose→Audit→Apply→QA→Closeout。拍板三项：范围 plus_surface；连发只用 lsctl、目录不加 journey.*；横竖同一命令编号、横屏打侧栏。四层：lsctl → Runtime → DispatchRules → GestureAdapters → 真手指。观察分左栏/右栏/leftover。弹窗关取消 `dialog.dismiss`、确认 `dialog.confirm`。Phase 5 真机（OPD2515 横屏）验 ping、弹窗挡开文、leftover、总结 HTML。Phase 6 用户声明阶段 5 已验收；全量单测 3653 先红 2 条守卫，按 mem-056 只改守卫不改已验收回顶/切页。STOP_6 选可以收尾；规格 sync-now 归档。

## 踩坑与回退

- 回包 SUCCESS 但 TAB/开关看不见按压：跳过已在目标态的手势，且每条先起 CliWarmActivity 把首页暂停，动画在不可见窗口播完。改为始终点命中；已在前台不再起透明页。
- 开关拨两次：已在目标态先拨反再拨回。改为只朝 `--enabled` 拨一次。
- 分步写 DataStore 后页面进出看得见、开关按压没有：同一条命令没打到开关拇指。勿再犯：禁止同一帧写完底栏+子页+开关终态。
- 开文假成功：有弹窗仍报到达。改为弹窗挡着先失败，写明先 `dialog.dismiss`。
- leftover 被当成整窗已回首页：tab=0 时右栏可仍是设置子页。观察必须分面。
- 总结 HTML 内部词当表头：改成大白话并写进 skill，禁止另开 rules。
- Phase 6 两条守卫红：回顶找 `ProvideFastScrolling`、切 Tab 窗口切在旧 `onItemSelected = {`。按 mem-046/056 只改守卫对准 `ProvideUnifiedListScroll` 与 `applyTabSelection`。

## 真机与单测债务

- 真机：OPD2515 平板横屏 `hitLayer=rail`；debug `com.xmankevin.lightspot.debug` versionName `1.4.9.01-debug` / 14901。阶段 5 已走 lsctl；用户声明已验收，阶段 6 未新开真机环。
- 单测：全量 3653 完成、0 失败。构建 debug/release 各 1 条 `UnifiedPanel.kt:222` INVISIBLE_REFERENCE 警告，用户 accept-risk。
- 已知缺口：历史归档 8 个 change 规格校验失败（不挡本单）；安全弹窗夹具用 `settings.topic.custom.add`，禁止用清理数据确认删除 mmap。
- 已收藏禁止再发收藏（会取消）：ithome `000/346.htm`、`000/344.htm`、`000/517.htm`（会话约束，不升为跨 change 铁律）。

## 建议写入 memory 的候选

- CLI 必须打真实命中 DOWN/UP，禁止只写路由/开关终态；按住等待不得堵主线程（§实现陷阱 · scene=cli-finger-tap · high）
- 已在目标页也须重放按压；已在前台禁止再起 CliWarmActivity（§实现陷阱 · scene=cli-visible-gesture · high）
- 开关命令只朝 --enabled 拨一次（§实现陷阱 · scene=cli-switch-once · high）
- leftover 是产品行为：首页 TAB 时右栏可残留设置子页，不得当整窗已回首页（§架构锚点 · scene=cli-pane-leftover · high）
- 弹窗挡住要点的卡片时开文必须失败，先 dialog.dismiss（§实现陷阱 · scene=cli-dialog-blocks-open · high）
- 连发用本机 serial --run 逐步跑已有命令，目录不加 journey.*；套餐链接用 $HIT_ARTICLE（§架构锚点 · scene=cli-serial-run-no-journey · high）
- 总结 HTML 每次都写、分段表头大白话，跟 skill/lsctl help 同一套说法，禁止另开 rules（§流程偏好 · scene=cli-html-plain-in-skill · high）
