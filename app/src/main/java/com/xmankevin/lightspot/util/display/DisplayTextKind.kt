package com.xmankevin.lightspot.util.display
/**
 * 展示层文案类别，决定句末标点等后处理规则。
 */
enum class DisplayTextKind {
    /** 标题：去句末句号 */
    Title,
    /** 按钮：去句末句号 */
    Button,
    /** 标签：去句末句号 */
    Tag,
    /** Toast：去句末句号 */
    Toast,
    /** 副标题 / 组标签 */
    Subtitle,
    /** 描述、摘要预览 */
    Description,
    /** 正文、多段叙述 */
    Body,
    /** 单段正文 */
    Paragraph,
    /** 代码块：跳过格式化 */
    Code,
    /** 原样展示（时间、路径、用户输入等） */
    Raw,
}
