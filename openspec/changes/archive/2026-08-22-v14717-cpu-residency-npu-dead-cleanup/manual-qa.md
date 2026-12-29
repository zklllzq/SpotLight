# Manual QA — v14717-cpu-residency-npu-dead-cleanup

包名：`com.xmankevin.lightspot.debug` · 版本目标：`1.4.7.17` / `14717`

## 用例

| # | 步骤 | 期望 |
|---|------|------|
| 1 | 升级安装后看设置「后台预加载并常驻」 | 关闭；副标题「打开后 CPU 推理可预热常驻，OpenCL 不常驻。」 |
| 2 | 强制 CPU + 打开驻留，冷启动后跑摘要 | 可预载；空闲可不卸（无压力时） |
| 3 | 强制 OpenCL + 打开驻留，跑摘要后等 30–60s | 会卸载；机身应降温趋势；Power log 无 skip-unload for OpenCL |
| 4 | OpenCL + 开关开，回前台 | Feed 仍可增量刷新（不因开关误 skip） |
| 5 | AUTO 且设备有 OpenCL | 不驻留预载 |
| 6 | 回归：液态玻璃 / Tag 按压形变 | 未关 Haze、未拆形变、无 tint-only |

## Debug 验收埋点（`V14717Residency`）

仅 DEBUG：logcat + `files/inference_debug.log`。手测后：

`adb shell run-as com.xmankevin.lightspot.debug cat files/inference_debug.log | rg V14717Residency`

| event | OpenCL+开关开期望 | CPU 实际跑完+开关开+无压力期望 |
|-------|-------------------|------------------------|
| `decide` | `actualBackend` 含 opencl；`eligible=false` / `effective=false` | `actualBackend` 含 cpu；`eligible=true effective=true` |
| `preload` | OpenCL 占用中：`action=skip reason=opencl_block`；未加载时可 `force_cpu` | 未加载/已是 CPU：`action=force_cpu` |
| `task_end` | `actualBackend` 含 opencl；`skipIdleUnload=false` | `skipIdleUnload=true` |
| `idle_unload_tick` | `action=scheduled` 后 `action=unload` | `action=skip reason=cpu_residency_effective` |

口径 A：常驻跟**实际 Main backend**。另：无「始终端侧 × CPU 路径」配置需求时（`demand=false`，播客端云/TTS 不计）预热与常驻均不生效；设置副标题标红「当前无 AI 功能需要适用 CPU 运行」。


## 证据（Phase 6 填写）

- installDebug / installRelease：2026-08-22 会话；debug `lastUpdateTime=2026-08-22 01:25:59`；release `01:27:34`
- 包名 debug：`com.xmankevin.lightspot.debug` · release：`com.xmankevin.lightspot`
- `versionName` / `versionCode`：`1.4.7.17(-debug)` / `14717`
- 用户签署（2026-08-22）：驻留/释放/demand 红字/任务卡/取消 ANR/导入 tip **均 OK**
- 已知残差（待 STOP_6 Ask）：冷启动首次进「AI 能力管理」，已关的「AI 摘要」开关会闪一次开→关（默认 CLOUD_ONLY）；相关改动已按用户要求撤回，本 change 不强制修

## 手测勾选（请你真机点）

- [x] 1 升级后驻留开关默认关，副标题为新人话文案
- [x] 2 CPU + 开驻留：冷启动摘要可预载/少 warmup（盘 log `force_cpu` / `skip`）
- [x] 3 OpenCL + 开驻留：推理后会卸载（盘 log `idle_unload_tick action=unload`）
- [x] 4 OpenCL + 开关开：回前台 Feed 仍可刷新
- [x] 5 AUTO+有 OpenCL：不驻留预载
- [x] 6 玻璃/Tag 按压：未关 Haze、未拆形变、无 tint-only
