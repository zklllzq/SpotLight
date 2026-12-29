# STOP_5 — 实现 + 真机

change：`v15005-pane-motion-miniplayer-podcast`  
state：`openspec/changes/v15005-pane-motion-miniplayer-podcast/.req-deliver-state.json`  
分支：`req/v15005-pane-motion-miniplayer-podcast`

## 查阅包

| 项 | 值 |
|---|---|
| 进度 | tasks.md 7 组全部勾完 |
| 完成任务 | 转屏收回、系统返回、子栏换页、迷你播放器、云端 60 秒、版本号、README/UPGRADE |
| 测试 | `:app:testReleaseUnitTest` 4636 条，失败 0，错误 0（2026-11-20 19:39） |
| manual-qa | 正式包已装上手机并跑完冷启动脚本。返回、换页、迷你播放器的画面还要你自己看过 |
| 调试构建 | 错误 0，警告 0 |
| 发布构建 | 错误 0，警告 0 |
| 缓清风险项 | 0 |
| 未关闭缺陷 | 0（背后空白已改成「长满才停画」，你还没口头确认画面） |
| 门禁三项 | 构建清零：是。真机脚本：冷启动已跑。你本人看过画面：还没说 |
| 真机环轮次 | 背后空白 2 轮（先删停画，再改成长满才停） |
| retrospective | 已定稿，含现象 / 根因 / 勿再犯 |

## 构建证据

命令：`./gradlew :app:assembleDebug :app:assembleRelease --warning-mode all`  
结果：`BUILD SUCCESSFUL`。日志里没有 `w:` / `e:` / warning。  
随后同一套产物再跑全量单测：`4636 tests completed`，失败 0，错误 0。

版本：`versionName 1.5.0.05`，`versionCode 15005`。本关没有再改版本字段。

## 真机证据

- 安装：`./scripts/install-release.sh --build` → `Success`。`versionName=1.5.0.05`，`lastUpdateTime=2026-11-20 19:45:24`。dexopt `reason=install-dm`。
- 冷启动：`./scripts/coldstart-release.sh`，10 次，按首页就绪计。本次中位数 197.5 毫秒，去掉第一次后中位数 196.0 毫秒。同一台手机历史中位数 205.0 毫秒，快 9.0 毫秒（4.4%）。记录：`~/Desktop/adb-logs/release-coldstart-20261120-1945.txt`。
- 更早的调试包安装：`adb install -r` → `Success`，`versionName=1.5.0.05-debug`，`lastUpdateTime=2026-11-20 19:40:01`。

## 记忆核对（本关触达）

遵守：mem-283（长满才停画、不卸树、录快照时不停）、mem-076（不为空白拆玻璃或拆形变）、mem-186（迷你播放器不做成岛的采样子节点，不新增采样层）、mem-107（当前正文仍用横竖屏共用的列表滚动状态）、mem-042（未对照 HEAD 回滚）。  
mem-181：新候选与 mem-283 同一场景，是补「不能按固定时长」，不推翻「要停画」。只写入候选，不改已有记忆。

## 规格

六份规格的 Requirement 没有改。停画时机的修正写在 `spec-drift-notes.md`，标明不是规格变更。

## 待决策

过关：你亲自在真机上看过了吗？转屏后的收回、没在看的栏目不再吃返回、子栏按入口上下换页、迷你播放器从那一颗打开全页且背后不闪空白。没问题、也没有新要改的，才收尾归档。

- 我已经在真机上看过了，没问题（建议）
- 还有问题，先修
- 还有活 / 新优化要做
- 先停，这次不做了
