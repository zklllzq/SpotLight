package com.xmankevin.lightspot.core.migration

/**
 * 1.5.0.15 有存储变化：展示文案格式化升到第 3 版，英文引号、连字符、`&` 两侧的词间空格不再被删。
 * 覆盖安装 15014→15015 时，旧版格式化写下的资讯卡标题、正文块、译文块三类展示副本在品牌页按脏检重写，
 * 只挑 formatter 版本不对或原文指纹变了的；缺失的副本不算脏，进页时再按条生成。
 */
object LightSpotV15015Migration {
    const val DCS_SIDECARS_STEP_ID = "dcs_sidecars_v15015"
    const val DCS_WATERMARK_KEY = "dcs_formatter_v3_refreshed"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 15015,
        changes = listOf(
            MigrationStepDescriptor(DCS_SIDECARS_STEP_ID, 15015, affectedStores = listOf("dcs")),
        ),
    )
}
