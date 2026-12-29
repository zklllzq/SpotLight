# STOP_1 全文 — v14810-system-fixes

## explore-notes 可读摘要

19 项诉求按五大子系统 + 架构治理完成定位（6 路并行探索，结论见 `explore-notes.md`）：

- **A. LiveUpdate/推理状态链**：AI 画像卡「加载模型中」= 队列 worker「准备中」覆写 + 首轮生成不报 phase；OpenCL icon = backend 标签回退取 Embedding；权限问题 = promoted 通知与 OEM 流体云开关双轨；预向量化标题=副标题 = composeCopy 同词回退。
- **B. 统一组件**：面板走 M3 ModalBottomSheet 未覆写 contentWindowInsets（小白条）；顶角写死 28dp、只读底两角系统圆角；菜单所有项默认 closeMenuThen 无 keepOpen；弹窗写死 24dp 无公共圆角组件；菜单松手 hitTest 必触发选择。
- **C. 资讯缓存**：三链路（列表 Coil+禁网标志 / 自动缓存 Repository / RSS conditional GET）键与命中判定未统一；导入后 blanket 清封面缓存态；自动缓存调度链延迟+性能门闩+isFullText 跳过媒体预取。
- **D. 推理详情**：温度快照只读 PowerManager（ColorOS 恒 0），热控真实口径未入快照/日志；时间轴图例单行等分无分行；颜色池 ≥6 段统一灰。
- **E. 设置/向量**：RSS 源经 SUBJECT/FORMAT 混入向量与画像 themes；弹窗强制至少选一项；四功能入口无 DEBUG 门控；横屏开关 release 被 `DEBUG &&` 清零。
- **F. 架构/持久层**：无 NavHost 自定义导航；AppContainer 50+ 直读；主存储 DataStore×41 + JSON 分片 + 2×SQLite 向量库；20+ 跳转/滑动可疑热点已列。

## graphify

graph.json 已存在（36MB），直接 query：确认 UnifiedPanel/UnifiedMenu/UnifiedDialog、AiAppPreferencesDataStore、「不感兴趣向量整理」等锚点。`graphify_bootstrap: exists`。

## investigator

`used`：大仓 >>150 源码文件，6 路并行 explore subagent 按域定位，结论并入 explore-notes。

## 历史记忆核对

43 条域包强制 mem 全部 Read 并逐条核对（glass/hdr/anr/chip/llm/island/dialog/rotation/feed/delivery），详见 explore-notes「历史记忆核对」表；无冲突项需 Ask。

## 未决问题（当前生效）

1. 架构优化两项范围界定
2. 不感兴趣「都不选」默认策略
3. 菜单多选 keepOpen 收起交互
4. 窄面板底角是否跟随系统
5. ColorOS 流体云引导方式

## 拟写入文件

不写方案文件。
