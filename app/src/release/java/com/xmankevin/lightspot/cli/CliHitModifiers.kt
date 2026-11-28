package com.xmankevin.lightspot.cli

import androidx.compose.ui.Modifier

/** 正式包无命令行套接字，命中框登记全部为空操作；签名须与 `src/debug` 同名文件一致。 */
@Suppress("NOTHING_TO_INLINE")
inline fun Modifier.cliChromeOcclusion(@Suppress("UNUSED_PARAMETER") role: String): Modifier = this

@Suppress("NOTHING_TO_INLINE")
inline fun Modifier.cliListViewport(@Suppress("UNUSED_PARAMETER") surface: String): Modifier = this

@Suppress("NOTHING_TO_INLINE")
inline fun Modifier.cliHitIf(
    @Suppress("UNUSED_PARAMETER") id: String?,
    @Suppress("UNUSED_PARAMETER") layer: String = "default",
): Modifier = this

@Suppress("NOTHING_TO_INLINE")
inline fun Modifier.cliHit(
    @Suppress("UNUSED_PARAMETER") id: String,
    @Suppress("UNUSED_PARAMETER") layer: String = "default",
): Modifier = this
