# Proposal — v14903-architecture-overhaul（1.4.9.03 架构收口）

## Why

五个最大的类也是改得最多的类。没有构造注入，万能类一直变大，改一处牵三处。现在就要按已审过的 plan/canvas 收口：立所有者、搬家不重写、用守卫锁住，避免每个新功能继续叠在那五个文件上。

## What Changes

- 七个施工阶段按 plan 落地：0 守卫/快照/基线 → 1 导航 → 2 拆 Home → 3 播控/媒体判定/unified（3b 渲染合并可选）→ 4 Router/队列 → 5 构造注入 → 6 持久化/分包。0→1→2 硬依赖。
- **版本**：`versionName` `1.4.9.03` / `versionCode` `14903`。**七个阶段都做完才算这一版**；中途合入不得把商店里的 1.4.9.03 当成收口完成。
- **搬家不重写**：阶段 0 行为快照锁**人能感觉到的路径**（开文章、搜索、分流等），不只锁行数/禁止直读。
- **旋转对照**：以切到本功能分支之前、主线上的安装为准，录「旋转与记忆」场景包；合并前须一致。
- **杀掉恢复**：Tab、设置子页、子栈、文章、滚动必须恢复。面板、搜索框文字、播客播放中、AI 分流模式**不纳入本版硬验收**（已接受风险）。
- 手写 `*Dependencies`+Factory，不上 Hilt/Koin。新文件 ≤500 行。七后缀，不引入 UseCase。
- 横竖屏**用户表现不变**；视觉/动效/边距不降。修订 `app-architecture-snapshot` 里「禁止合并组合树 / 禁止整仓迁出 AppContainer」两条措辞。
- 改能点的面时，命令目录同一批改。
- README + UPGRADE 新开 1.4.9.03 块，须写全主题。

明确不做：Hilt/Koin、Room、Compose Navigation、降视觉、rust-lightspot / tts_deps+qnn_htp_bridge、执行 TopicWatchlistAnalysisRunner。

## Capabilities

对照 `openspec/knowledge/capabilities/index.md`：下列为**扩展既有**或**新建**。

### New Capabilities

- `navigation-single-owner`：壳导航、文章会话、面板三个 Activity 级所有者；Nav 只读后两者；进程被杀恢复清单（本版硬验收五项）。

### Modified Capabilities

- `app-architecture-snapshot`：取消「整仓迁出 AppContainer 为非目标」；AppContainer 收成装配图；文件体量与命名；design 须写新快照。
- `rotation-page-state-preserve`：验收改为「用户可见旋转/记忆行为不变 + 场景包」；允许竖屏设置 L2 与横屏共用同一份内容组合，禁止用截图/拉长冻结盖闪。
- `global-panel-coordinator`：面板栈吸收 `GlobalPanelController`；业务 PanelContent 下沉 business；`ui/components` 只留壳。
- `ai-task-orchestration`：Router 只做门面；云端队列从 Router 抠出；禁止再往 Router 塞流水线。
- `podcast-playback-state`：进度单一真相；删 `legacyPositionMs` 回退前须 MigrationStep。
- `config-import-export`：导入按 schemaVersion 分派；未知 store 跳过并提示。
- `version-aware-data-migration`：播客进度、端侧模型库拆分、导入适配均走登记步。
- `ui-component-layering`：允许 `ui/components` 只留面板壳；unified 同族单入口。
- `app-cli-command-catalog`：导航/关文章/关面板改为订所有者状态，禁止适配器直接改页码。
- `app-cli-product-sync`：每阶段改能点的面必须同一批改目录。
- `settings-viewmodel-boundary`：设置 L2 一份内容树；Screen 仍只订本页 VM。

## Impact

- 热点：`HomeViewModel`、`LlmTaskRouter`、`MainActivity`、`AppContainer`、`ArticleScreen`、`UnifiedPanel`。
- 守卫：文件体量、data/ui 禁直读容器、命名、Dependencies 字段数、导航单写、CLI。
- 真机：阶段 0 先用主线安装录旋转包；每阶段「装机后 5 分钟」；迁移阶段须升级安装。
- 存储：阶段 3/6 有迁移步，1.4.9.03 **有存储变化**，禁止写「无存储变化」。

## 项目记忆合规

| 条目 | 本 change 如何遵守 |
|------|-------------------|
| mem-076 / mem-003 / mem-081 / mem-141 | 搬家不得拆 Backdrop、形变、按压回弹，不得 Haze/tint-only；不得借驻留降视觉 |
| mem-109 / mem-105 / mem-112 / mem-107 | 用户可见旋转/记忆不变；禁止截图/拉长冻结；播客文章共用滚动；与「禁合树」字面冲突已选改 spec |
| mem-194 / mem-198 / mem-186 / mem-193 / mem-118 | 不合并采源、不改岛兄弟叠放、不改采样角色矩阵 |
| mem-136 / mem-134 | 迁 Tab 所有者不改光晕时长、不预热满屏 glow |
| mem-034 / mem-010 / mem-132 / mem-062 | 拆 Router/预向量化仍走 Policy；不砍 prompt；不整文件触页；看门狗须 `cancelActiveBatch` |
| mem-031 | 阶段 3 图片判定接到现网正文入口，禁止再分叉 |
| mem-042 | 阶段失败禁止擅自对照主线整文件还原 |
| mem-231 | Screen 只订本页 VM |
| mem-083 | UPGRADE/README 写全七阶段主题 |
| mem-151 | 不要并行 debug+release 两套 Kotlin compile |
| mem-249 | 命令总结大白话，跟 skill / lsctl 同一套 |

无本轮 override 去违反 high 条目。mem-109 字面「禁止合并组合树」以用户已选「改 spec + 表现不变」为准，见 delta。
