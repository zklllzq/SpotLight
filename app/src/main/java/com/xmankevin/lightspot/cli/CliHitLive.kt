package com.xmankevin.lightspot.cli

import androidx.compose.runtime.compositionLocalOf

/**
 * 当前组合子树是否还在画面上。
 * 默认留着。保活但已经不画的栏目由栏目层改成 false，命中框随即卸下。
 * 横屏右栏淡出没完时仍为 true，看得见的返回钮不会因为栏目未选中被删掉。
 */
val LocalCliHitLive = compositionLocalOf { true }
