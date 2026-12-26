package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastGeneratingReconcileGuardTest {

    @Test
    fun podcastViewModel_reconcileUsesInterruptedSnapshotPolicy() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastViewModel.kt",
        ).readCode()
        val body = KotlinAst.functionTail(source, "reconcileStaleGeneratingEntries")
        assertTrue(body.hasCode("PodcastGeneratingReconcilePolicy.decide"))
        assertTrue(body.hasCode("interruptedTasks.getList"))
        assertFalse(body.hasCode("GENERATING_COORDINATOR_GRACE_MS"))
    }

    @Test
    fun generatePodcast_clearsInterruptedSnapshotBeforeRun() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/PodcastViewModel.kt",
        ).readCode()
        val body = KotlinAst.functionTail(source, "generatePodcast")
        assertTrue(body.hasCode("interruptedTasks.removeByTaskId"))
    }
}
