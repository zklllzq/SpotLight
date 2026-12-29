# STOP_1 全文 — v14901-app-cli

## explore-notes 可读摘要

要把 Debug 里整套「自己跑 AI 剧本」换成：对着目录发命令，立刻点到和手指同一条按钮/滑动，每步同步拿走日志、界面呈现、缓存落盘、运行时（耗时/掉帧/毛玻璃/HDR）。AI 用手机上现有最新缓存，走现在的排队，推理列表要有真记录。旧剧本、旧脚本、旧规则全部拆掉。版本 1.4.9.01（构建号 14901）。

核心约束：不能瞬移翻页；不能先看屏幕再慢慢点；不能为了好看数字关掉毛玻璃或按压回弹；不能直调引擎或假装切后台。

代码上已经摸清：旧剧本 13 项直调且截断正文；底栏/设置/文章/面板各有该打的回调；排队是 Coordinator + 租约 + 端侧单线程 + 云端 Router；观察面日志和缓存目录现成，缺的是按一条命令开窗打包，以及整窗掉帧采集。

## graphify

`graphify-out/graph.json` 已存在（约 37MB），直接查询，未重建。

- 旧剧本：`AutoTestRunner`（daily/yesterday/weekly/收藏/翻译/主题/播客/TTS 等）+ `AutotestSession.shouldForceOnDevice` + Receiver。
- 排队与选材：`OnDeviceTaskQueue`、`DailySourceItemSelector.selectDaily/Weekly`、`AppContainer` 装配。
- 观察与环境：`DebugSessionDiskLog`、`ScreenStateMonitor`、`InferenceExecutionReport.formatCombinedLogDetailText`。

`graphify_bootstrap: exists`。结构整理成功，本关不问「失败了怎么办」。

## investigator

`used`：源码文件远超 150。四路并行按「拆除 / 排队 / 导航 / 观察」定位，结论写入 `explore-notes.md`。

## 历史记忆核对

玻璃 / HDR / 卡顿禁降视觉 / 端侧排队与租约 / 资讯缓存 / 文案入口 / 息屏广播 / 回滚与流程铁律均已逐条核对。与需求冲突的只有一条：**文章菜单现在不能新生成洞察，只能看已有结果**；生成走首页批量。已列入待决策，未擅自改产品。

## 未决问题（当前生效）

1. 命令行要测「生成一篇洞察」时，走首页现有那条，还是也要能从文章菜单生成？
2. 应用刚冷启动，等到首页能点就可以发命令，还是还要等毛玻璃采好？
3. 连续两步（先到设置再进某一项）算一条记录，还是每步各记一条？
4. 这次主要做什么形态的产品？
5. 要把刚才想到的方案草稿写成文件吗？

## 拟写入的文件路径

见 `explore-notes.md` 末节（proposal / design / 七份规格草稿）。未点「写进去」只留探索笔记。

## 产出路径

| 文件 | 说明 |
|------|------|
| `openspec/changes/v14901-app-cli/explore-notes.md` | 探索 + 需求分析全文 |
| `openspec/changes/v14901-app-cli/summaries/STOP_1.md` | 本关全文 |
| `openspec/changes/v14901-app-cli/.req-deliver-state.json` | 阶段状态 |
