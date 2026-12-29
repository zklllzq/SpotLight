# app-cli-queue-observe Specification

## Purpose
观察前台 AI 排队是否遵守既有编排规格，标出异常，禁止另开执行通道。

## Requirements

### Requirement: 调试发令必须走现有排队

由命令触发的前台 AI 工作 MUST 经用户界面入口入队，并遵守现有前台编排：协调器、租约、端侧队列与任务路由。MUST NOT 直调端侧推理接口、MUST NOT 自开云端请求、MUST NOT 使用已拆除的剧本会话来强制端侧。

#### Scenario: 摘要必须出现在任务列表

- **WHEN** 命令经首页或文章用户入口触发一篇真实缓存文章的摘要
- **THEN** 推理任务列表 MUST 出现对应真实任务记录
- **AND** MUST NOT 在列表外另跑一条看不见的推理

#### Scenario: 禁止强制端侧旁路

- **WHEN** 调试命令触发任一前台 AI 能力
- **THEN** 系统 MUST NOT 因「正在自动化」而强制端侧或改分流
- **AND** 分流与档位 MUST 仍等于用户在设置里看到的值

### Requirement: 排队观察对照编排规格

排队观察 MUST 给出该命令窗口内的任务时间线：入队、等依赖、等租约、真正执行、结束。MUST 对照 `ai-task-orchestration` 标出异常（同车道抢跑、未拿租约就执行、依赖未结束就开跑、端侧同时两路生成等）。

#### Scenario: 同车道第二任务应排队

- **WHEN** 云端车道已有任务在跑，命令再触发同车道另一任务
- **THEN** 排队观察 MUST 显示后者在排队
- **AND** 若后者已开始云端请求，MUST 将该窗标为排队异常

### Requirement: 速览走首页批量入口

测试 AI 速览 MUST 走首页批量调度入口。MUST NOT 为自动化改文章菜单项的含义或新增菜单专用生成通道。

#### Scenario: 不改文章菜单

- **WHEN** 命令要求生成速览
- **THEN** 必须打到首页批量那条用户路径
- **AND** 文章菜单 MUST 仍只读已有结果，不得被改成生成入口
