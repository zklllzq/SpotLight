package com.xmankevin.lightspot.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class VolcEngineTtsApiUrlBuilderTest {

    @Test
    fun `无 query 时追加 resource_id`() {
        val actual = VolcEngineTtsWsUrl.upsertResourceIdForUrl(
            baseUrl = "wss://openspeech.bytedance.com/api/v3/sami/podcasttts",
            resourceId = "volc.service_type.10050"
        )

        assertEquals(
            "wss://openspeech.bytedance.com/api/v3/sami/podcasttts?resource_id=volc.service_type.10050&resourceId=volc.service_type.10050",
            actual
        )
    }

    @Test
    fun `已有空 resource_id 时应被替换为非空`() {
        val actual = VolcEngineTtsWsUrl.upsertResourceIdForUrl(
            baseUrl = "wss://openspeech.bytedance.com/api/v3/sami/podcasttts?resource_id=&foo=bar",
            resourceId = "volc.service_type.10050"
        )

        assertEquals(
            "wss://openspeech.bytedance.com/api/v3/sami/podcasttts?foo=bar&resource_id=volc.service_type.10050&resourceId=volc.service_type.10050",
            actual
        )
    }

    @Test
    fun `已有多个 resource_id 时仅保留最终非空一个`() {
        val actual = VolcEngineTtsWsUrl.upsertResourceIdForUrl(
            baseUrl = "wss://openspeech.bytedance.com/api/v3/sami/podcasttts?resource_id=&a=1&resource_id=old",
            resourceId = "volc.service_type.10050"
        )

        assertEquals(
            "wss://openspeech.bytedance.com/api/v3/sami/podcasttts?a=1&resource_id=volc.service_type.10050&resourceId=volc.service_type.10050",
            actual
        )
    }
}
