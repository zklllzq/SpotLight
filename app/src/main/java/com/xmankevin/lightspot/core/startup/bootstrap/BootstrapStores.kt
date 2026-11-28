package com.xmankevin.lightspot.core.startup.bootstrap

import android.content.Context
import com.xmankevin.lightspot.core.migration.MigrationVersionStore
import com.xmankevin.lightspot.core.migration.StorageReleaseCatalog

/**
 * 启动第一层：只暴露 Context、迁移状态存储、catalog 与裸句柄。
 * 禁止 import DeferredRuntime，禁止 launch / collect / 写旧版本键。
 */
interface BootstrapStores {
    val appContext: Context
    val migrationVersionStore: MigrationVersionStore?
    val storageCatalogIds: Set<String>
}

class LightSpotBootstrapStores(
    override val appContext: Context,
    override val migrationVersionStore: MigrationVersionStore? = null,
) : BootstrapStores {
    override val storageCatalogIds: Set<String> = StorageReleaseCatalog.ids()
}
