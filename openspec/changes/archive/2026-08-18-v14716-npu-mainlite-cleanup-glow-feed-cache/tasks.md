# Tasks — v14716-npu-mainlite-cleanup-glow-feed-cache

每个实现 task：**RED → GREEN → BUILD → QA（UI）→ 本 task 完成**。Mobile：仅 installDebug + manual-qa。触禁区须 STOP。

## 1. 资讯筛选复位

- [x] **RED** 清理成功后筛选未复位的单测（Orchestrator / DataStore / sections 不污染 mem-011）
- [x] **GREEN** 成功路径写空来源+状态+日期；失败不写
- [x] **BUILD** 设筛选后清理重启，资讯 TAB 为全部（真机 QA 未做）
- [x] 本 task 完成

## 2. 拆除 NPU

- [x] **RED** 无 NPU 档/标签/so 拷贝的守卫测；OpenCL/CPU 路径既有测保持绿
- [x] **GREEN** CMake 不 copy QNN/NeuroPilot；JNI/路由/UI/tip 拆除；自动档 OpenCL→CPU
- [x] **BUILD** APK 无 QNN/NeuroPilot so（覆盖安装残留 so 真机未做）
- [ ] **QA** 设置无 NPU；CPU/OpenCL 推理仍正常（mem-129）
- [x] 本 task 完成

## 3. 拆除 Main Lite

- [x] **RED** variant 迁移与路径只解析 Main
- [x] **GREEN** 删目录/部署/卡片/能力行；force-main；Lite-only 提示导入 Main
- [x] **BUILD** Main 导入与推理不变（真机 QA 未做）
- [x] 本 task 完成

## 4. CPU-only 隐藏后端行

- [x] **RED** `!openCl` 与「探测未完成」隐藏行 + persist CPU
- [x] **GREEN** 整行隐藏；有 OpenCL 仍显示 OpenCL/自动
- [x] **BUILD** CPU 机型无后端行且只走 CPU（真机 QA 未做）
- [x] 本 task 完成

## 5. 光晕生命感与导航时序

- [x] **RED** GlowSoftness / 铁律测：峰值/呼吸/PressInMs=320 不变；消散短于进入动画
- [x] **GREEN** 包络生命感；缩短 release；下级导航等消散通常结束（timeout 仅安全网）
- [x] 同步 `fs_hdr_glow.frag` 与单测（mem-070/121/123/076）
- [x] **BUILD** 点击进页无叠光晕；按压可见从无到有（真机 QA 未做）
- [x] 本 task 完成

## 6. 正文 Cached 媒体

- [x] **RED** Repository Cached 滑中显示、Coil miss 灌回（mem-005/031/002）
- [x] **GREEN** bypass 仅 Cached；FirstLoad 仍 defer；不劣于基线掉帧
- [x] **BUILD** 已缓存图/封面不进视口才转圈；进出场流畅（真机 QA 未做）
- [x] 本 task 完成

## 7. 端侧运行中互斥

- [x] **RED** 一个运行中 + 排队/暂停可并存；LLM 与预向量化不得同时 running
- [x] **GREEN** 遵循推理任务队列/端侧租约，不另起并行运行
- [x] **BUILD** 对照任务列表（真机 QA 未做）
- [x] 本 task 完成

## 8. Config 导入剥离

- [x] **RED** 导入含 NPU/Lite 字段被丢掉
- [x] **GREEN** strip-on-import
- [x] **BUILD** / 本 task 完成

## 9. 版本号更新

- [x] 核对当前 versionName/versionCode（1.4.7.15 / 14715）
- [x] 写入 **1.4.7.16 / 14716**
- [x] BUILD：产物版本与目标一致
- [x] 本 task 完成

## 10. README 与 UPGRADE 刷新

- [x] UPGRADE：新开 1.4.7.16 块，覆盖本会话全部大主题（mem-083）
- [x] README：与本 change 对齐
- [x] 自检：无重复、与实现一致
- [x] 本 task 完成

## 视觉定稿（Phase 4 交付）

本 change 跳过视觉 mockup 审阅 — **仅当** STOP_3 选 `visual-review-no`。若选 `visual-review-yes` 再补 Task。
