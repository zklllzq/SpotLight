package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder

/** 重挂首帧 bootstrap holders（进程级，收编原私有 object）。 */
internal val readLaterAllEntriesHolder =
    RotationBootstrapHolder<Map<String, ReadLaterEntry>>(emptyMap())
internal val readLaterFavoriteLinksHolder =
    RotationBootstrapHolder<Set<String>>(emptySet())

/** followSlice 进程级缓存（可空，不用 RotationBootstrapHolder）。 */
internal object ReadLaterFollowSliceBootstrap {
    @Volatile
    var lastValue: FollowMatchSlice? = null
}
