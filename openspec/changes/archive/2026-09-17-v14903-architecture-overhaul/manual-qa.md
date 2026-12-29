# Manual QA — v14903-architecture-overhaul

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 旋转与记忆 | 对本分支升级包重放 `rotation-memory/record.py`（RSS L2，禁止清理数据 / pane-leftover） | tab / 设置 L2 / leftover / 文章 / 滚动与 2.3 一致；玻璃 PRESENT | 组 10 + 组 12 `rotation-compare.json`：28/29 同；唯 00-ping 起点 leftover 差；硬清单五项 PASS；glass=PRESENT | 通过 |
| 杀掉恢复 | HOME 后后台死亡（禁止 `am force-stop`）再开 | Tab、子页、子栈、文章、滚动恢复；面板/搜索/播客/分流不硬验收 | 组 3.4 `baselines/kill-restore/` | 通过（组 3.4） |
| 开文章 | `serial --id article-open-pin --run` | 打开 `right=article`，关掉回资讯；玻璃 PRESENT | 组 12 双轨 debug 竖屏：`five-minutes-debug/22-article-open-pin-portrait.json` 两步 SUCCESS；横屏常 MISSING_CONTENT（CLI 可点几何，须先锁竖屏） | 通过（竖屏） |
| 搜索 | 首页搜索关键词 | 结果与搬家前同类 | 组 4 characterization 单测；组 10/12 未再 lsctl 搜 | 未测（已接受缺口） |
| 分流 | 若有 AI 分流入口则跑一次 | 可见结果不因搬家变空或错序 | 组 4 快照；组 10/12 未再跑 home-ai-heaps | 未测（已接受缺口） |
| 播客进度升级 | 覆盖安装 1.4.9.02 后冷启动 | 迁移终端；进度不二次拷 | debug：`VersionAwareMigration lastApplied=14903`；release：二次冷启 `NothingToDo cached` + `migration_state.xml` lastApplied=14903 | 通过 |
| 配置导入 | 导入旧 zip / 未知 store | 未知项提示跳过，已知项仍导入 | 组 9.1 `ConfigExportImportLegacyFieldsTest` + `finishMessage` | 通过（单测） |
| 玻璃与按压 | 点标签/按钮/拖面板；旋转与滚动全程 | 仍有毛玻璃与按压回弹，无 tint-only | 组 12 旋转/开文 observe.runtime.glass=PRESENT；禁降视觉四件套单测（既有绿） | 通过 |
| 10.1 性能门 | 同一套 `am start -W` + scroll-home + article-open-pin 对照 2.4 | 回退 ≤5% 或本轮书面结案 | 组 10 run3 同档 ≤5%；组 12 `perf-gate-closed.json`：hdr-live 本次不测、不挡方案四 | 通过（书面结案） |
| 方案四双轨五分钟 | release 升级 + debug 手势链 | release 迁移/FATAL=0；debug 开文+persist+玻璃 | `baselines/group12/five-minutes-dual.json` | 通过 |

未测项不得勾「通过」。搜索 / 分流命令行缺口已于本关接受，不挡收尾。

现场会话/截图/完整 log 已按收尾决策从 `baselines/` 删除；可复跑步骤留在 `baselines/rotation-memory|perf|kill-restore` 的 `recipe.json` / `record.py`。
