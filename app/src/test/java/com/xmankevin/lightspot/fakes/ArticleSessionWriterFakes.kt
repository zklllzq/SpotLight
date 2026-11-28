package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import com.xmankevin.lightspot.data.article.ArticleSessionUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** 测试用：把本地 MutableStateFlow 包成会话写入口，断言仍可直接读原 flow。 */
fun MutableStateFlow<ArticleSessionUiState>.asSessionWriter(): ArticleSessionStateWriter =
    object : ArticleSessionStateWriter {
        override val value: ArticleSessionUiState get() = this@asSessionWriter.value
        override fun update(transform: (ArticleSessionUiState) -> ArticleSessionUiState) = this@asSessionWriter.update(transform)
    }
