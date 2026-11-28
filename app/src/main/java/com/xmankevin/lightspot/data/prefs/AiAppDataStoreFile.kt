package com.xmankevin.lightspot.data.prefs

import android.content.Context
import java.io.File

/**
 * 1.4.0 起 AI 生成结果的 Preferences DataStore 文件路径：
 * 位于 [Context.getFilesDir]/`app_ai_data/datastore/`，**不是** [Context.getCacheDir]。
 * 系统「清除缓存」不会删除此处；仅「清除数据」会随应用数据一并清除。
 *
 * 首次访问时若存在旧路径 `filesDir/datastore/<name>.preferences_pb`，则复制到新目录并删除旧文件，避免用户升级后丢数据。
 */
internal fun Context.aiAppDataPreferencesFile(name: String): File {
    val dir = File(filesDir, "app_ai_data/datastore").apply { mkdirs() }
    val target = File(dir, "$name.preferences_pb")
    if (target.exists()) return target
    val legacy = File(filesDir, "datastore/$name.preferences_pb")
    if (legacy.exists()) {
        runCatching {
            legacy.copyTo(target, overwrite = false)
        }.onSuccess {
            runCatching { legacy.delete() }
        }
    }
    return target
}
