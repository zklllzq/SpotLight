# STOP_5 全文 · v14803-unified-glass-sampling-rss-hdr

## 阶段

Phase 5 apply · `last_hard_stop: STOP_5` · `gates.STOP_5: in_progress`

用户本条「走 /req-to-deliver 下一阶段」**不能**当作 `stop5-gate=next-deliver-qa`（G3：须 Ask option id）。本轮为总结轮 A，不进 Phase 6。

## 进度 lite

| 项 | 状态 |
|----|------|
| 完成任务 | 1–11 已勾；**12 未完成**（12.2 / 12.4 未勾） |
| 测试 | Task 1–11 在 `tasks.md` 已标 RED→GREEN→BUILD；state 内 Task 2 GREEN 仍写 pending（**state 落后于 tasks.md**） |
| manual-qa | `manual-qa.md` **12/12 pending**；12.1/12.3 已装 debug（本会话亦装过 debug+release） |

## 实现范围（对照 tasks.md）

- 版本钉 1.4.8.03 / 14803
- GlassSample 守卫 + 全页源 / Menu / Overlay / tint profiles
- RSS P0–P3
- README / UPGRADE
- 会话后续另有嵌套源拆除、HDR 静图角标采样、前台 Host `active` 预热后**已按用户要求回退**——不阻塞 STOP_5 勾选，但 QA 须覆盖 HDR 验证页静图角标（mem-115 / mem-174）

## Memory 本轮核对

- mem-118：glass-on-glass 不得为降耗改采样角色
- mem-099：Session 角色不得旁路
- mem-167：HDR 槽禁 freeze / 禁停 publish
- mem-003：index 仍写「开关 OFF=Haze B」；产品已全局仅 C（后续 change/本会话拆除 B）→ 记入 drift，不在本关代改 memory
- mem-174 / mem-115：角标裁在图内；HDR 验收走验证页

## 未完成 / 红灯

- Task 12.2 按 `manual-qa.md` 勾验：**未做**
- Task 12.4 本 task 完成：**未勾**
- 无未勾的 1–11 实现 task

## 待决策（Ask 轮，下一条用户消息）

- `stop5-d-1`：Task 12 manual-qa 未勾，是否接受带 pending QA 过关、或先补验
- `stop5-gate`：`next-deliver-qa` | `more-tasks` | `abort`

## 产出路径

- `tasks.md`
- `manual-qa.md`
- `summaries/STOP_5.md`（本文件）
- `.req-deliver-state.json`
