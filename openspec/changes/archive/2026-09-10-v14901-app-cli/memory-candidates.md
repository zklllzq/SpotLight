# Memory Candidates

- [实现陷阱] CLI 多步必须打到真实命中点（DOWN 按住再 UP），禁止只写路由/开关终态；按住等待不得堵主线程 | scene: cli-finger-tap | source: Phase5 | confidence: high
- [实现陷阱] 已在目标页/目标开关态也必须重放按压；已在前台禁止再起 CliWarmActivity，否则动画在暂停窗口播完用户只看到终态 | scene: cli-visible-gesture | source: Phase5 | confidence: high
- [实现陷阱] 开关命令只朝 --enabled 拨一次；已在目标态不得先拨反再拨回 | scene: cli-switch-once | source: Phase5 | confidence: high

