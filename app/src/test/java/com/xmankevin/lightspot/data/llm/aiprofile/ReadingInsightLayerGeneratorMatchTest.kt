package com.xmankevin.lightspot.data.llm.aiprofile

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightLayerGeneratorMatchTest {

    @Test
    fun generator_usesSharedMatchAndDoesNotCutTopicsToSix() {
        val generator = SourceGuard.read("data/llm/aiprofile/ReadingInsightLayerGenerator.kt")
        assertFalse(generator.hasCode("take(6)"))
        assertTrue(generator.hasCode("readingInsightFollowNeedles"))
        assertTrue(generator.hasCode("matchInputs"))
        assertTrue(generator.hasCode("loadReadingInsightMatchInputs("))
        assertFalse(generator.hasCode("fact.source"))
    }

    @Test
    fun emptyFacts_doNotShowSnapshotBlindSpots() {
        val derived = SourceGuard.read("data/insight/profile/ReadingInsightDerived.kt")
        assertFalse(derived.hasCode("snapshot?.blindSpots"))
        assertFalse(derived.hasCode("readingInsightDriftRows"))
        assertTrue(KotlinAst.functionTail(derived, "computeReadingInsight").hasCode("key.hasFacts"))
    }
}
