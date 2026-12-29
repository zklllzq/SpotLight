## ADDED Requirements

### Requirement: 仓库到磁盘缓存的同步 warm

图片仓库命中时，系统 SHALL 在展示前同步完成磁盘缓存 warm 并登记命中标记，使展示层禁网判定与仓库真实内容一致；backfill 类任务 SHALL 先查命中再决定是否联网下载。

#### Scenario: backfill 不重复下载

- **WHEN** 封面 backfill 任务处理某 URL 且仓库已存在该字节
- **THEN** 直接登记命中并 warm，不发起下载
