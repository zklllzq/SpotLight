# Manual QA — v14804-debug-disk-log-npu-dead-cleanup

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| Debug 冷启动落盘 | 装 debug，冷启动 | 私有目录有会话文件；Download 无持续镜像 | 2026-08-30 用户冷启动后见 `session-20260830-150652.log` | 通过 |
| 泵有行 | 冷启动后看会话文件 | 含非推理 tag 的本进程行 | 该文件含 Zygote / 进程创建等 logcat 行 | 通过 |
| 保存成功 | 调试卡「保存」 | Downloads 有 zip；SHA 对得上后本机会话被清 | `LightSpot-session-20260830-150801.zip`（35 份）；本机旧分片已清 | 通过 |
| 保存结果 toast | 点保存 | 卡内无结果句；短 toast 含 `Download/` + zip 名 | 用户 15:11 确认「已测试，正确」 | 通过 |
| 保存失败不清 | 模拟写坏/SHA 不对 | 会话文件还在；有失败提示 | 单测锁 SHA 对不上不清；真机未模拟写坏 | 单测覆盖 |
| 广播同套 | 发原导出广播 | 同样 zip+SHA+清空 | 与按钮同一导出器；真机未另发广播 | 未另测 |
| 清空范围 | 保存成功后看任务历史 | 任务执行 log 还在 | 用户确认「推理任务历史还在」 | 通过 |
| Release | 装 release | 无会话仓、无调试卡；无 qnn 新文件 | 2026-08-30 `com.xmankevin.lightspot` `1.4.8.04` `lastUpdateTime=15:52:07`；用户确认无调试卡；log 无会话仓/无新 qnn；用户确认 OpenCL/CPU 能加载 | 通过 |
| NPU 空手续 | 冷启动 filesDir | 无新 qnn_env/qnn_probe | 2026-08-30 用户再冷启动后 find 无 qnn/neuropilot/npu/probe.log | 通过 |
| OpenCL/CPU | 端侧加载 | 与拆前一致可跑 | OpenCL 能加载并出结果；一次「收藏一句话」空 JSON 失败后重试成功；CPU 主题分类成功 | 加载通过；空输出另记 |
| 玻璃未降 | 按压标签/按钮 | 仍有 blur+形变（mem-076） | 用户确认「玻璃还在」 | 通过 |
