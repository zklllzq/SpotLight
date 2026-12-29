# app-cli-env-observe Specification

## Purpose
观察并驱动应用在不在前台、亮息锁屏与亮暗色；后台被杀与从后台回来必须分开写。

## Requirements

### Requirement: 环境栏可读四态

环境观察 MUST 至少报告：进程是否在前台、界面是否处于恢复态、亮屏或息屏、是否锁屏、界面是否可交互、亮色或暗色。系统栏与应用自己的前台判断不一致时 MUST 两份都写，不得只留一份。

#### Scenario: 能读到锁屏和亮暗

- **WHEN** 设备已亮屏、未锁屏、应用在前台、系统为暗色
- **THEN** 环境栏 MUST 分别写出上述各项
- **AND** MUST NOT 用「看起来正常」代替分项

### Requirement: 切后台必须走真系统行为

让应用进后台或回到前台的命令 MUST 触发真实系统切走/唤回（如回到桌面再唤起）。MUST NOT 只改内存里的前台旗标或预计算运行模式来假装切了前后台。

#### Scenario: 禁止只改内存旗标

- **WHEN** 命令要求应用进入后台
- **THEN** 系统任务与界面 MUST 表现为离开前台
- **AND** MUST NOT 仅把预计算前台旗标改成 false 后报成功

### Requirement: 冷启动与从后台回来分开写

回包 MUST 写明本次唤起是「进程已死重新打开」还是「进程还在、从后台回来」。后者 MUST NOT 写成冷启动，前者 MUST NOT 写成从后台回来。

#### Scenario: 被杀后再打开标冷启动

- **WHEN** 应用进程已被系统杀掉后再次发令唤起
- **THEN** 回包 MUST 标明冷启动为真
- **AND** MUST NOT 写成从后台回来

#### Scenario: 从桌面回来不标冷启动

- **WHEN** 应用进程仍在、用户从桌面回到应用
- **THEN** 回包 MUST 标明从后台回来
- **AND** 冷启动 MUST 为假

### Requirement: 有密码锁屏则停步

环境读到系统锁屏且需要解锁时，依赖解锁才能完成的命令 MUST 停止并写明原因。系统 MUST NOT 尝试破解、输入密码或绕过锁屏。不依赖解锁的只读环境观察 MUST 仍可返回。

#### Scenario: 锁着就不点下去

- **WHEN** 设备锁屏且命令需要打开某个页面
- **THEN** 该命令 MUST 失败并写明锁屏
- **AND** MUST NOT 继续模拟点击或滑动

#### Scenario: 锁着仍可读环境

- **WHEN** 设备锁屏且命令只读环境栏
- **THEN** 环境栏 MUST 仍能报告锁屏与亮息
- **AND** MUST NOT 因此去解锁
