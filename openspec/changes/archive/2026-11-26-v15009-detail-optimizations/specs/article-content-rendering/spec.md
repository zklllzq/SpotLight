## ADDED Requirements

### Requirement: 正文超长图不得把缩小结果当成成图

正文里的超级长图 MUST 以能看清的清晰度显示。系统 MUST NOT 把按栏宽缩小到无法辨认的结果当成这张图的成图。动图、全屏查看和表格里的超长图适用同一条。系统 MUST NOT 为此新增模糊采样层或高动态绘制层。

#### Scenario: 订阅正文里的长图

- **WHEN** 用户从订阅打开一篇正文，其中有一张超级长图
- **THEN** 显示出来的图 MUST 清楚到能看
- **AND** MUST NOT 只是一张被放大的小图
