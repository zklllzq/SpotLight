---
type: Review Report
title: Critic — v14716-npu-mainlite-cleanup-glow-feed-cache
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-18T13:05:49+08:00
change: v14716-npu-mainlite-cleanup-glow-feed-cache
---

# 需求挑战报告：v14716-npu-mainlite-cleanup-glow-feed-cache

## 核心假设（需验证）

- **「清理后筛选全复位」用户真要丢状态/日期**：已锁 `sources-status-date`；若用户只烦「来源不对」却把状态/日期一并清掉，可能被视为多清。未验证是否符合预期心智。
- **CMake 不打包 NPU so = 运行时完全无 NPU 路径**：假设 JNI/路由/DataStore 残留不会在缺 so 时崩溃或误 toast；未验证半拆除态是否存在。
- **删 main_lite + force-main 对老用户可接受**：假设用户不依赖 Lite 权重质量/体积差异；未验证是否有人只有 Lite 没有 Main。
- **`!openClSupported` =「只支持 CPU」**：OpenCL 探测失败但实际有 GPU 的机型会被当成 CPU-only 并写盘 CPU；假设探测假阴性可接受。
- **timeout 封顶后仍导航 ≈「光晕已在进入动画前结束」**：超时导航时用户仍可能看见光晕叠在转场上；假设「有封顶」即可满足原话。
- **只调淡入曲线就能感知「生命感」且点完仍看得见**：不改 320ms，假设曲线变化足够可感知；未验证过冲/呼吸是否违反 mem-121/123。
- **Cached 滑中 bypass 可不伤帧**：假设「只放行已 Cached」与「同步 decode」可严格分离；未验证高密度正文图列表是否仍掉帧。

## 缺失场景

- **清理进行中又改筛选 / 清理失败中断**：复位写在 Orchestrator 成功路径还是确认时？失败回滚筛选？
- **覆盖安装后仍有旧 jniLibs 里的 QNN so**：cmake-drop 管构建，已安装包升级覆盖是否保证旧 so 清除？
- **Config 导入含 NPU 档 / MAIN_LITE / Embedding NPU**：导入后是否再 demote？与 force-main / persist CPU 谁优先？
- **openClSupported 默认 true 未探测完**：冷启动窗口可能先显示后端行再藏，或先写盘再纠正？
- **文章进场动画期间媒体 decode**：bypass 与进出场流畅硬约束冲突时缺验收标准。
- **无 Main、仅有 Lite 的设备**：删 Lite 后端侧能力全挂？缺降级/提示故事。
- **预向量化进行中改后端隐藏/写盘 CPU**：在途 batch 与 demote 竞态未描述。

## 优先级疑问

- **七项捆一批**：NPU/Lite 拆除（包体+路由）与光晕/媒体体验是否同 P0？拆不动时体验项是否允许延后？
- **cmake-drop 包体收益 vs 回归面**：大 so 删除是硬 P0，还是「路由禁用不打包」也可接受（已否决但风险未重估）？
- **光晕 all-subnav**：全站导航 gate 面极广，相对「设置行」是否过度 P0？
- **正文 Cached bypass**：相对「进视口才转圈」主诉，FirstLoad 仍 defer 后体验改善幅度是否够格同批？

## 用户故事矛盾

- **「光晕要在进入动画前结束」** vs **「timeout 后仍进页」**：后者允许光晕未结束就进页，与原需求字面冲突。
- **「有生命感的从无到有」** vs **mem-121 窄核 / mem-123 呼吸勿抬峰值**：调曲线求「生命感」易碰到抬峰值/摊 sigma 禁区。
- **「滑中立刻显示 Cached」** vs **「不得扩大掉帧」**：bypass 若触发同步 decode/主线程读盘，两故事互斥。
- **「移除 NPU 清理干净」** vs **「不能影响任何 CPU/OpenCL/LLM/embedding 逻辑」**：争用 Policy、档位枚举、测试夹具大量含 NPU 分支，删与「零影响」张力大。
- **「只留 Main」** vs **「能力管理端侧模型选项卡片移除」**：无卡片后若 Main 未部署，用户如何发现要导入模型？故事未写。

## 待解决清单（可写入 PRD 遗留）

- [ ] T1：timeout-cap 与「进入动画前光晕必须结束」字面冲突如何验收？
- [ ] T2：「生命感」曲线是否允许触碰峰值/呼吸参数，还是仅 fadeIn 幂次？
- [ ] T3：Cached bypass 的硬 perf 门槛（如滚动中 jank 不得差于基线）是否立项前写死？
- [ ] T4：仅有 Lite、无 Main 时删除后的用户可见结果？
- [ ] T5：Config 导入旧 NPU/Lite 字段与 force-main / CPU 写盘的优先级？
- [ ] T6：cmake-drop 后覆盖升级是否保证旧 so 从设备消失？
- [ ] T7：七项是否允许分批交付，还是必须同版本 1.4.7.16 全绿？
- [ ] T8：openCl 未探测完成前 UI/写盘行为？
- [ ] T9：清理失败时筛选是否已写空？是否回滚？
- [ ] T10：争用 Policy 去掉 NPU 档后，OpenCL×CPU 异档语义是否仍须单测锁死？

## 记忆回归检查

| id | 是否可能再犯 | 建议处置（待 Ask） |
|----|--------------|-------------------|
| mem-005 ImageCache 权威 | 高 — 项 7 若只认 Coil 命中会再犯 | must-fix-before-propose |
| mem-011/012 筛选与列表污染 | 高 — 项 1 复位若不碰 sections/列表 flush 会再犯 | must-fix-before-propose |
| mem-034 NPU 争用单一来源 | 高 — 拆 NPU 时易散落等价判定 | must-fix-before-propose |
| mem-076/087 ANR 降视觉 | 高 — 光晕 gate / 媒体 perf 借口降效果 | must-fix-before-propose |
| mem-070/086 chrome 单内核 | 中 — 光晕改动旁路 Physics | must-fix-before-propose |
| mem-121/123 光晕窄核与呼吸 | 高 — 「生命感」易抬峰/摊核 | must-fix-before-propose |
| mem-002/031 正文图管线 | 中 — 项 7 分叉实现 | must-fix-before-propose |
| mem-126/127 清理文案与倒计时 | 低 — 本批不改文案则不适用；若顺手改则须守 | accept-risk |
| mem-010 禁缩 prompt 换 NPU | 低 — NPU 已拆除，相关优化借口消失 | accept-risk |
| mem-129 端侧 decode 不掉档 | 中 — 拆 NPU 后若误伤 OpenCL/CPU 驻留 | must-fix-before-propose |
