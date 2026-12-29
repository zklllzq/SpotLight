# Memory Candidates

- [实现陷阱] 正文小图尺寸以解码像素区分内容图和图标；只按网页标注的小宽高不放大，会让标错的内容图更难看清 | source: Phase2 用户要求写方案前改需求 | confidence: high
- [实现陷阱] 5xx 或 JavaScript 空壳且无可读正文时，用户打开直接渲染原网页取全文，不出恢复提示；后台预取不得弹原网页 | source: 用户实测后改需求（不要 tip，失败就自动渲染原网页并加载全文） | confidence: high
- [边界与禁区] 文章主题收回只改这一条填充色，不改落点，也不在其它收回上加「位置差不多就别动」 | source: Phase2 用户要求写方案前改需求 | confidence: high
- [实现陷阱] JavaScript 空壳在不能渲染时必须出恢复提示，不能只剩标题 | source: Phase2 用户要求写方案前改需求 | confidence: high | status: superseded（用户实测后改为直接渲染原网页，见上一条）
- [实现陷阱] 横屏没选中的栏目不得撤掉仍在窗口里的右栏控件；左栏可以不登记，右栏残留必须继续登记 | source: Phase5 基线采集返回钮消失，来回 2 轮 | confidence: high
- [测试与验证] 采集脚本的长文字数门槛按当时屏幕高度相对长边缩小，矮视口接受露出大半的卡片；不得改产品正文来凑门槛 | source: Phase5 用户要求只改脚本 | confidence: high
