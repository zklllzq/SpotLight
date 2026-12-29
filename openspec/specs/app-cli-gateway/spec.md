# app-cli-gateway Specification

## Purpose
调试包命令总线：电脑发令、进程内收件、正式版隔离，并拆除旧自动化剧本。

## Requirements

### Requirement: 仅调试包监听命令

调试构建 MUST 在应用进程内提供一条本机命令通道，供宿主机上的控制脚本与项目技能调用。正式构建 MUST NOT 打包该通道、MUST NOT 导出监听、MUST NOT 在启动时打开该套接字。

#### Scenario: 调试包可发令

- **WHEN** 调试包进程已启动且通道就绪
- **THEN** 宿主机控制脚本 MUST 能对已登记命令得到结构化回包
- **AND** 回包 MUST 含命令结果栏与观察栏（可为空但字段 MUST 存在）

#### Scenario: 正式包无通道

- **WHEN** 正式包进程启动
- **THEN** MUST NOT 创建该命令套接字
- **AND** MUST NOT 出现仅调试用的唤起页入口

### Requirement: 冷启动先等到能点再执行

进程刚起来时，命令通道 MUST 等到首页可交互且当前页面逻辑已接上，才执行收件箱里的命令。毛玻璃是否采好 MUST NOT 挡住发令。超时 MUST 失败并写清原因，MUST NOT 空跑成功。

#### Scenario: 首页能点后才执行收件箱

- **WHEN** 调试包冷启动且收件箱已有一条导航命令
- **THEN** 该命令 MUST 在首页可点且页面逻辑已接上之后才执行
- **AND** MUST NOT 因毛玻璃观察仍为空而拒绝执行

#### Scenario: 超时写清失败

- **WHEN** 超过约定等待仍未达到可点状态
- **THEN** 该命令 MUST 失败
- **AND** 回包 MUST 写明未就绪项，不得报成功

### Requirement: 拆除旧自动化剧本

调试包 MUST NOT 再提供进程内 AI 剧本入口（启动项、广播、脚本、偏好键、强制端侧、停预计算钩子）。原调试广播中的朗读、推理打包、按链接开文 MUST 迁入命令目录后才能保留。

#### Scenario: 旧启动项失效

- **WHEN** 调试包收到旧自动化启动意图或广播
- **THEN** MUST NOT 再跑旧剧本
- **AND** MUST 以明确失败或忽略结束，不得静默改分流

#### Scenario: 朗读与开文走目录

- **WHEN** 调试需要朗读、打包推理日志或按链接开文
- **THEN** MUST 走命令目录中的对应命令
- **AND** MUST NOT 依赖已删除的旧接收器类名作为唯一入口

### Requirement: 破坏性命令须确认

会删除用户数据或不可恢复内容的命令 MUST 要求显式确认参数；未确认 MUST 拒绝执行。确认文案 MUST 与产品内对应确认框语义一致，MUST NOT 改短或改软。

#### Scenario: 未确认拒绝清理

- **WHEN** 调用清理类命令且未带确认
- **THEN** 命令 MUST 失败
- **AND** MUST NOT 改写任何持久化存储
