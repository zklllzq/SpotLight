# STOP_6 全文 · v14804-debug-disk-log-npu-dead-cleanup

## 阶段

Phase 6 交付验收。用户已选 `fix-defects`，本轮已按决策改完。助手不能宣布可收尾。

## 决策（已写入 state）

| 点 | 选择 |
|---|---|
| stop6-d-1 | 不影响 CPU/OpenCL、不影响后续 MNN 升级 → 删干净 JNI NPU setter |
| stop6-d-2 | `fix-now`：杀进程再开也能继续抓 log |
| stop6-d-3 | `keep-all`：设置页 UI + vocab 都留下 |
| stop6-d-4 | 不打进安装包，移除随包逻辑和开关 |
| stop6-d-5 | 不影响 CPU/OpenCL/MNN 升级 → 删掉 Router 对废掉 NPU API 的调用 |
| stop6-gate | `fix-defects` |

## 单测

`V14804LogAndSessionGuardTest` / `V14804NpuDeadPathGuardTest`：**BUILD SUCCESSFUL**（修后重跑）。

## 真机包

- Debug：`com.xmankevin.lightspot.debug` / `1.4.8.04-debug`
- Release：`com.xmankevin.lightspot` / `1.4.8.04` / `lastUpdateTime=2026-08-30 15:52:07`
- Debug 已过：冷启动会话仓、泵有行、保存 zip 后清空、短 toast、任务历史还在、无新 qnn 文件、按压玻璃还在、OpenCL/CPU 能加载
- Release 已过：无调试卡（用户）；无会话仓 / 无新 qnn（log）；OpenCL/CPU 能加载（用户 16:00）

## 门禁三项（STOP_6）

1. 真机验证：Debug + Release 表内项已勾完
2. 无 BUG：L1/L2/L4/L5 已按决策修；L3 按 keep-all 留下
3. 无新增修改需求：用户 `user-verified-ok`（2026-08-30 16:00）

## 过关

`stop6-gate=user-verified-ok`。STOP_6 已过。未写「进入 Phase 7」不得开收尾。
