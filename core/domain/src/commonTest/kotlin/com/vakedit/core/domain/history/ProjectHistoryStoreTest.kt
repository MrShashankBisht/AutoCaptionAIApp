package com.vakedit.core.domain.history

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProjectHistoryStoreTest {

    private fun sampleProject(title: String = "Draft 0"): VideoProject = VideoProject(
        id = "proj_1",
        title = title,
        createdAtEpochMs = 1_000L,
        updatedAtEpochMs = 1_000L,
        aspectRatio = AspectRatio.RATIO_9_16,
        clips = listOf(
            VideoClip(
                id = "clip_1",
                sourceUri = "file:///demo/lighthouse.mp4",
                sourceDurationMs = 10_000L
            )
        )
    )

    @Test
    fun `initial state cannot undo or redo and is clean`() {
        val store = ProjectHistoryStore(sampleProject())
        val snapshot = store.state.value
        assertFalse(snapshot.canUndo)
        assertFalse(snapshot.canRedo)
        assertFalse(snapshot.isDirty)
        assertEquals(0, snapshot.undoCount)
        assertEquals(0, snapshot.redoCount)
    }

    @Test
    fun `commit undo redo and redo clearing work accurately`() {
        val p0 = sampleProject("Step 0")
        val p1 = p0.copy(title = "Step 1")
        val p2 = p0.copy(title = "Step 2")
        val pBranch = p0.copy(title = "Branch")

        val store = ProjectHistoryStore(p0)
        store.commit(p1)
        store.commit(p2)

        assertEquals("Step 2", store.currentProject.title)
        assertEquals(2, store.state.value.undoCount)
        assertTrue(store.state.value.isDirty)

        assertTrue(store.undo())
        assertEquals("Step 1", store.currentProject.title)
        assertTrue(store.state.value.canRedo)

        assertTrue(store.undo())
        assertEquals("Step 0", store.currentProject.title)
        assertFalse(store.state.value.canUndo)
        assertFalse(store.state.value.isDirty)

        assertTrue(store.redo())
        assertEquals("Step 1", store.currentProject.title)

        // Committing a new branch clears redo stack
        store.commit(pBranch)
        assertFalse(store.state.value.canRedo)
        assertEquals(0, store.state.value.redoCount)
        assertEquals("Branch", store.currentProject.title)
    }

    @Test
    fun `identical commit is ignored without consuming undo slots`() {
        val p0 = sampleProject("Same")
        val store = ProjectHistoryStore(p0)
        store.commit(p0)
        assertFalse(store.state.value.canUndo)
        assertEquals(0, store.state.value.undoCount)
    }

    @Test
    fun `history stack enforces 30 step maximum bound`() {
        val initial = sampleProject("Step 0")
        val store = ProjectHistoryStore(initial)

        for (step in 1..35) {
            store.commit(initial.copy(title = "Step $step"))
        }

        assertEquals("Step 35", store.currentProject.title)
        assertEquals(30, store.state.value.undoCount)

        var undoSteps = 0
        while (store.undo()) {
            undoSteps++
        }
        assertEquals(30, undoSteps)
        assertEquals("Step 5", store.currentProject.title)
        assertFalse(store.undo())
    }

    @Test
    fun `preview updates live state without creating extra undo steps`() {
        val p0 = sampleProject("Initial")
        val store = ProjectHistoryStore(p0)

        store.preview(p0.copy(title = "Drag 1"))
        store.preview(p0.copy(title = "Drag 2"))
        assertEquals("Drag 2", store.currentProject.title)
        assertFalse(store.state.value.canUndo)
        assertTrue(store.state.value.isDirty)

        store.commit(p0.copy(title = "Final"))
        assertEquals(1, store.state.value.undoCount)

        assertTrue(store.undo())
        assertEquals("Initial", store.currentProject.title)
    }

    @Test
    fun `discardPreview restores last committed snapshot and markSaved clears dirty`() {
        val p0 = sampleProject("Initial")
        val store = ProjectHistoryStore(p0)
        store.commit(p0.copy(title = "Committed"))
        store.markSaved()
        assertFalse(store.state.value.isDirty)

        store.preview(p0.copy(title = "Transient"))
        assertTrue(store.state.value.isDirty)

        store.discardPreview()
        assertEquals("Committed", store.currentProject.title)
        assertFalse(store.state.value.isDirty)
    }
}
