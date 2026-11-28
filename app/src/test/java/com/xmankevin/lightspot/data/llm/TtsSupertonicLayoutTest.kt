package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsSupertonicLayoutTest {

    @Test
    fun `supertonic 文件清单完整时校验通过`() {
        val names = setOf(
            "config.json",
            "mnn_models/tts.json",
            "mnn_models/unicode_indexer.json",
            "mnn_models/fp16/dp.mnn",
            "mnn_models/fp16/te.mnn",
            "mnn_models/fp16/ve.mnn",
            "mnn_models/fp16/vc.mnn",
            "mnn_models/voice_styles/M1.json"
        )

        assertTrue(TtsSupertonicLayoutValidator.isValid(names))
    }

    @Test
    fun `缺少 tts_json 时校验失败`() {
        val names = setOf(
            "config.json",
            "mnn_models/unicode_indexer.json",
            "mnn_models/fp16/dp.mnn",
            "mnn_models/fp16/te.mnn",
            "mnn_models/fp16/ve.mnn",
            "mnn_models/fp16/vc.mnn",
            "mnn_models/voice_styles/M1.json"
        )

        assertFalse(TtsSupertonicLayoutValidator.isValid(names))
    }
}
