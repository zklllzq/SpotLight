# STOP_3 全文 · v14804-debug-disk-log-npu-dead-cleanup

## Proposal 要点

Debug 会话仓 + 泵必达 + zip（24h、暂停写、SHA 对上才清空）+ 设置/广播同一套；NPU 先清单再拆、拆不完不发；变体收口；1.4.8.04；文档三主题。

## Specs / Tasks

- Specs：`debug-session-disk-log`（新，4 条）+ `on-device-mnn-inference`（改，3 条 ADDED）
- Tasks：7 组（NPU / 变体 / 仓与泵 / zip / 版本 / 文档 / 视觉待 Ask）

## surface / 视觉

- surface：`android-native`
- 视觉预览：未选（STOP_3 Ask）
- 版本：1.4.8.03/14803 → **1.4.8.04/14804**

## 已锁定 must-fix

文案「保存近期 log」套；adb 同 zip 且成功后清空；泵必达；成功=写完且 SHA 对读；NPU 清单后拆完才发；zip 暂停写+mtime+保护源。

## change 路径

`openspec/changes/v14804-debug-disk-log-npu-dead-cleanup/`

规划 artifact 已齐（`openspec status` isComplete=true）。过关后进审计。
