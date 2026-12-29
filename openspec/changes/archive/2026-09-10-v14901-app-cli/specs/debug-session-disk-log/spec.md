## ADDED Requirements

### Requirement: 保存近期日志可经命令目录触发

调试包「保存近期 log」MUST 可经命令目录触发，并遵守本规格既有规则：近 24 小时分片、写入系统下载、SHA 复核后才清空会话仓、不删推理历史与资讯/图片缓存。MUST NOT 为命令通道另做一套不校验的导出。

#### Scenario: 命令保存与设置页同一套规则

- **WHEN** 调试命令触发保存近期日志
- **THEN** MUST 使用与设置页保存按钮相同的打包、SHA 与清空规则
- **AND** SHA 不匹配时 MUST NOT 删除会话文件
