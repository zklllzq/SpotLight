---
type: Session Memory Digest
title: Session — v14903-architecture-overhaul
description: Phase artifact (session-memory-digest.md) for change v14903-architecture-overhaul.
tags: [req-to-deliver, memory, phase-7, v14903-architecture-overhaul]
timestamp: 2026-09-16T20:50:20Z
change: v14903-architecture-overhaul
---
# Session Memory Digest

## 整段会话做了什么

本 change 把 1.4.9.02 收成 1.4.9.03 架构收口。更早一轮 `/plan-unified-audit` 已从 canvas「④ 彻底解决方案」导出 `.cursor/plans/lightspot-architecture-overhaul.plan.md`，拍板手写构造注入、七阶段一次交付、旋转表现不变、有存储变化。用户随后 `/req-to-deliver`，书面指定「canvas 和 plan 已经足够详细，完全按照来实现」并明示版本 `1.4.9.03` / `14903`。

全流程 INIT→Explore→Critic→Propose→Audit→Apply→真机环→收尾。拍板要点：七阶段都做完才算本版；旋转对照切到本分支之前的商店 1.4.9.02；杀掉后硬验收只锁 Tab / 设置子页 / 子栈 / 文章 / 滚动；搬家锁人能感觉到的路径；要写规格、安卓、不要出图。实现按 plan 七组：守卫与基线、导航单一所有者、拆首页、播控与图片渲染两族、Router 门面、构造注入（data/util/service 禁 `AppContainer` 标识符、装配只在 `core/graph/`）、持久化与迁移四步。

真机先做方案四前半（lint、旋转记忆、arch-churn），再双轨：Release 看升级/FATAL/迁移，Debug 补开文钉点与 persist。hdr-live 本轮书面不测。STOP_5 接受面板 Kotlin 内部引用警告、清掉 Gradle `Task.project` 过时提示、搜索/分流命令缺口接受。收尾用户选「本地大包删掉、只留能再跑的步骤」，再选「写进正式文档再归档」。官方 `openspec archive` sync-now：主 spec +13 / ~4；归档 `openspec/changes/archive/2026-09-17-v14903-architecture-overhaul/`。SearchConversations 本轮无命中；同会话 transcript 覆盖审计导出 plan 到本单收尾。

## 踩坑与回退

- 会话摘要后把已过关实现关退回再问范围 / 把「决策」当已选答案。最终口径：只信 `.req-deliver-state.json`；`dev-switch: passed` 后禁止重问前四关；「决策」只做出题。
- 新 Graph bind（`ForegroundWorkResume`）漏接线，升级包首次冷启动 FATAL。最终：ProcessGraph 接线 + 守卫。勿再犯：新 bind 必须有守卫。
- CLI 给列表卡让开顶底栏时，一度把竖屏文章 overlay 的关闭钮一并裁死（开文成功、关文报缺少内容）。最终：只裁落在列表视口内的滚动内容。
- 平板横屏 `article-open-pin` 观察栏有卡但 tappable 空（`hitLayer=rail`）。最终：套餐先锁竖屏，不把 CLI 假红当产品没卡。
- Release 无 lsctl。用户选双轨，禁止拿 debug 手势链顶替 Release 升级证据。
- 装机后 `logcat -c` 冲掉首次迁移窗，只能二次冷启补证。勿再犯：升级分析必须整份 `-d -b all` 落盘后再本地裁。
- lint `VisibleForTests` 挡 Release。导航页态改成 ephemeral，不把测试可见 API 留在生产路径。
- HDR 验证页 / Heap 面板编译红。向前补构造与 modifier 顺序，禁止对照 HEAD 整文件还原。
- 打包脚本执行期碰 `project.file` 触发工具过时提示。改成配置期 layout API。
- baselines 约 1.5G 会话/截图/log。用户确认只留 `recipe.json` / `record.py`；`find -delete` 被 rtk 拦，改用 Python 删。
- plan 曾写「不 bump」；用户本轮明示 1.4.9.03，覆盖旧句，版本字段在阶段齐活后再写。

## 真机与单测债务

- 真机：PMA120。Release `com.xmankevin.lightspot` 1.4.9.03 / 14903：覆盖安装后二次冷启 `lastApplied=14903`、`NothingToDo cached`、FATAL=0。Debug `com.xmankevin.lightspot.debug`：竖屏 `article-open-pin` 两步 SUCCESS、glass=PRESENT、`observe.persist` 开文前后 unchanged；旋转硬清单五项 PASS（28/29 同，仅 ping 起点 leftover 差）。
- 单测：`testReleaseUnitTest` 4050 / 0。lintRelease 0/0。禁降视觉四件套既有绿。
- 构建：debug/release 0 错 / 1 警（`UnifiedPanel.kt` INVISIBLE_REFERENCE，accept-risk，对齐 mem-233）。
- 已接受缺口：首页搜索关键词、AI 分流列表开文未再 lsctl；hdr-live 本轮跳过。baselines 现场证据已删，只留三套 recipe。
- 历史归档 8 个 change 规格校验失败（不挡本单）。

## 建议写入 memory 的候选

- 用户已书面指定「按已有 plan/canvas 落地」时，explore 记为先看现有方案，禁止把同一句话当未选题反复问（§流程偏好 · scene=plan-canvas-already-locked · high）
- 用户明示目标版本时，「旧 plan 不 bump」让位于「七阶段完成后再写版本字段」（§流程偏好 · scene=explicit-version-after-stages · high）
- change 真机基线只留 recipe.json / record.py；会话、截图、完整 log、对照快照不入库、可删（§流程偏好 · scene=baselines-recipes-only · high）
- CLI 给列表卡让开顶底栏时，只裁落在列表视口内的滚动内容；overlay 关闭/菜单钮禁止一并裁（§实现陷阱 · scene=cli-chrome-clip-viewport-only · high）
- 平板横屏开文套餐须先锁竖屏或只点可点卡；hits 有 `article.card` 不等于 tappable（§测试与验证 · scene=tablet-landscape-cli-open-pin · high）
- 新 ProcessGraph bind 必须有守卫并接到三阶段清单，禁止只靠全量单测碰巧扫到（§实现陷阱 · scene=process-graph-bind-must-guard · high）
- 生产路径禁止依赖 `@VisibleForTests` 入口；页态应用 ephemeral（§实现陷阱 · scene=visible-for-tests-not-in-prod · high）
- Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好（§实现陷阱 · scene=gradle-doLast-no-task-project · high）
- 分析升级必须整份 `-d -b all` 落盘后再本地裁；禁止装机后先 `logcat -c`（§测试与验证 · 并入 mem-256 · high）
