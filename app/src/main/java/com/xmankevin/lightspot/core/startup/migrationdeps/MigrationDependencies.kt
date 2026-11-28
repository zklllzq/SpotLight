package com.xmankevin.lightspot.core.startup.migrationdeps

import com.xmankevin.lightspot.core.startup.bootstrap.BootstrapStores

/**
 * 启动第二层：仅依赖 [BootstrapStores]，供 inspect/execute/validate/cleanup 使用。
 */
interface MigrationDependencies {
    val bootstrap: BootstrapStores
}

class LightSpotMigrationDependencies(
    override val bootstrap: BootstrapStores,
) : MigrationDependencies
