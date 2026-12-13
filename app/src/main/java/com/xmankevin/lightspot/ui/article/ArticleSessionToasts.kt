package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.llm.translate.isPdfTranslationNotice

/** 文章会话发出的翻译 / 语种 / PDF 翻译提示：由内页展示，首页通用通道跳过。 */
internal fun isTranslationOrLanguageToast(msg: String): Boolean =
    isPdfTranslationNotice(msg) ||
        msg == "正在翻译，请稍后" || msg == "已完成翻译" ||
        msg == "当前内容语言与系统语言一致" || msg == "翻译失败" ||
        msg == "请先在设置中部署翻译模型" ||
        msg.startsWith("翻译模型已部署但加载失败")

/** PDF 翻译提示每次触发都要弹出，同一句也不去重。 */
internal fun isRepeatableArticleToast(msg: String): Boolean = isPdfTranslationNotice(msg)
