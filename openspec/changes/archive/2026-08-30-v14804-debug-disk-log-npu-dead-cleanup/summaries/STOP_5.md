# STOP_5 全文 · v14804-debug-disk-log-npu-dead-cleanup

## 进度

全部 tasks 已勾。`installDebug` 已装到 PMA120。

## 完成任务

1–7 全部勾选（7 为跳过视觉）。

## 真机（4.4）

- 包：`com.xmankevin.lightspot.debug`
- `versionCode=14804` / `versionName=1.4.8.04-debug`
- `lastUpdateTime=2026-08-30 07:43:58`
- 冷启动后 `files/debug_session_logs/session-20260830-074406.log` 约 70KB（泵有行）
- 广播导出（与设置「保存」同一导出器）：会话被清空并新建小分片；`/sdcard/Download/LightSpot-session-20260830-074417.zip` 已出现
- `qnn_env.log` / `qnn_probe.log` 不存在

## 测试

- GREEN：`v14804.*` 等单测绿
- BUILD：`assembleDebug` + `installDebug` SUCCESS

## Ask 记录

- `stop5-d-1` = `more-tasks`（先补真机，先不过关）
- `stop5-gate` = `more-tasks`

真机补完后待再次过关 Ask。
