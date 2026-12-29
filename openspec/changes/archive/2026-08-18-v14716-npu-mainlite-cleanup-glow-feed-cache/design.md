---
surface: android-native
req-deliver-change: v14716-npu-mainlite-cleanup-glow-feed-cache
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

LightSpot Android 1.4.7.15。资讯清理重启后筛选 DataStore 仍恢复旧来源；端侧仍带 NPU so/档位/tip 与 Main Lite 分槽；仅 CPU 机型仍显示后端行；导航与 640ms 光晕消散并行；按压淡入缺生命感；正文 Cached 媒体常等视口才转圈。

约束：不伤 CPU/OpenCL/Main；不降 glass/形变；光晕单内核；Cached 以 Repository 为准；端侧同时只能有一个**运行中**推理。

## Goals / Non-Goals

**Goals:**

- 清理成功后资讯 TAB 来源+状态+日期=全部
- 拆除 NPU 全链（含 so）并升级校验设备无残留
- 拆除 Main Lite；force-main；Lite-only 提示导入 Main
- `!openCl` 整行隐藏后端选项并写盘 CPU；探测前先藏
- 消散缩短，进页通常在消散后；淡入包络有生命感且不抬峰
- Cached 媒体滑中可显示且掉帧不劣于基线
- 端侧运行中互斥（排队/暂停可并存）
- 版本 1.4.7.16 / 14716；README+UPGRADE

**Non-Goals:**

- 不保留 NPU so 仅禁路由
- 不把 Lite 权重迁到 Main
- 不改 PressInMs=320
- 不改 chip 边距、不降 Haze/形变
- 不改清理确认文案/倒计时形态（mem-126/127）

## Decisions

1. **筛选复位挂成功路径**  
   Orchestrator 成功步写空 `SelectedSourceFilterDataStore` 并复位 VM 状态/日期；失败不写。重启后 flush 可见列表防 mem-011/012。

2. **NPU cmake-drop**  
   去掉 copy_qnn/neuropilot 与 JNI NPU 分支、设置 NPU 项。自动档 OpenCL→CPU。覆盖安装后校验应用 native 目录无 QNN/NeuroPilot so。

3. **Lite 删除 + force-main**  
   升级迁移删 `main_lite/`、写 MAIN。无 Main 则端侧 disable + toast/提示导入。导入配置 strip NPU/Lite 字段。

4. **CPU-only = !openClSupported**  
   隐藏端侧后端行 + 预向量化后端行；persist CPU。探测完成前隐藏。有 OpenCL 则仍可显示 OpenCL/自动（无 NPU）。

5. **光晕**  
   默认 `GlowReleaseMs` 保持 640，淡入保持基线 2.2 + FastOutSlowIn。仅进下级页时把**即将卸载**的源 chrome 消散压到 `GlowNavigationReleaseMs`（< 进入动画）。禁抬峰/摊核/关呼吸。timeout 仅防卡死。

6. **正文 Cached bypass**  
   `canRenderImage` / 封面：Repository Cached 时滑动中也可显示。FirstLoad 仍 defer。验收：手感+铁律测，掉帧不差于基线。

7. **端侧一个运行中**  
   遵循推理任务队列：运行中的端侧推理（LLM generate 或预向量化 encode）至多一个；排队中、已暂停可以有其他端侧任务。云端车道可与端侧各跑一个。

## Risks / Trade-offs

- [拆除漏 JNI/单测] → 全链清单 + 回归测锁无 NPU 符号/选项
- [仅 Lite 用户暂时无端侧] → 明确提示导入 Main
- [探测窗藏行] → 避免误闪 NPU/OpenCL
- [媒体掉帧] → Cached 只走已解码/Repository 直出，禁止滑中新 FirstLoad 同步重解码
- [消散过短看不见] → 仍须可感知；与生命感淡入一起真机看

## Migration Plan

1. 升到 1.4.7.16：force-main、删 main_lite、NPU 档→CPU、strip 导入  
2. 覆盖安装校验无 NPU so  
3. 回滚：git revert；已删 Lite 文件无法从应用恢复

## Open Questions

- 已决：`android-native`；`visual-review-no`。

## 项目记忆合规

与 proposal 同表。无 override。

## 视觉预览规格

已跳过（`visual-review-no`）。不跑 mockup / Canvas / verify。

## 测试覆盖图

| 域 | RED 单测 | BUILD/QA |
|----|----------|----------|
| 筛选复位 | Orchestrator 成功写空 / 失败不写；sections 无污染 | 真机清理重启 |
| NPU 拆除 | 无 NPU 档与 so 拷贝；CPU/OpenCL 既有测仍绿 | APK+设备无 QNN so |
| Main Lite | force-main；路径只 Main | 设置无 Lite 卡片 |
| CPU-only | hide-until-probed；!openCl persist CPU | CPU 机型藏行 |
| 光晕 | PressInMs=320；峰值/呼吸锁；消散 < 进入动画 | 进页无叠光晕 |
| 正文 Cached | Repository 权威；滑中 Cached 显示 | 手感掉帧不差于基线 |
| 队列 | 一个 running；queued/paused 可并存 | 任务列表 |
| 导入 | strip NPU/Lite | 导入旧配置 |
| 铁律 | ANR/Haze/tint-only/Tag 形变/Dialog 宽度 | 必须绿 |

## 代码健康基线

本轮未跑全仓 health（0B 只读、不阻塞）。实施期按 task 跑对应 unit test + 铁律四项。
