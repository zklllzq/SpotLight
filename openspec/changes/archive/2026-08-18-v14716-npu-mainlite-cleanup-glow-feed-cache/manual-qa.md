# manual-qa — v14716

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| 筛选复位 | 设来源/状态/日期非全部 → 清资讯缓存成功重启 | 三筛均为全部 | | pending |
| 清理失败 | 模拟失败（若可） | 筛选不变 | | pending |
| 无 NPU | 打开 AI 能力 / 预向量化 | 无 NPU 选项与 tip | | pending |
| CPU/OpenCL | 有 OpenCL 机型跑端侧 | 仅 CPU/OpenCL，功能正常 | | pending |
| CPU-only | 无 OpenCL 机型 | 后端两行隐藏，只走 CPU | | pending |
| Main Lite | 升级后设置 | 无 Lite 卡片；仅 Main | | pending |
| Lite-only | 仅 Lite 用户升级 | 提示导入 Main，端侧不可用 | | pending |
| 光晕导航 | 点设置/文章等下级 | 进页前消散通常结束 | | pending |
| 光晕淡入 | 短按按钮/标签 | 从无到有有生命感 | | pending |
| 正文缓存 | 已看过图的文章滑过媒体 | 不进视口才转圈；滑动不更卡 | | pending |
| 队列 | 端侧任务+预向量化 | 同时只有一个运行中；可有排队/暂停 | | pending |
| 导入 | 导入含 NPU/Lite 的旧配置 | 字段被丢，不走 NPU/Lite | | pending |
