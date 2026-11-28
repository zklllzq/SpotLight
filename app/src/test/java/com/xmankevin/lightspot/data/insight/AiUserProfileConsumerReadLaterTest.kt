package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.useExtraFollowAndNiForReadLater
class AiUserProfileConsumerReadLaterTest {

    @Test
    fun useExtraFollowAndNiForReadLater_falseWhenProfilePersisted() {
        val profile = AiUserProfile(readerSummary = "读者", generatedAtMillis = 1L)
        assertFalse(profile.useExtraFollowAndNiForReadLater())
    }

    @Test
    fun useExtraFollowAndNiForReadLater_trueWhenNoProfile() {
        assertTrue(null.useExtraFollowAndNiForReadLater())
        assertTrue(AiUserProfile().useExtraFollowAndNiForReadLater())
    }
}
