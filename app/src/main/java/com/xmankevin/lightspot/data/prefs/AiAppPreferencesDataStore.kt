package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.annotation.GuardedBy
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 与 `androidx.datastore.preferences.preferencesDataStore` 单例语义一致，但持久化文件由
 * [aiAppDataPreferencesFile] 决定（`filesDir/app_ai_data/datastore/`，非 cache）。
 *
 * 说明：`datastore-preferences-android` 1.2.0 的 [androidx.datastore.preferences.preferencesDataStore]
 * **没有** `produceFile` 参数，故对 AI 数据路径需使用本委托。
 */
@Suppress("MissingJvmstatic")
fun aiAppPreferencesDataStore(
    name: String,
    corruptionHandler: ReplaceFileCorruptionHandler<Preferences>? = null,
    produceMigrations: (Context) -> List<DataMigration<Preferences>> = { listOf() },
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
): ReadOnlyProperty<Context, DataStore<Preferences>> {
    return AiAppPreferenceDataStoreSingletonDelegate(name, corruptionHandler, produceMigrations, scope)
}

private class AiAppPreferenceDataStoreSingletonDelegate(
    private val name: String,
    private val corruptionHandler: ReplaceFileCorruptionHandler<Preferences>?,
    private val produceMigrations: (Context) -> List<DataMigration<Preferences>>,
    private val scope: CoroutineScope,
) : ReadOnlyProperty<Context, DataStore<Preferences>> {

    private val lock = Any()

    @GuardedBy("lock") @Volatile private var instance: DataStore<Preferences>? = null

    override fun getValue(thisRef: Context, property: KProperty<*>): DataStore<Preferences> {
        return instance
            ?: synchronized(lock) {
                if (instance == null) {
                    val applicationContext = thisRef.applicationContext
                    instance =
                        PreferenceDataStoreFactory.create(
                            corruptionHandler = corruptionHandler,
                            migrations = produceMigrations(applicationContext),
                            scope = scope,
                        ) {
                            applicationContext.aiAppDataPreferencesFile(name)
                        }
                }
                instance!!
            }
    }
}
