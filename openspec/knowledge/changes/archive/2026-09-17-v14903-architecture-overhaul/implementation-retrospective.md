---
type: Implementation Retrospective
title: Implementation — v14903-architecture-overhaul
description: Phase artifact (implementation-retrospective.md) for change v14903-architecture-overhaul.
tags: [req-to-deliver, implementation, phase-5, v14903-architecture-overhaul]
timestamp: 2026-09-16T20:50:20Z
change: v14903-architecture-overhaul
---
# Implementation Retrospective

## Bug 修复链

- 升级 14902→14903-debug 首次冷启动 FATAL「ForegroundWorkResumeGraph 尚未装配」→ 尝试1：以为是装包顺序 → 尝试2：读 log 确认 `bindForegroundWorkResumeRuntime` 从未接线 → 最终：ProcessGraph 接线 + 守卫后重装，冷启动无 FATAL。勿再犯：新 Graph bind 必须有守卫，禁止只靠全量单测碰巧扫到。
- 组 12 `article-open-pin` 报 `缺少真实内容:article.close` / 顶栏下首卡点不中 → 尝试1：以为 leftover RSS → 尝试2：只看 hits 有卡就发令 → 最终：`CliHitTargets.tappable` + `clipAgainstChrome` 只裁列表视口内滚动内容，overlay 上的 `article.close`/`article.menu` 不参与首页 top_bar 裁切。勿再犯：可点判定必须与甩滑避让同一套几何，禁止用窗口中心点当可点。
- 双轨 debug 开文仍 `MISSING_CONTENT`（平板横屏 `hitLayer=rail`）→ 尝试1：清 leftover 后再 pin → 尝试2：按 hits 第一张长链开文 → 最终：锁 `user_rotation=0` 竖屏后 `article-open-pin` 两步 SUCCESS、glass=PRESENT。勿再犯：平板横屏套餐须先锁竖屏或只点可点卡，禁止把 CLI 假红当产品没卡。
- Release 装机后 `logcat -c` 冲掉首次迁移窗 → 二次冷启 `lastApplied=14903` / `NothingToDo cached` 补证。勿再犯：分析升级必须整份 `-d -b all` 落盘后再本地裁，禁止先清 buffer。
- lint `VisibleForTests` 挡 release → 导航页态改 `AppShellPageStateStore.ephemeral()`，不把测试可见 API 留在生产路径。勿再犯：生产代码禁止依赖测试注解入口。
- HDR 验证页 / `HdrGlowGLSurfaceView` 无 Context 构造、Heap 面板 modifier 顺序导致编译红 → 向前补构造与 modifier 顺序，禁止对照 HEAD 整文件还原。

## 组件回归风险

- 组件：`CliHitGeometry.clipAgainstChrome` · 改动：给列表卡让开顶/底 chrome · 回归：曾把竖屏文章 overlay 的关闭钮一并裁死（现象是开文成功、关文 `缺少真实内容:article.close`）· 安全改法：只裁落在 `cliListViewport` 内的滚动内容；chrome 自身与 overlay 固定钮不裁。scene: cli-chrome-clip-viewport-only
- 组件：平板横屏 Rail · 改动：无产品布局改动 · 回归：观察栏仍报 `article.card` 但 tappable 为空 · 安全改法：套餐前置锁竖屏；禁止为点中而改 chip 边距或关玻璃。scene: tablet-landscape-cli-open-pin
- 组件：`UnifiedPanel` 对称 motion · 改动：本 change 未改手感 · 残留：编译仍告 `INVISIBLE_REFERENCE` 抑制未指定 · 安全改法：不得为消警告拆 mem-113 覆写。scene: panel-m3-internal-suppress

## 反复修改与试错

- 方案四后半：release 无 lsctl → 用户选双轨；横屏连失败两次后才锁竖屏。勿再犯：双包验收先写清「哪包跑哪条链」，平板先固定方向。
- 会话摘要后把已过关实现关退回再问范围。勿再犯：只信 `.req-deliver-state.json`；`dev-switch: passed` 后禁止重问前四关。
- hdr-live 用户书面「本次不测」后不得再拿红基线挡结案。勿再犯：验收合同以本轮书面选择为准（mem-184）。
- 打包脚本执行期 `project.file` 触发工具过时提示 → 改成配置期 `layout.projectDirectory`。勿再犯：doLast 里不要碰 `project` / `projectDir`。

## 最终行为

- Tab / 设置子页 / 子栈只由 `AppShellNavigationViewModel` 写入；文章恢复走首页会话所有者；面板走 `PanelCoordinatorViewModel`。
- data/util/service 不再出现 `AppContainer` 标识符；装配只在 `core/graph/`。
- Router 只做门面；能力流水线在对应 Runner。
- 覆盖安装 14902→14903：迁移 `lastApplied=14903`；release FATAL=0；debug 竖屏开文/关文 SUCCESS、glass=PRESENT、`observe.persist` 开文前后 unchanged。
- 版本字段 1.4.9.03 / 14903；README / UPGRADE 已刷新。
- 已知未再 CLI 手测：首页搜索关键词、AI 分流列表开文；hdr-live 本轮跳过。
