# STOP_6 全文 · v14719-unplanned-dep-bumps

聊天仅 lite。QA 表全文在 `manual-qa.md`。STOP_6 已过关；Phase 7 进行中。

## 阶段状态

phase=6 / change=`v14719-unplanned-dep-bumps` / HARD_STOP=`STOP_6` / surface=`no-ui` / `preqa-gate=skip-pre-qa`

`stop6-gate=user-verified-ok`（2026-08-22 23:11）  
`stop6-d-foldable=skip-no-device`（无折叠屏，本发不测，不挡过关）  
`gates.STOP_6=passed`

## 产出文件

| 路径 | 说明 |
|------|------|
| `openspec/changes/v14719-unplanned-dep-bumps/manual-qa.md` | 真机表；折叠标未测 |
| `openspec/changes/v14719-unplanned-dep-bumps/implementation-retrospective.md` | Phase 6 定稿 |
| `openspec/changes/v14719-unplanned-dep-bumps/spec-drift-notes.md` | 插件线 / androidTest / STOP_6 修 |
| `openspec/changes/v14719-unplanned-dep-bumps/memory-candidates.md` | 跨 change 教训 |
| `openspec/changes/v14719-unplanned-dep-bumps/summaries/STOP_6.md` | 本 STOP |

## 查阅包 lite（展开）

**未关闭缺陷：** 无。用户 2026-08-22 23:11 签署过关。

**门禁三项：**
1. 真机：**完成**（折叠铰链按 `skip-no-device` 不测）。OPD2515 最后一包 `com.xmankevin.lightspot.debug` `1.4.7.19-debug` / 14719 / `lastUpdateTime=2026-08-22 23:09:19`。PMA120 直板更早一轮已看界面/Ars。
2. 无 BUG：**用户确认过关。** 本关修过的：Ars 封面 prune、正文图闪空、播客关能力仍建卡、推理底栏全选色、分割线橡胶限位、滑块内光晕（禁窗口 HDR overlay）。
3. 无新增修改需求：界面无差别已 `accept-expected`。

三项齐。`stop6-gate=user-verified-ok`。用户已授权 `phase7-gate=start-phase7`。

**retrospective：** 已写入限位改坏链、光晕硬裁、折叠 skip。

**健康：** log 一次性 UID 落盘，禁止 `--pid=`。平板 glow 段：`~/Desktop/adb-logs/lightspot-debug-opd2515-20260822-2256-glow.txt`。

## 直板真机（2026-08-22 21:04–21:07）

你的原话：看不出和以前的区别；Arc 源之前已缓存的图片和视频封面又要重新加载。

| 现象 | 结论 |
|------|------|
| 界面无差别 | 符合预期。本 change 只升库，没改 UI。`stop6-d-ui-same=accept-expected` |
| Arc 图重载 | 日志坐实后已修：`CoilCacheCleaner` 与 `FeedCachePrunePolicy` 对齐。用户过关。 |

## 平板横屏（OPD2515）

| 现象 | 结论 |
|------|------|
| 拖分割线/横竖切换正文图闪空 | URL hold painter；栏宽变不再清 HD。用户过关。 |
| 限位外滑块拉到屏边 | 错修已改回：`visualWidthDp()` 橡胶；禁 `overlayFollowWidthDp`。用户过关。 |
| 光晕飞出滑块 | 手柄 `confineGlowToHostShape`：硬裁进胶囊，禁窗口 HDR overlay。23:09:19 包装入后用户过关。 |
| 折叠铰链 | `skip-no-device`，本发不测，不得勾 PASS。 |

## 待决策项

| ID | 问题 | 当前值 | 选项 |
|----|------|----------|------|
| `stop6-d-ui-same` | 界面看不出变化 | `accept-expected` | 已填 |
| `stop6-d-ars-reload` | Ars 图/封面重载 | `fix-now`（已修） | 已填 |
| `stop6-d-foldable` | 折叠铰链 | `skip-no-device` | 已填 |
| `stop6-gate` | 过关 | `user-verified-ok` | 已填 |
| Phase 7 | 知识入库 | `start-phase7` | 进行中 |
