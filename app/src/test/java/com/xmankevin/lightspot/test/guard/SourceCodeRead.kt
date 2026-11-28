package com.xmankevin.lightspot.test.guard

import java.io.File

/** 守卫读源默认入口：`.kt` 去注释（见 [KotlinAst.codeOnly]），其它文件原样。锁注释 / KDoc 约定时显式 `readText()`。 */
fun File.readCode(): String = KotlinAst.codeOnly(this)
