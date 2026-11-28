package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeProvider
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRegistry
@RunWith(RobolectricTestRunner::class)
class ForegroundWorkResumeRegistryTest {

    private var profileResumeCalled = false

    @Before
    fun setUp() {
        ForegroundWorkResumeRegistry.clearForTest()
        profileResumeCalled = false
        ForegroundWorkResumeRegistry.register(
            object : ForegroundWorkResumeProvider {
                override val slot = ForegroundWorkSlot.HomeAiProfile
                override suspend fun hasPendingWork(): Boolean = true
                override suspend fun resumePendingAfterBlockingWork(reason: String) {
                    profileResumeCalled = true
                }
            },
        )
    }

    @After
    fun tearDown() {
        ForegroundWorkResumeRegistry.clearForTest()
    }

    @Test
    fun resumeAllAfterBlockingWork_invokesRegisteredProviders() = runTest {
        ForegroundWorkResumeRegistry.resumeAllAfterBlockingWork("test")
        assertTrue(profileResumeCalled)
    }

    @Test
    fun aiProfileScheduler_hasPendingWork_reflectsPendingBeforeRun() {
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = ForegroundTaskExecutor(InferenceTaskCoordinator(historyStore = null)),
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { true },
            scopeProvider = { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined) },
        )
        assertFalse(scheduler.hasPendingWork())
        scheduler.enqueueAiProfileRefreshInternalForTest(AiProfileRefreshTrigger.IncrementalReadingFacts)
        assertTrue(scheduler.hasPendingWork())
    }
}
