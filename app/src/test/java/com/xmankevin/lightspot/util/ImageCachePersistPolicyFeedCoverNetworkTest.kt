package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCachePersistPolicyFeedCoverNetworkTest {

    @Test
    fun disableNetwork_whenRepositoryOrCoilWarmed() {
        assertTrue(
            ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
                repositoryCached = true,
                coilWarmedFromRepository = false,
            ),
        )
        assertTrue(
            ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
                repositoryCached = false,
                coilWarmedFromRepository = true,
            ),
        )
        assertFalse(
            ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
                repositoryCached = false,
                coilWarmedFromRepository = false,
            ),
        )
    }

    @Test
    fun disableNetwork_whileRepositoryCheckPending() {
        // v14810 QA：检查 pending 期禁网（Coil 盘/内存仍可读），完成后未命中才放行网络
        assertTrue(
            ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
                repositoryCached = false,
                coilWarmedFromRepository = false,
                repositoryCheckPending = true,
            ),
        )
        assertFalse(
            ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
                repositoryCached = false,
                coilWarmedFromRepository = false,
                repositoryCheckPending = false,
            ),
        )
    }
}
