package com.vakedit.core.domain.history

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Immutable snapshot exposed by [ProjectHistoryStore].
 */
data class EditorSnapshot(
    val project: VideoProject,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val undoCount: Int,
    val redoCount: Int,
    val isDirty: Boolean
)

/**
 * Reactive Undo/Redo command stack backed by a bounded [ArrayDeque] (default 30 steps).
 *
 * Continuous gestures (slider drags, node drags) should call [preview] for zero-overhead
 * live feedback and [commit] once on gesture end so only one undo step is recorded.
 */
class ProjectHistoryStore(
    initialProject: VideoProject,
    private val maxHistorySize: Int = MAX_HISTORY_SIZE
) {
    init {
        require(maxHistorySize > 0) { "maxHistorySize must be > 0, was $maxHistorySize" }
    }

    private val undoStack = ArrayDeque<VideoProject>(maxHistorySize)
    private val redoStack = ArrayDeque<VideoProject>(maxHistorySize)

    private var baselineProject: VideoProject = initialProject
    private var committedProject: VideoProject = initialProject

    private val _state = MutableStateFlow(buildSnapshot(initialProject))
    val state: StateFlow<EditorSnapshot> = _state.asStateFlow()

    val currentProject: VideoProject
        get() = _state.value.project

    /**
     * Emits a transient preview update without pushing to the undo stack.
     */
    fun preview(transientProject: VideoProject) {
        _state.value = buildSnapshot(transientProject)
    }

    /**
     * Discards any uncommitted [preview] state and restores the latest committed snapshot.
     */
    fun discardPreview() {
        _state.value = buildSnapshot(committedProject)
    }

    /**
     * Commits [newProject] as a discrete history step, evicting the oldest undo entry
     * if [maxHistorySize] is exceeded, and clears the redo stack.
     */
    fun commit(newProject: VideoProject) {
        if (newProject == committedProject) {
            if (_state.value.project != committedProject) {
                _state.value = buildSnapshot(committedProject)
            }
            return
        }

        pushBounded(undoStack, committedProject)
        redoStack.clear()
        committedProject = newProject
        _state.value = buildSnapshot(newProject)
    }

    /**
     * Convenience overload transforming the latest committed project.
     */
    fun commit(transform: (VideoProject) -> VideoProject) {
        commit(transform(committedProject))
    }

    /**
     * Steps backward to the previous committed snapshot, returning `true` if applied.
     */
    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        pushBounded(redoStack, committedProject)
        committedProject = undoStack.removeLast()
        _state.value = buildSnapshot(committedProject)
        return true
    }

    /**
     * Steps forward to the next snapshot in the redo stack, returning `true` if applied.
     */
    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        pushBounded(undoStack, committedProject)
        committedProject = redoStack.removeLast()
        _state.value = buildSnapshot(committedProject)
        return true
    }

    /**
     * Marks the current committed project as persisted (clears [EditorSnapshot.isDirty]).
     */
    fun markSaved() {
        baselineProject = committedProject
        _state.value = buildSnapshot(_state.value.project)
    }

    /**
     * Resets the store to a new baseline project and clears all undo/redo history.
     */
    fun reset(project: VideoProject) {
        undoStack.clear()
        redoStack.clear()
        baselineProject = project
        committedProject = project
        _state.value = buildSnapshot(project)
    }

    private fun pushBounded(stack: ArrayDeque<VideoProject>, item: VideoProject) {
        if (stack.size >= maxHistorySize) {
            stack.removeFirst()
        }
        stack.addLast(item)
    }

    private fun buildSnapshot(displayedProject: VideoProject): EditorSnapshot = EditorSnapshot(
        project = displayedProject,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        undoCount = undoStack.size,
        redoCount = redoStack.size,
        isDirty = displayedProject != baselineProject
    )

    companion object {
        const val MAX_HISTORY_SIZE = 30
    }
}
