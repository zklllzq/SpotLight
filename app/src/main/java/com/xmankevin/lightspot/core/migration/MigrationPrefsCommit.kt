package com.xmankevin.lightspot.core.migration

import android.content.SharedPreferences

/**
 * 迁移完成标记必须在返回前落到磁盘。若改用 [SharedPreferences.Editor.apply]，
 * 进程在后台刷盘前被杀会重跑同一步。
 */
@Suppress("ApplySharedPref")
internal fun SharedPreferences.Editor.commitMigrationWatermark(): Boolean = commit()
